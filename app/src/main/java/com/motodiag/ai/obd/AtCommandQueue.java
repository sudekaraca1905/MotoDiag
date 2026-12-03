package com.motodiag.ai.obd;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/**
 * ELM327 AT / OBD komut kuyruğu stub (V1.5).
 * Sprint B'de gerçek SPP yazma/okuma buraya bağlanır.
 */
public class AtCommandQueue {

    public interface Listener {
        void onCommandSent(String command);

        void onResponse(String command, String response);

        void onQueueIdle();
    }

    private final Queue<String> pending = new ArrayDeque<>();
    private Listener listener;
    private boolean busy;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void enqueueInitSequence() {
        enqueue("ATZ");
        enqueue("ATE0");
        enqueue("ATL0");
        enqueue("ATH0");
        enqueue("ATSP0");
    }

    public void enqueue(String command) {
        pending.offer(command);
        pump();
    }

    public void enqueueReadDtcs() {
        enqueue("03");
    }

    private void pump() {
        if (busy) {
            return;
        }
        String next = pending.poll();
        if (next == null) {
            if (listener != null) {
                listener.onQueueIdle();
            }
            return;
        }
        busy = true;
        if (listener != null) {
            listener.onCommandSent(next);
        }
        // Stub yanıt — gerçek adaptör yokken
        String response = stubResponse(next);
        busy = false;
        if (listener != null) {
            listener.onResponse(next, response);
        }
        pump();
    }

    private static String stubResponse(String command) {
        if ("ATZ".equalsIgnoreCase(command)) {
            return "ELM327 v1.5";
        }
        if ("03".equals(command)) {
            // Mode 03 parse Sprint B; şimdilik NO DATA → UI mock'a düşer
            return "NO DATA";
        }
        return "OK";
    }

    public List<String> snapshotPending() {
        return new ArrayList<>(pending);
    }
}