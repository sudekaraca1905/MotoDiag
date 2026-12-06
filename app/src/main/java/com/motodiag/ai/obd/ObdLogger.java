package com.motodiag.ai.obd;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * OBD / Bluetooth trafiğini hem bellekte hem dosyada tutar.
 * Dosya: files/logs/motodiag_log_yyyyMMdd_HHmmss.txt (FileProvider ile paylaşılır).
 */
public final class ObdLogger {

    public interface Listener {
        /** Herhangi bir thread'den çağrılabilir. */
        void onLog(String line);
    }

    private static final ObdLogger INSTANCE = new ObdLogger();

    private final List<String> lines = new ArrayList<>();
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private final SimpleDateFormat nameFmt = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US);
    private Context appContext;
    private File file;
    private Listener listener;

    private ObdLogger() {
    }

    public static ObdLogger get() {
        return INSTANCE;
    }

    public synchronized void init(Context context) {
        if (appContext != null) {
            return;
        }
        appContext = context.getApplicationContext();
        startNewFile();
    }

    private void startNewFile() {
        lines.clear();
        file = null;
        if (appContext == null) {
            return;
        }
        File dir = new File(appContext.getFilesDir(), "logs");
        if (!dir.exists() && !dir.mkdirs()) {
            return;
        }
        file = new File(dir, "motodiag_log_" + nameFmt.format(new Date()) + ".txt");
        log("##", "MotoDiag AI log — " + Build.MANUFACTURER + " " + Build.MODEL
                + ", Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
    }

    public synchronized void setListener(Listener l) {
        listener = l;
    }

    /** dir: ">>" gönderilen, "<<" gelen, "!!" hata, "##" bilgi. */
    public void log(String dir, String text) {
        String line;
        Listener l;
        synchronized (this) {
            line = timeFmt.format(new Date()) + "  " + dir + " " + text;
            lines.add(line);
            appendToFile(line);
            l = listener;
        }
        if (l != null) {
            l.onLog(line);
        }
    }

    private void appendToFile(String line) {
        if (file == null) {
            return;
        }
        try (FileWriter w = new FileWriter(file, true)) {
            w.write(line);
            w.write("\n");
        } catch (IOException ignored) {
            // log yazılamazsa uygulama akışı bozulmasın
        }
    }

    public synchronized String dump() {
        StringBuilder sb = new StringBuilder();
        for (String s : lines) {
            sb.append(s).append('\n');
        }
        return sb.toString();
    }

    public synchronized File getFile() {
        return file;
    }

    /** Ekranı ve belleği temizler, yeni bir log dosyası açar. Eski dosya diskte kalır. */
    public synchronized void clear() {
        startNewFile();
    }
}
