package com.motodiag.ai.obd;

import com.motodiag.ai.Session;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Mode 03'ü gönderir, yanıtı çözer, sonucu Session'a yazar. */
public final class DtcReader {

    public interface Callback {
        /** Arka plan thread'inden çağrılır. */
        void onResult(DtcParser.Result result);
    }

    private DtcReader() {
    }

    public static void read(SppConnectionService spp, final Callback callback) {
        spp.getCommandQueue().enqueue("03", response -> {
            DtcParser.Result r = DtcParser.parse(response);
            if (r.ok) {
                Session s = Session.get();
                s.setLastDtcs(r.codes);
                s.setDtcRead(true);
                String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
                s.setLastReadSummary("Son okuma: " + time + " — "
                        + (r.codes.isEmpty() ? "kayıtlı arıza kodu yok" : r.codes.size() + " arıza kodu"));
            }
            if (callback != null) {
                callback.onResult(r);
            }
        });
    }
}
