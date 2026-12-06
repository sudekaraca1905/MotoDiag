package com.motodiag.ai.data;

import java.util.HashMap;
import java.util.Map;

/** Genel OBD-II (SAE) arıza kodları için kısa Türkçe açıklamalar. Üreticiye özel kodlar yok. */
public final class DtcDictionary {

    private static final Map<String, String> MAP = new HashMap<>();

    static {
        MAP.put("P0100", "Kütle hava akış (MAF) sensörü devre arızası");
        MAP.put("P0105", "MAP / barometrik basınç sensörü devre arızası");
        MAP.put("P0110", "Emme havası sıcaklık sensörü devre arızası");
        MAP.put("P0115", "Motor soğutma suyu sıcaklık sensörü devre arızası");
        MAP.put("P0120", "Gaz kelebeği / pedal konum sensörü devre arızası");
        MAP.put("P0130", "Oksijen sensörü devre arızası (Bank 1, Sensör 1)");
        MAP.put("P0133", "Oksijen sensörü yavaş tepki veriyor (Bank 1, Sensör 1)");
        MAP.put("P0171", "Yakıt karışımı çok fakir (Bank 1)");
        MAP.put("P0172", "Yakıt karışımı çok zengin (Bank 1)");
        MAP.put("P0300", "Rastgele / çoklu silindir ateşleme kaçırma");
        MAP.put("P0301", "1. silindirde ateşleme kaçırma tespit edildi");
        MAP.put("P0302", "2. silindirde ateşleme kaçırma tespit edildi");
        MAP.put("P0420", "Katalizör sistem verimi eşik altında (Bank 1)");
        MAP.put("P0500", "Araç hız sensörü arızası");
        MAP.put("P0560", "Sistem voltajı arızası");
        MAP.put("C0035", "Sol ön tekerlek hız sensörü (ABS) arızası");
        MAP.put("U0100", "ECM/PCM ile iletişim kaybı");
    }

    private DtcDictionary() {
    }

    /** Sözlükte yoksa null döner. */
    public static String lookup(String code) {
        return code == null ? null : MAP.get(code.toUpperCase());
    }

    /** Sözlükte yoksa nedenini belirten genel bir metin döner. */
    public static String describe(String code) {
        String d = lookup(code);
        if (d != null) {
            return d;
        }
        if (code != null && code.length() >= 2 && code.charAt(1) == '1') {
            return "Üreticiye özel kod — açıklama sözlükte yok";
        }
        return "Açıklama sözlükte yok";
    }
}
