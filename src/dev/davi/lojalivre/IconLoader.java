package dev.davi.lojalivre;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Icones reais do repositorio, com cache em memoria e disco.
 * Tenta todas as URLs candidatas (densidades + icone localizado):
 * muitos apps recentes nao tem o campo icon principal, so o localizado,
 * e era isso que deixava a lista cheia de placeholders.
 */
public class IconLoader {
    // paleta da logo DroidLivre
    static final int[] FACETS = {0xFF008DFF, 0xFF23CB4E, 0xFFFF2E2C, 0xFFFFD404};
    static final int PETROL = 0xFF06373B;

    private final File dir;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> memory = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };

    public IconLoader(Context context) {
        dir = new File(context.getCacheDir(), "icons");
        if (!dir.exists()) dir.mkdirs();
    }

    public void load(final AppEntry entry, final ImageView view) {
        final List<String> urls = entry.iconUrls();
        final String tag = entry.packageName + "|" + (urls.isEmpty() ? "" : urls.get(0));
        view.setTag(tag);
        if (urls.isEmpty()) { view.setImageBitmap(placeholder(entry)); return; }
        for (String url : urls) {
            Bitmap cached = memory.get(url);
            if (cached != null) { view.setImageBitmap(cached); return; }
        }
        view.setImageBitmap(placeholder(entry));
        pool.execute(new Runnable() {
            @Override public void run() {
                // sem cache negativo: se todas falharem agora, a proxima
                // exibicao tenta de novo (rede pode ter voltado)
                for (String url : urls) {
                    final Bitmap bmp = loadBitmap(url);
                    if (bmp == null) continue;
                    memory.put(url, bmp);
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (tag.equals(view.getTag())) view.setImageBitmap(bmp);
                        }
                    });
                    return;
                }
            }
        });
    }

    /** Letra inicial sobre uma cor da logo, so para app sem icone no repo. */
    private Bitmap placeholder(AppEntry entry) {
        String name = entry.displayName();
        String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
        int facet = FACETS[Math.abs(entry.packageName.hashCode()) % FACETS.length];
        String key = "placeholder:" + letter + ":" + facet;
        Bitmap cached = memory.get(key);
        if (cached != null) return cached;
        Bitmap bmp = Bitmap.createBitmap(104, 104, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(PETROL);
        canvas.drawRoundRect(0, 0, 104, 104, 22, 22, bg);
        Paint stripe = new Paint(Paint.ANTI_ALIAS_FLAG);
        stripe.setColor(facet);
        canvas.drawRoundRect(0, 84, 104, 104, 10, 10, stripe);
        canvas.drawRect(0, 84, 104, 94, stripe);
        Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        fg.setColor(0xFFFFFFFF);
        fg.setTextSize(50);
        fg.setTypeface(Typeface.DEFAULT_BOLD);
        fg.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(letter, 52, 66, fg);
        memory.put(key, bmp);
        return bmp;
    }

    private Bitmap loadBitmap(String url) {
        File f = new File(dir, sha1(url) + ".img");
        try {
            if (f.exists() && f.length() > 0) {
                Bitmap b = decode(f);
                if (b != null) return b;
                f.delete(); // arquivo corrompido nao fica preso no cache
            }
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("User-Agent", "DroidLivre/0.6.0 (Android)");
            conn.setInstanceFollowRedirects(true);
            if (conn.getResponseCode() != 200) { conn.disconnect(); return null; }
            File tmp = new File(dir, f.getName() + ".part");
            try (InputStream in = new BufferedInputStream(conn.getInputStream());
                 FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
            } finally {
                conn.disconnect();
            }
            if (!tmp.renameTo(f)) { tmp.delete(); return null; }
            Bitmap b = decode(f);
            if (b == null) f.delete();
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    private Bitmap decode(File f) {
        try (InputStream in = new FileInputStream(f)) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 2; // icones sob demanda, leves para listas
            return BitmapFactory.decodeStream(in, null, opts);
        } catch (Exception e) {
            return null;
        }
    }

    private static String sha1(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest(s.getBytes("UTF-8"))) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }
}
