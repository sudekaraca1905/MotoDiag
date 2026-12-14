package com.motodiag.ai.obd;

import android.content.Context;
import android.content.SharedPreferences;

import com.motodiag.ai.model.DtcCode;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Son 5 arıza kodu okumasını saklar (uygulama kapansa da kalır). En yeni en üstte. */
public final class ReadHistory {

    private static final int MAX = 5;
    private static final String KEY = "reads";

    private static SharedPreferences prefs;

    private ReadHistory() {
    }

    public static void init(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences("read_history", Context.MODE_PRIVATE);
    }

    static synchronized void add(List<DtcCode> codes, boolean mock) {
        if (prefs == null) {
            return;
        }
        String time = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(new Date());
        StringBuilder what = new StringBuilder();
        if (codes.isEmpty()) {
            what.append("kod yok");
        } else {
            // Satır taşmasın diye en fazla 2 kod yazılır.
            what.append(codes.get(0).getCode());
            if (codes.size() > 1) {
                what.append(", ").append(codes.get(1).getCode());
            }
            if (codes.size() > 2) {
                what.append(" +").append(codes.size() - 2);
            }
        }
        List<String> entries = new ArrayList<>(entries());
        entries.add(0, time + " — " + what + (mock ? " (mock)" : ""));
        if (entries.size() > MAX) {
            entries = entries.subList(0, MAX);
        }
        prefs.edit().putString(KEY, String.join("\n", entries)).apply();
    }

    public static synchronized List<String> entries() {
        String saved = prefs == null ? "" : prefs.getString(KEY, "");
        if (saved.isEmpty()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Arrays.asList(saved.split("\n")));
    }
}
