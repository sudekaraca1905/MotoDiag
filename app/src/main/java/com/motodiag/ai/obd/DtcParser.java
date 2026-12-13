package com.motodiag.ai.obd;

import com.motodiag.ai.data.DtcDictionary;
import com.motodiag.ai.model.DtcCode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mode 03 (kayıtlı arıza kodları) yanıtını çözer. Yalnızca saf Java — Android'e bağlı değil.
 *
 * Desteklenen biçimler (ATH0, ATE0 ile):
 *  - CAN tek çerçeve:        "43 00"  /  "43 02 01 33 03 00"   (43, kod sayısı, kod çiftleri)
 *  - CAN çok çerçeveli:      "00A" / "0: 43 04 01 33" / "1: 03 00 ..."
 *  - Eski protokoller:       "43 01 33 00 00 00 00"           (sayı baytı yok, 00 00 dolgu)
 */
public final class DtcParser {

    public static final class Result {
        public final boolean ok;
        public final List<DtcCode> codes;
        /** ok=false ise kullanıcıya gösterilecek hata. */
        public final String error;
        /** ok=true iken ek bilgi (ör. NO DATA); yoksa null. */
        public final String note;

        private Result(boolean ok, List<DtcCode> codes, String error, String note) {
            this.ok = ok;
            this.codes = codes;
            this.error = error;
            this.note = note;
        }
    }

    private static final String[] ERRORS = {
            "UNABLE TO CONNECT", "NOT CONNECTED", "BUS INIT", "CAN ERROR", "BUS BUSY",
            "BUS ERROR", "DATA ERROR", "FB ERROR", "ERROR", "INTERRUPTED", "STOPPED"
    };

    private DtcParser() {
    }

    /**
     * ATDPN yanıtından protokol ailesini bulur: CAN ise true, eski protokol ise false,
     * anlaşılamazsa null. Örnek: "A6" (otomatik, 6) → CAN; "3" → ISO 9141-2.
     */
    public static Boolean isCanProtocol(String atdpnResponse) {
        if (atdpnResponse == null) {
            return null;
        }
        String s = atdpnResponse.trim().toUpperCase(Locale.US);
        if (s.length() == 2 && s.charAt(0) == 'A') {
            s = s.substring(1); // "A" = otomatik seçildi
        }
        if (s.matches("[6-9A-C]")) {
            return true;
        }
        if (s.matches("[1-5]")) {
            return false;
        }
        return null;
    }

    /** Protokol bilinmiyorsa: biçim bayt sayısından tahmin edilir. */
    public static Result parse(String response) {
        return parse(response, null);
    }

    /** @param can protokol CAN ise true, eski protokol ise false, bilinmiyorsa null. */
    public static Result parse(String response, Boolean can) {
        if (response == null || response.trim().isEmpty()) {
            return fail("Boş yanıt");
        }
        String up = response.toUpperCase(Locale.US);
        for (String e : ERRORS) {
            if (up.contains(e)) {
                return fail(response.trim().replace("\n", " "));
            }
        }
        if (up.contains("NO DATA")) {
            return new Result(true, Collections.<DtcCode>emptyList(), null,
                    "ECU kayıtlı kod bildirmedi (NO DATA)");
        }

        boolean multiFrame = false;
        List<Integer> stream = new ArrayList<>();
        List<List<Integer>> singleLines = new ArrayList<>();

        for (String raw : up.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("SEARCHING")) {
                continue;
            }
            String[] tok = line.split("\\s+");
            boolean prefixed = tok[0].matches("[0-9A-F]:");
            if (!prefixed && tok.length == 1 && tok[0].matches("[0-9A-F]{3}")) {
                continue; // çok çerçeveli yanıtın toplam uzunluk satırı
            }
            List<Integer> bytes = new ArrayList<>();
            for (int i = prefixed ? 1 : 0; i < tok.length; i++) {
                if (!tok[i].matches("[0-9A-F]{2}")) {
                    return fail("Beklenmeyen yanıt: " + response.trim().replace("\n", " "));
                }
                bytes.add(Integer.parseInt(tok[i], 16));
            }
            if (prefixed) {
                multiFrame = true;
            }
            stream.addAll(bytes);
            singleLines.add(bytes);
        }

        Map<String, DtcCode> found = new LinkedHashMap<>();
        boolean sawResponse = false;

        if (multiFrame) {
            if (!stream.isEmpty() && stream.get(0) == 0x43) {
                sawResponse = true;
                readCanPairs(stream, found);
            }
        } else {
            for (List<Integer> bytes : singleLines) {
                if (bytes.isEmpty() || bytes.get(0) != 0x43) {
                    continue;
                }
                sawResponse = true;
                List<Integer> rest = bytes.subList(1, bytes.size());
                // CAN'de 43'ten sonra her zaman kod sayısı gelir; sondaki 00 dolgu baytları sayılmaz.
                boolean hasCount = can != null ? can : rest.size() % 2 == 1;
                if (hasCount) {
                    readCanPairs(bytes, found);          // sayı baytı var (CAN)
                } else {
                    readPairs(rest, 0, rest.size() / 2, true, found); // eski protokol
                }
            }
        }

        if (!sawResponse) {
            return fail("Beklenmeyen yanıt: " + response.trim().replace("\n", " "));
        }
        return new Result(true, new ArrayList<>(found.values()), null, null);
    }

    /** bytes[0]=0x43, bytes[1]=kod sayısı, ardından sayı kadar 2 baytlık çift. */
    private static void readCanPairs(List<Integer> bytes, Map<String, DtcCode> out) {
        if (bytes.size() < 2) {
            return;
        }
        int count = bytes.get(1);
        readPairs(bytes, 2, count, false, out);
    }

    private static void readPairs(List<Integer> bytes, int start, int maxPairs,
                                  boolean skipZeroPairs, Map<String, DtcCode> out) {
        int pairs = 0;
        for (int i = start; i + 1 < bytes.size() && pairs < maxPairs; i += 2, pairs++) {
            int a = bytes.get(i);
            int b = bytes.get(i + 1);
            if (skipZeroPairs && a == 0 && b == 0) {
                continue;
            }
            String code = toCode(a, b);
            if (!out.containsKey(code)) {
                out.put(code, new DtcCode(code, DtcDictionary.describe(code), "bilinmiyor"));
            }
        }
    }

    /** İlk 2 bit: P/C/B/U; sonraki 2 bit: ilk rakam; sonraki 4 bit + ikinci bayt: hex. */
    static String toCode(int a, int b) {
        char letter = "PCBU".charAt((a >> 6) & 0x3);
        int d1 = (a >> 4) & 0x3;
        int d2 = a & 0xF;
        return String.format(Locale.US, "%c%d%X%02X", letter, d1, d2, b);
    }

    private static Result fail(String error) {
        return new Result(false, Collections.<DtcCode>emptyList(), error, null);
    }
}
