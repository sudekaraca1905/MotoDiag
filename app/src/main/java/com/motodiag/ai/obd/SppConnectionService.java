package com.motodiag.ai.obd;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.SystemClock;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Bluetooth Classic SPP (RFCOMM) bağlantısı — ELM327.
 * Tüm bağlantı ve komut işleri tek bir arka plan thread'inde sırayla yapılır.
 * Mock modu (connectStub) araç yokken UI geliştirmek içindir.
 */
public class SppConnectionService {

    public static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    public enum State {
        DISCONNECTED,
        CONNECTING,
        CONNECTED,
        FAILED
    }

    public interface Callback {
        /** Arka plan thread'inden çağrılır. */
        void onStateChanged(State state, String detail);
    }

    /** Kurulmuş bir bağlantı beklenmedik şekilde koptuğunda çağrılır (arka plan thread'i). */
    public interface LostListener {
        void onConnectionLost(String reason);
    }

    private static final long HEARTBEAT_SECONDS = 5;

    private volatile State state = State.DISCONNECTED;
    private final MutableLiveData<State> stateLive = new MutableLiveData<>(State.DISCONNECTED);
    private volatile LostListener lostListener;
    private volatile BluetoothDevice lastDevice;
    private volatile String deviceName;
    private volatile String deviceAddress;
    private volatile Callback callback;
    private volatile boolean mock;

    private BluetoothSocket socket;
    private InputStream in;
    private OutputStream out;

    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "elm327-io");
        t.setDaemon(true);
        return t;
    });
    private final AtCommandQueue commandQueue = new AtCommandQueue(this);
    private final ScheduledExecutorService heartbeat = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "elm327-heartbeat");
        t.setDaemon(true);
        return t;
    });

    public SppConnectionService() {
        // Boştayken bağlantının sağ olduğunu kontrol eder. ATRV yalnızca adaptörün
        // besleme voltajını okur, araç veri yoluna (CAN) mesaj göndermez.
        heartbeat.scheduleWithFixedDelay(() -> {
            if (state == State.CONNECTED && !mock && commandQueue.getPendingCount() == 0) {
                io.execute(() -> {
                    if (state == State.CONNECTED && !mock) {
                        transact("ATRV", false);
                    }
                });
            }
        }, HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
    }

    public AtCommandQueue getCommandQueue() {
        return commandQueue;
    }

    public State getState() {
        return state;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public String getDeviceAddress() {
        return deviceAddress;
    }

    public boolean isConnected() {
        return state == State.CONNECTED;
    }

    public boolean isMock() {
        return mock;
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    public void setLostListener(LostListener listener) {
        this.lostListener = listener;
    }

    /** Durum değişince UI'ı güncellemek için (her thread'den güvenli). */
    public LiveData<State> getStateLive() {
        return stateLive;
    }

    /** Son gerçek cihaza yeniden bağlanılabilir mi? */
    public boolean canReconnect() {
        return lastDevice != null && !mock;
    }

    public void reconnect() {
        BluetoothDevice d = lastDevice;
        if (d == null) {
            setState(State.FAILED, "Yeniden bağlanılacak cihaz yok");
            return;
        }
        ObdLogger.get().log("##", "Yeniden bağlanılıyor");
        connect(d);
    }

    void submit(Runnable r) {
        io.execute(r);
    }

    // ---------------------------------------------------------------- bağlantı

    /** Mock ELM327 (araç / adaptör yokken). */
    public void connectStub(String name, String address) {
        mock = true; // önce: süren gerçek okumanın soket hatası "koptu" sayılmasın
        closeQuietly();
        deviceName = name;
        deviceAddress = address;
        ObdLogger.get().log("##", "Mock bağlantı: " + name);
        setState(State.CONNECTED, "Bağlandı (mock): " + name);
        commandQueue.enqueueInitSequence();
    }

    /** Gerçek SPP bağlantısı; sonuç {@link Callback} ile bildirilir. */
    @SuppressLint("MissingPermission")
    public void connect(final BluetoothDevice device) {
        if (device == null) {
            setState(State.FAILED, "Cihaz yok");
            return;
        }
        lastDevice = device;
        final String name = safeName(device);
        final String address = device.getAddress();
        ObdLogger.get().log("##", "Bağlanılıyor: " + name + " (" + address + ")");
        setState(State.CONNECTING, "Bağlanıyor: " + name);

        io.execute(() -> {
            closeQuietly();
            mock = false;
            BluetoothSocket s = null;
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter != null) {
                    adapter.cancelDiscovery();
                }
                try {
                    s = device.createRfcommSocketToServiceRecord(SPP_UUID);
                    s.connect();
                } catch (IOException first) {
                    ObdLogger.get().log("!!", "SPP UUID ile bağlanılamadı (" + first.getMessage()
                            + "), yedek yöntem (kanal 1) deneniyor");
                    closeSocket(s);
                    Method m = device.getClass().getMethod("createRfcommSocket", int.class);
                    s = (BluetoothSocket) m.invoke(device, 1);
                    s.connect();
                }
                synchronized (SppConnectionService.this) {
                    socket = s;
                    in = s.getInputStream();
                    out = s.getOutputStream();
                }
                deviceName = name;
                deviceAddress = address;
                ObdLogger.get().log("##", "RFCOMM bağlantısı kuruldu");
                setState(State.CONNECTED, "Bağlandı: " + name);
                commandQueue.enqueueInitSequence();
            } catch (SecurityException e) {
                closeSocket(s);
                ObdLogger.get().log("!!", "Bluetooth izni yok: " + e.getMessage());
                setState(State.FAILED, "Bluetooth izni gerekli");
            } catch (Exception e) {
                closeSocket(s);
                ObdLogger.get().log("!!", "Bağlantı hatası: " + e);
                setState(State.FAILED, "Bağlanılamadı: " + e.getMessage());
            }
        });
    }

    public void disconnect() {
        lastDevice = null; // kullanıcı kendisi kesti; "koptu" uyarısı çıkmasın
        mock = false;
        deviceName = null;
        deviceAddress = null;
        ObdLogger.get().log("##", "Bağlantı kesildi");
        setState(State.DISCONNECTED, "Bağlantı kesildi"); // önce durum, sonra soket (yanlış "koptu" uyarısını önler)
        closeQuietly();
    }

    // ----------------------------------------------------------------- komutlar

    /**
     * Komutu gönderir, ELM327'nin '>' istemini görene kadar (veya zaman aşımına kadar) okur.
     * Yalnızca IO thread'inde çağrılmalı ({@link AtCommandQueue} bunu sağlar).
     */
    String transact(String command) {
        return transact(command, true);
    }

    /** log=false: başarılı komut loglanmaz (heartbeat için); hata ve zaman aşımı yine loglanır. */
    private String transact(String command, boolean log) {
        final String cmd = command.trim();
        if (log) {
            ObdLogger.get().log(">>", cmd);
        }

        if (mock) {
            String r = mockResponse(cmd);
            ObdLogger.get().log("<<", r + "   [mock]");
            return r;
        }

        InputStream i;
        OutputStream o;
        synchronized (this) {
            i = in;
            o = out;
        }
        if (!isConnected() || i == null || o == null) {
            ObdLogger.get().log("!!", "Bağlı değil, komut gönderilmedi");
            return "NOT CONNECTED";
        }

        try {
            while (i.available() > 0) { // eski artık veriyi at
                i.read();
            }
            o.write((cmd + "\r").getBytes(StandardCharsets.US_ASCII));
            o.flush();

            StringBuilder sb = new StringBuilder();
            long deadline = SystemClock.elapsedRealtime() + timeoutFor(cmd);
            boolean prompt = false;
            while (SystemClock.elapsedRealtime() < deadline) {
                int n = i.available();
                if (n > 0) {
                    byte[] buf = new byte[n];
                    int r = i.read(buf);
                    for (int k = 0; k < r; k++) {
                        sb.append((char) (buf[k] & 0xFF));
                    }
                    if (sb.indexOf(">") >= 0) {
                        prompt = true;
                        break;
                    }
                } else {
                    Thread.sleep(25);
                }
            }
            String resp = clean(sb);
            if (log || !prompt) {
                if (!log) {
                    ObdLogger.get().log(">>", cmd + "   [heartbeat]");
                }
                ObdLogger.get().log("<<", resp.replace("\n", " | ") + (prompt ? "" : "   [ZAMAN AŞIMI]"));
            }
            return resp;
        } catch (IOException e) {
            handleConnectionLost(e.getMessage());
            return "ERROR";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "INTERRUPTED";
        }
    }

    private static long timeoutFor(String cmd) {
        String u = cmd.toUpperCase(Locale.US);
        if (u.equals("ATZ")) {
            return 6000;
        }
        if (u.startsWith("AT")) {
            return 4000;
        }
        return 15000; // 01xx / 03: "SEARCHING..." uzun sürebilir
    }

    private static String clean(StringBuilder raw) {
        String s = raw.toString().replace(">", "").replace('\r', '\n');
        StringBuilder sb = new StringBuilder();
        for (String line : s.split("\n")) {
            String t = line.trim();
            if (!t.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(t);
            }
        }
        return sb.toString();
    }

    private static String mockResponse(String command) {
        if ("ATZ".equalsIgnoreCase(command)) {
            return "ELM327 v1.5";
        }
        if ("03".equals(command)) {
            return "NO DATA";
        }
        switch (command.toUpperCase(Locale.US)) {
            case "ATRV":
                return "12.6V";
            case "010C":
                return "41 0C 0F A0";
            case "010D":
                return "41 0D 00";
            case "0105":
                return "41 05 5A";
            case "0111":
                return "41 11 33";
            case "0104":
                return "41 04 40";
            case "010B":
                return "41 0B 23";
            case "010F":
                return "41 0F 3C";
            case "010E":
                return "41 0E 8C";
            default:
                return "OK";
        }
    }

    // --------------------------------------------------------------- yardımcılar

    @SuppressLint("MissingPermission")
    private static String safeName(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n != null ? n : "ELM327";
        } catch (SecurityException e) {
            return "ELM327";
        }
    }

    private synchronized void closeQuietly() {
        closeSocket(socket);
        socket = null;
        in = null;
        out = null;
    }

    private static void closeSocket(BluetoothSocket s) {
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
                // zaten kapalı
            }
        }
    }

    private void handleConnectionLost(String reason) {
        if (mock || state != State.CONNECTED) {
            return; // bağlantıyı kullanıcı kesti / değiştirdi; bu bir kopma değil
        }
        boolean wasConnected = lastDevice != null;
        ObdLogger.get().log("!!", "Bağlantı koptu: " + reason);
        closeQuietly();
        setState(State.FAILED, "Bağlantı koptu: " + reason);
        LostListener l = lostListener;
        if (wasConnected && l != null) {
            l.onConnectionLost(reason);
        }
    }

    private void setState(State newState, String detail) {
        state = newState;
        stateLive.postValue(newState);
        Callback cb = callback;
        if (cb != null) {
            cb.onStateChanged(newState, detail);
        }
    }
}
