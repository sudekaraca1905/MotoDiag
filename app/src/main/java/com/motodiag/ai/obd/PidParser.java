package com.motodiag.ai.obd;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Mode 01 (canlı veri) yanıtlarını çözer. Yalnızca saf Java — Android'e bağlı değil. */
public final class PidParser {

    public static final int RPM = 0x0C;
    public static final int SPEED = 0x0D;
    public static final int COOLANT = 0x05;
    public static final int THROTTLE = 0x11;
    public static final int LOAD = 0x04;
    public static final int MAP = 0x0B;
    public static final int IAT = 0x0F;
    public static final int TIMING = 0x0E;

    private PidParser() {
    }

    /** "41 0C 1A F8" içinden PID'den sonraki veri baytlarını döndürür; bulunamazsa null. */
    public static int[] data(String response, int pid) {
        if (response == null) {
            return null;
        }
        String want = String.format(Locale.US, "%02X", pid);
        for (String raw : response.toUpperCase(Locale.US).split("\n")) {
            String[] t = raw.trim().split("\\s+");
            int s = (t.length > 0 && t[0].matches("[0-9A-F]:")) ? 1 : 0;
            if (t.length >= s + 2 && t[s].equals("41") && t[s + 1].equals(want)) {
                List<Integer> out = new ArrayList<>();
                for (int i = s + 2; i < t.length && t[i].matches("[0-9A-F]{2}"); i++) {
                    out.add(Integer.parseInt(t[i], 16));
                }
                int[] arr = new int[out.size()];
                for (int i = 0; i < arr.length; i++) {
                    arr[i] = out.get(i);
                }
                return arr;
            }
        }
        return null;
    }

    /** Ekranda gösterilecek metin; veri yoksa / yetersizse null. */
    public static String format(int pid, int[] d) {
        if (d == null || d.length < 1) {
            return null;
        }
        switch (pid) {
            case RPM:
                return d.length >= 2 ? ((d[0] * 256 + d[1]) / 4) + " rpm" : null;
            case SPEED:
                return d[0] + " km/h";
            case COOLANT:
            case IAT:
                return (d[0] - 40) + " °C";
            case THROTTLE:
            case LOAD:
                return Math.round(d[0] * 100f / 255f) + " %";
            case MAP:
                return d[0] + " kPa";
            case TIMING:
                return String.format(Locale.US, "%.1f °", d[0] / 2f - 64f);
            default:
                return null;
        }
    }

    /** ATRV yanıtı ("14.3V") için; geçersizse null. */
    public static String formatVoltage(String response) {
        if (response == null) {
            return null;
        }
        for (String line : response.split("\n")) {
            String t = line.trim().toUpperCase(Locale.US);
            if (t.matches("\\d{1,2}(\\.\\d+)?V")) {
                return t.substring(0, t.length() - 1) + " V";
            }
        }
        return null;
    }
}
