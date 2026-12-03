package com.motodiag.ai.obd;

import android.bluetooth.BluetoothDevice;

/**
 * Bluetooth Classic SPP bağlantı stub'ı.
 * Sprint A: eşleşmiş cihaz adı tutulur; gerçek RFCOMM Sprint B.
 */
public class SppConnectionService {

    public enum State {
        DISCONNECTED,
        CONNECTING,
        CONNECTED,
        FAILED
    }

    public interface Callback {
        void onStateChanged(State state, String detail);
    }

    private State state = State.DISCONNECTED;
    private String deviceName;
    private String deviceAddress;
    private Callback callback;
    private final AtCommandQueue commandQueue = new AtCommandQueue();

    public AtCommandQueue getCommandQueue() {
        return commandQueue;
    }

    public State getState() {
        return state;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public boolean isConnected() {
        return state == State.CONNECTED;
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    public void connectStub(String name, String address) {
        deviceName = name;
        deviceAddress = address;
        setState(State.CONNECTING, "Bağlanıyor: " + name);
        // Gerçek socket yok — stub başarı
        setState(State.CONNECTED, "Bağlandı (stub): " + name);
        commandQueue.enqueueInitSequence();
    }

    public void connectStub(BluetoothDevice device) {
        if (device == null) {
            setState(State.FAILED, "Cihaz yok");
            return;
        }
        connectStub(device.getName() != null ? device.getName() : "ELM327", device.getAddress());
    }

    public void disconnect() {
        deviceName = null;
        deviceAddress = null;
        setState(State.DISCONNECTED, "Bağlantı kesildi");
    }

    private void setState(State newState, String detail) {
        state = newState;
        if (callback != null) {
            callback.onStateChanged(newState, detail);
        }
    }

    public String getDeviceAddress() {
        return deviceAddress;
    }
}