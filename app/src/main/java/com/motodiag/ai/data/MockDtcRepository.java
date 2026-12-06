package com.motodiag.ai.data;

import com.motodiag.ai.model.DtcCode;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Offline mock DTC listesi — araç yokken UI geliştirmek için. */
public final class MockDtcRepository {

    private MockDtcRepository() {
    }

    public static List<DtcCode> sampleCodes() {
        return Collections.unmodifiableList(Arrays.asList(
                new DtcCode("P0100", "Kütle hava akış (MAF) sensörü devre arızası", "orta"),
                new DtcCode("P0301", "1. silindirde ateşleme kaçırma tespit edildi", "yüksek"),
                new DtcCode("P0420", "Katalizör sistem verimi eşik altında (Bank 1)", "orta"),
                new DtcCode("C0035", "Sol ön tekerlek hız sensörü (ABS) arızası", "yüksek"),
                new DtcCode("U0100", "ECM/PCM ile iletişim kaybı", "yüksek")
        ));
    }

    public static String explain(String code) {
        for (DtcCode d : sampleCodes()) {
            if (d.getCode().equalsIgnoreCase(code)) {
                return d.getShortDescription()
                        + " Bu bilgi bilgilendirme amaçlıdır; teşhis yerine geçmez.";
            }
        }
        String known = DtcDictionary.lookup(code);
        if (known != null) {
            return known + " Bu bilgi bilgilendirme amaçlıdır; teşhis yerine geçmez.";
        }
        return "Kod sözlükte yok. Bilgilendirme amaçlı genel not: servis / yetkili kontrol önerilir.";
    }
}