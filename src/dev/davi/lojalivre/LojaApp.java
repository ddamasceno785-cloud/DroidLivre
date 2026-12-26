package dev.davi.lojalivre;

import android.app.Application;
import android.content.Context;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Registra o ultimo erro fatal em arquivo, para aparecer nos Ajustes na
 * proxima abertura. Instalado em attachBaseContext, antes dos providers.
 */
public class LojaApp extends Application {
    public static final String ERROR_FILE = "ultimo-erro.txt";

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        final Context app = this;
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread thread, Throwable error) {
                try { writeError(app, error); } catch (Throwable ignored) { }
                if (previous != null) previous.uncaughtException(thread, error);
            }
        });
    }

    public static void writeError(Context context, Throwable error) {
        try {
            StringWriter sw = new StringWriter();
            error.printStackTrace(new PrintWriter(sw));
            String when = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ROOT)
                    .format(new Date());
            FileWriter out = new FileWriter(new File(context.getFilesDir(), ERROR_FILE));
            try {
                out.write(when + " [thread " + Thread.currentThread().getName() + "]\n" + sw.toString());
            } finally {
                out.close();
            }
        } catch (Throwable ignored) { }
    }

    public static String readError(Context context) {
        try {
            File f = new File(context.getFilesDir(), ERROR_FILE);
            if (!f.exists()) return null;
            byte[] buf = new byte[(int) Math.min(f.length(), 8192)];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            try {
                int n = in.read(buf);
                return n > 0 ? new String(buf, 0, n, "UTF-8") : null;
            } finally {
                in.close();
            }
        } catch (Throwable ignored) {
            return null;
        }
    }
}
