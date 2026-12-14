package com.motodiag.ai.obd;

import com.motodiag.ai.Session;
import com.motodiag.ai.model.DtcCode;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Mode 03'ü gönderir, yanıtı çözer, sonucu Session'a yazar. */
public final class DtcReader {

    public interface Callback {
        /** Arka plan thread'inden çağrılır. */
        void onResult(DtcParser.Result result);
    }

    private DtcReader() {
    }

    /** Okuma sonucunu Session'a işler ve "Son okuma" özetini günceller. */
    public static void record(List<DtcCode> codes, boolean mock) {
        Session s = Session.get();
        s.setLastDtcs(codes);
        s.setDtcRead(true);
        ReadHistory.add(codes, mock);
        String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        String what = codes.isEmpty() ? "kayıtlı arıza kodu yok" : codes.size() + " arıza kodu";
        s.setLastReadSummary("Son okuma: " + time + " — " + what + (mock ? " (mock örnek veri)" : ""));
    }

    public static void read(SppConnectionService spp, final Callback callback) {
        AtCommandQueue queue = spp.getCommandQueue();
        queue.enqueue("03", response ->
                // Protokol ilk OBD isteğinden sonra belli olur; bu yüzden ATDPN 03'ten sonra sorulur.
                queue.enqueue("ATDPN", protocol -> {
                    DtcParser.Result r = DtcParser.parse(response, DtcParser.isCanProtocol(protocol));
                    if (r.ok) {
                        record(r.codes, false);
                    }
                    if (callback != null) {
                        callback.onResult(r);
                    }
                }));
    }
}
