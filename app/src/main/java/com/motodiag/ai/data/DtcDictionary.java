package com.motodiag.ai.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Arıza kodu açıklamaları. Sık görülen kodlar Türkçe (aşağıdaki liste); diğer genel OBD-II (SAE)
 * kodları assets/dtc_en.tsv dosyasından İngilizce gelir. Üreticiye özel kodlar yok.
 */
public final class DtcDictionary {

    public static final String ASSET_NAME = "dtc_en.tsv";

    private static final Map<String, String> MAP = new HashMap<>();
    private static final Map<String, String> ENGLISH = new HashMap<>();

    static {
        MAP.put("P0016", "Krank ve eksantrik mili konumu uyumsuz");
        MAP.put("P0030", "Oksijen sensörü ısıtıcı devresi (Sensör 1)");
        MAP.put("P0031", "Oksijen sensörü ısıtıcı devresi düşük (Sensör 1)");
        MAP.put("P0032", "Oksijen sensörü ısıtıcı devresi yüksek (Sensör 1)");
        MAP.put("P0036", "Oksijen sensörü ısıtıcı devresi (Sensör 2)");
        MAP.put("P0037", "Oksijen sensörü ısıtıcı devresi düşük (Sensör 2)");
        MAP.put("P0038", "Oksijen sensörü ısıtıcı devresi yüksek (Sensör 2)");
        MAP.put("P0100", "Kütle hava akış (MAF) sensörü devre arızası");
        MAP.put("P0101", "Kütle hava akış (MAF) sensörü aralık / performans sorunu");
        MAP.put("P0102", "Kütle hava akış (MAF) sensörü sinyali düşük");
        MAP.put("P0103", "Kütle hava akış (MAF) sensörü sinyali yüksek");
        MAP.put("P0105", "MAP / barometrik basınç sensörü devre arızası");
        MAP.put("P0106", "MAP sensörü aralık / performans sorunu");
        MAP.put("P0107", "MAP sensörü sinyali düşük");
        MAP.put("P0108", "MAP sensörü sinyali yüksek");
        MAP.put("P0109", "MAP / barometrik basınç sensörü sinyali aralıklı");
        MAP.put("P0110", "Emme havası sıcaklık sensörü devre arızası");
        MAP.put("P0111", "Emme havası sıcaklık sensörü aralık / performans sorunu");
        MAP.put("P0112", "Emme havası sıcaklık sensörü sinyali düşük");
        MAP.put("P0113", "Emme havası sıcaklık sensörü sinyali yüksek");
        MAP.put("P0114", "Emme havası sıcaklık sensörü sinyali aralıklı");
        MAP.put("P0115", "Motor soğutma suyu sıcaklık sensörü devre arızası");
        MAP.put("P0116", "Soğutma suyu sıcaklık sensörü aralık / performans sorunu");
        MAP.put("P0117", "Soğutma suyu sıcaklık sensörü sinyali düşük");
        MAP.put("P0118", "Soğutma suyu sıcaklık sensörü sinyali yüksek");
        MAP.put("P0119", "Soğutma suyu sıcaklık sensörü sinyali aralıklı");
        MAP.put("P0120", "Gaz kelebeği / pedal konum sensörü devre arızası");
        MAP.put("P0121", "Gaz kelebeği konum sensörü aralık / performans sorunu");
        MAP.put("P0122", "Gaz kelebeği konum sensörü sinyali düşük");
        MAP.put("P0123", "Gaz kelebeği konum sensörü sinyali yüksek");
        MAP.put("P0130", "Oksijen sensörü devre arızası (Bank 1, Sensör 1)");
        MAP.put("P0131", "Oksijen sensörü voltajı düşük (Bank 1, Sensör 1)");
        MAP.put("P0132", "Oksijen sensörü voltajı yüksek (Bank 1, Sensör 1)");
        MAP.put("P0133", "Oksijen sensörü yavaş tepki veriyor (Bank 1, Sensör 1)");
        MAP.put("P0134", "Oksijen sensöründen sinyal değişimi yok (Bank 1, Sensör 1)");
        MAP.put("P0135", "Oksijen sensörü ısıtıcı devresi arızası (Bank 1, Sensör 1)");
        MAP.put("P0136", "Oksijen sensörü devre arızası (Bank 1, Sensör 2)");
        MAP.put("P0137", "Oksijen sensörü voltajı düşük (Bank 1, Sensör 2)");
        MAP.put("P0138", "Oksijen sensörü voltajı yüksek (Bank 1, Sensör 2)");
        MAP.put("P0139", "Oksijen sensörü yavaş tepki veriyor (Bank 1, Sensör 2)");
        MAP.put("P0140", "Oksijen sensöründen sinyal değişimi yok (Bank 1, Sensör 2)");
        MAP.put("P0141", "Oksijen sensörü ısıtıcı devresi arızası (Bank 1, Sensör 2)");
        MAP.put("P0171", "Yakıt karışımı çok fakir (Bank 1)");
        MAP.put("P0172", "Yakıt karışımı çok zengin (Bank 1)");
        MAP.put("P0201", "Enjektör devresi arızası (1. silindir)");
        MAP.put("P0202", "Enjektör devresi arızası (2. silindir)");
        MAP.put("P0217", "Motor aşırı ısındı");
        MAP.put("P0230", "Yakıt pompası birincil devre arızası");
        MAP.put("P0231", "Yakıt pompası ikincil devresi düşük");
        MAP.put("P0232", "Yakıt pompası ikincil devresi yüksek");
        MAP.put("P0261", "1. silindir enjektör devresi düşük");
        MAP.put("P0262", "1. silindir enjektör devresi yüksek");
        MAP.put("P0263", "1. silindir katkı / denge hatası");
        MAP.put("P0264", "2. silindir enjektör devresi düşük");
        MAP.put("P0265", "2. silindir enjektör devresi yüksek");
        MAP.put("P0300", "Rastgele / çoklu silindir ateşleme kaçırma");
        MAP.put("P0301", "1. silindirde ateşleme kaçırma tespit edildi");
        MAP.put("P0302", "2. silindirde ateşleme kaçırma tespit edildi");
        MAP.put("P0335", "Krank konum sensörü devre arızası");
        MAP.put("P0336", "Krank konum sensörü aralık / performans sorunu");
        MAP.put("P0337", "Krank konum sensörü sinyali düşük");
        MAP.put("P0338", "Krank konum sensörü sinyali yüksek");
        MAP.put("P0339", "Krank konum sensörü sinyali aralıklı");
        MAP.put("P0350", "Ateşleme bobini birincil / ikincil devre arızası");
        MAP.put("P0351", "Ateşleme bobini A devre arızası (1. silindir)");
        MAP.put("P0352", "Ateşleme bobini B devre arızası (2. silindir)");
        MAP.put("P0420", "Katalizör sistem verimi eşik altında (Bank 1)");
        MAP.put("P0443", "Buharlaşma (EVAP) tahliye valfi devre arızası");
        MAP.put("P0444", "EVAP tahliye valfi devresi açık");
        MAP.put("P0445", "EVAP tahliye valfi devresi kısa devre");
        MAP.put("P0480", "Soğutma fanı 1 kontrol devresi arızası");
        MAP.put("P0481", "Soğutma fanı 2 kontrol devresi arızası");
        MAP.put("P0500", "Araç hız sensörü arızası");
        MAP.put("P0501", "Araç hız sensörü aralık / performans sorunu");
        MAP.put("P0502", "Araç hız sensörü sinyali düşük");
        MAP.put("P0503", "Araç hız sensörü sinyali aralıklı / düzensiz / yüksek");
        MAP.put("P0505", "Rölanti hava kontrol sistemi arızası");
        MAP.put("P0506", "Rölanti devri beklenenden düşük");
        MAP.put("P0507", "Rölanti devri beklenenden yüksek");
        MAP.put("P0560", "Sistem voltajı arızası");
        MAP.put("P0561", "Sistem voltajı dengesiz");
        MAP.put("P0562", "Sistem voltajı düşük");
        MAP.put("P0563", "Sistem voltajı yüksek");
        MAP.put("P0600", "Seri haberleşme hattı arızası");
        MAP.put("P0601", "Kontrol ünitesi bellek sağlama (checksum) hatası");
        MAP.put("P0602", "Kontrol ünitesi programlama hatası");
        MAP.put("P0603", "Kontrol ünitesi kalıcı bellek (KAM) hatası");
        MAP.put("P0604", "Kontrol ünitesi RAM hatası");
        MAP.put("P0605", "Kontrol ünitesi ROM hatası");
        MAP.put("P0606", "ECM/PCM işlemci hatası");
        MAP.put("P0607", "Kontrol ünitesi performans sorunu");
        MAP.put("P0615", "Marş rölesi devre arızası");
        MAP.put("P0616", "Marş rölesi devresi düşük");
        MAP.put("P0617", "Marş rölesi devresi yüksek");
        MAP.put("P0627", "Yakıt pompası kontrol devresi açık");
        MAP.put("P0628", "Yakıt pompası kontrol devresi düşük");
        MAP.put("P0629", "Yakıt pompası kontrol devresi yüksek");
        MAP.put("P0650", "Arıza uyarı lambası (MIL) kontrol devresi arızası");
        MAP.put("P0700", "Şanzıman kontrol sistemi arızası");
        MAP.put("C0035", "Sol ön tekerlek hız sensörü (ABS) arızası");
        MAP.put("U0001", "Yüksek hızlı CAN hattı arızası");
        MAP.put("U0073", "Kontrol ünitesi haberleşme hattı (A) kapalı");
        MAP.put("U0100", "ECM/PCM ile iletişim kaybı");
        MAP.put("U0121", "ABS kontrol ünitesi ile iletişim kaybı");
        MAP.put("U0155", "Gösterge paneli ile iletişim kaybı");
    }

    private DtcDictionary() {
    }

    /** "KOD<TAB>İngilizce başlık" satırlarını yükler; '#' ile başlayanlar atlanır. */
    public static synchronized void loadEnglish(InputStream in) throws IOException {
        if (!ENGLISH.isEmpty()) {
            return;
        }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab > 0 && !line.startsWith("#")) {
                    ENGLISH.put(line.substring(0, tab), line.substring(tab + 1));
                }
            }
        }
    }

    /** Sözlükte yoksa null döner. */
    public static String lookup(String code) {
        if (code == null) {
            return null;
        }
        String key = code.toUpperCase(Locale.US);
        String turkish = MAP.get(key);
        if (turkish != null) {
            return turkish;
        }
        String english = ENGLISH.get(key);
        return english != null ? english + " (İngilizce)" : null;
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
