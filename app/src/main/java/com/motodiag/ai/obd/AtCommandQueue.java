package com.motodiag.ai.obd;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * ELM327 komut kuyruğu. Komutlar {@link SppConnectionService}'in tek thread'li
 * IO kuyruğunda sırayla çalışır (gerçek SPP veya mock).
 * Listener callback'leri arka plan thread'inde gelir; UI için runOnUiThread/post kullanın.
 */
public class AtCommandQueue {

    public interface Listener {
        void onCommandSent(String command);

        void onResponse(String command, String response);

        void onQueueIdle();
    }

    /** Tek bir komutun yanıtı için; arka plan thread'inde çağrılır. */
    public interface ResponseHandler {
        void onResponse(String response);
    }

    private final SppConnectionService service;
    private final AtomicInteger pending = new AtomicInteger();
    private volatile Listener listener;

    AtCommandQueue(SppConnectionService service) {
        this.service = service;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public int getPendingCount() {
        return pending.get();
    }

    public void enqueueInitSequence() {
        enqueue("ATZ");
        enqueue("ATE0");
        enqueue("ATL0");
        enqueue("ATH0");
        enqueue("ATSP0");
    }

    /** Test / log ekranındaki sekans: bağlantı + ECU + Mode 03 verisi toplamak için. */
    public void enqueueTestSequence() {
        enqueue("ATZ");
        enqueue("ATE0");
        enqueue("ATL0");
        enqueue("ATH0");
        enqueue("ATSP0");
        enqueue("ATRV");
        enqueue("0100");
        enqueue("ATDP");
        enqueue("0101");
        enqueue("03");
    }

    public void enqueueReadDtcs() {
        enqueue("03");
    }

    public void enqueue(final String command) {
        enqueue(command, null);
    }

    public void enqueue(final String command, final ResponseHandler handler) {
        enqueue(command, handler, null);
    }

    /**
     * @param stillWanted sırası geldiğinde false dönerse komut adaptöre gönderilmez ve
     *                    handler çağrılmaz (zaman aşımına uğrayan ya da durdurulan okumalar için).
     */
    public void enqueue(final String command, final ResponseHandler handler,
                        final BooleanSupplier stillWanted) {
        pending.incrementAndGet();
        service.submit(() -> {
            Listener l = listener;
            if (stillWanted != null && !stillWanted.getAsBoolean()) {
                if (pending.decrementAndGet() == 0 && l != null) {
                    l.onQueueIdle();
                }
                return;
            }
            if (l != null) {
                l.onCommandSent(command);
            }
            String response = service.transact(command);
            l = listener;
            if (l != null) {
                l.onResponse(command, response);
            }
            if (handler != null) {
                handler.onResponse(response);
            }
            if (pending.decrementAndGet() == 0 && l != null) {
                l.onQueueIdle();
            }
        });
    }
}
