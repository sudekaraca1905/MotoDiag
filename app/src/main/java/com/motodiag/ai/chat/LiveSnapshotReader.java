package com.motodiag.ai.chat;

import android.os.Handler;
import android.os.Looper;

import com.motodiag.ai.Session;
import com.motodiag.ai.obd.AtCommandQueue;
import com.motodiag.ai.obd.PidParser;
import com.motodiag.ai.obd.SppConnectionService;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * AI sohbeti için adaptörden tek seferlik (anlık) bir canlı veri turu okur.
 * Canlı veri ekranındaki ile aynı PID'leri ve ATRV (akü voltajı) komutunu kullanır.
 * Sonuç, AI'ye bağlam olarak gönderilecek düz metin olarak ana thread'e döner.
 */
public final class LiveSnapshotReader {

    /** Sonuç ana thread'de çağrılır. Adaptöre bağlı değilse snapshotText null gelir. */
    public interface Callback {
        void onResult(String snapshotText);
    }

    /** Adaptör takılırsa en fazla bu kadar beklenir, okunabilen değerlerle devam edilir. */
    private static final long TIMEOUT_MS = 8_000;

    private static final int[] PIDS = {
            PidParser.RPM, PidParser.SPEED, PidParser.COOLANT, PidParser.THROTTLE,
            PidParser.LOAD, PidParser.MAP, PidParser.IAT, PidParser.TIMING
    };

    private LiveSnapshotReader() {
    }

    /** Ana thread'den çağrılmalıdır. */
    public static void read(final Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        final SppConnectionService spp = Session.get().getSpp();

        if (!spp.isConnected()) {
            main.post(() -> callback.onResult(null));
            return;
        }

        final boolean mock = spp.isMock();
        final Map<Integer, String> values = new LinkedHashMap<>();
        final String[] voltage = {null};
        final AtomicBoolean done = new AtomicBoolean(false);

        final Runnable finish = () -> {
            if (!done.compareAndSet(false, true)) {
                return; // zaten bitti (zaman aşımı ya da son komut)
            }
            final String text;
            synchronized (values) {
                text = buildText(values, voltage[0], mock);
            }
            main.post(() -> callback.onResult(text));
        };

        // Güvenlik: adaptör yanıt vermezse yine de devam et.
        main.postDelayed(finish, TIMEOUT_MS);

        AtCommandQueue queue = spp.getCommandQueue();
        for (final int pid : PIDS) {
            queue.enqueue(String.format(Locale.US, "01%02X", pid), resp -> {
                String formatted = null;
                if (!isBad(resp)) {
                    try {
                        formatted = PidParser.format(pid, PidParser.data(resp, pid));
                    } catch (Exception ignored) {
                        // çözülemeyen yanıt: okunamadı say
                    }
                }
                synchronized (values) {
                    values.put(pid, formatted);
                }
            }, () -> !done.get()); // zaman aşımı olduysa kalan komutları gönderme
        }
        // Turun son komutu: geldiğinde sonuç hazırdır.
        queue.enqueue("ATRV", resp -> {
            String v = null;
            if (!isBad(resp)) {
                try {
                    v = PidParser.formatVoltage(resp);
                } catch (Exception ignored) {
                    // okunamadı
                }
            }
            synchronized (values) {
                voltage[0] = v;
            }
            finish.run();
        }, () -> !done.get());
    }

    private static boolean isBad(String resp) {
        return resp == null || "NOT CONNECTED".equals(resp) || "ERROR".equals(resp);
    }

    private static String buildText(Map<Integer, String> values, String voltage, boolean mock) {
        boolean any = voltage != null;
        for (String v : values.values()) {
            if (v != null) {
                any = true;
                break;
            }
        }

        String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        StringBuilder sb = new StringBuilder();
        sb.append("Anlık canlı veriler (okuma saati ").append(time).append(", kaynak: ")
                .append(mock ? "mock / sahte test verisi" : "gerçek motosiklet")
                .append("):\n");

        if (!any) {
            sb.append("Canlı veri okunamadı (ECU yanıt vermedi; kontak kapalı olabilir).\n");
            return sb.toString();
        }

        for (int pid : PIDS) {
            String v = values.get(pid);
            sb.append("- ").append(label(pid)).append(": ")
                    .append(v != null ? v : "okunamadı / ECU desteklemiyor")
                    .append('\n');
        }
        sb.append("- Akü / sistem voltajı: ")
                .append(voltage != null ? voltage : "okunamadı")
                .append('\n');
        return sb.toString();
    }

    private static String label(int pid) {
        switch (pid) {
            case PidParser.RPM:
                return "Motor devri";
            case PidParser.SPEED:
                return "Hız";
            case PidParser.COOLANT:
                return "Soğutma suyu sıcaklığı";
            case PidParser.THROTTLE:
                return "Gaz kelebeği konumu";
            case PidParser.LOAD:
                return "Motor yükü";
            case PidParser.MAP:
                return "Emme manifoldu basıncı (MAP)";
            case PidParser.IAT:
                return "Emme havası sıcaklığı";
            case PidParser.TIMING:
                return "Ateşleme avansı";
            default:
                return "PID " + pid;
        }
    }
}

