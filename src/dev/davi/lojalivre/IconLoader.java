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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Icones reais do repositorio, com cache em memoria e disco.
 * Tenta todas as URLs candidatas (densidades + icone localizado): muitos
 * apps recentes nao tem o campo icon principal, so o localizado.
 *
 * 0.7.1 (desempenho): antes cada exibicao de linha enfileirava um download
 * novo, sem deduplicar, sem prioridade e sem limite: rolar/digitar
 * enchia a fila com centenas de tarefas obsoletas (cada uma tentando ate
 * 7 URLs com timeouts de 10-15 s) e o icone da pagina do app esperava
 * atras de todas. Agora: uma tarefa por pacote (quem mais pedir espera
 * na mesma), fila com prioridade (pagina do app fura a fila), teto de
 * tarefas esperando, falha lembrada por 60 s para nao martelar a rede a
 * cada rolagem e decode ja no tamanho exibido.
 */
public class IconLoader {
    // paleta da logo DroidLivre
    static final int[] FACETS = {0xFF008DFF, 0xFF23CB4E, 0xFFFF2E2C, 0xFFFFD404};
    static final int PETROL = 0xFF06373B;
    private static final int MAX_QUEUED = 140;
    private static final long FAILURE_TTL_MS = 60_000;
    private static final int TARGET_PX = 192; // maior exibicao: 84dp

    private final File dir;
    private final File shotsDir;
    private final LruCache<String, Bitmap> shotMemory =
            new LruCache<String, Bitmap>(12 * 1024 * 1024) {
                @Override protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount();
                }
            };
    private final ThreadPoolExecutor pool;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> memory = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };
    /** pacote -> telas esperando o mesmo icone (dedupe). */
    private final Map<String, List<ImageView>> waiting = new ConcurrentHashMap<>();
    /** pacote -> quando falhou (nao retentar a cada rolagem). */
    private final Map<String, Long> failures = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    private class IconTask implements Runnable, Comparable<IconTask> {
        final AppEntry entry;
        final boolean priority;
        final long seq = sequence.incrementAndGet();

        IconTask(AppEntry entry, boolean priority) {
            this.entry = entry;
            this.priority = priority;
        }

        @Override public int compareTo(IconTask other) {
            if (priority != other.priority) return priority ? -1 : 1;
            return Long.compare(seq, other.seq);
        }

        @Override public void run() { fetch(entry); }
    }

    public IconLoader(Context context) {
        dir = new File(context.getCacheDir(), "icons");
        if (!dir.exists()) dir.mkdirs();
        shotsDir = new File(context.getCacheDir(), "shots");
        if (!shotsDir.exists()) shotsDir.mkdirs();
        pool = new ThreadPoolExecutor(3, 3, 30, TimeUnit.SECONDS,
                new PriorityBlockingQueue<Runnable>());
        pool.allowCoreThreadTimeOut(true);
    }

    public void load(AppEntry entry, ImageView view) {
        load(entry, view, false);
    }

    public void load(final AppEntry entry, final ImageView view, boolean priority) {
        final String key = entry.packageName;
        view.setTag(key);
        Bitmap cached = memory.get(key);
        if (cached != null) { view.setImageBitmap(cached); return; }
        view.setImageBitmap(placeholder(entry));
        List<String> urls = entry.iconUrls();
        if (urls.isEmpty()) return;
        Long failedAt = failures.get(key);
        if (!priority && failedAt != null
                && System.currentTimeMillis() - failedAt < FAILURE_TTL_MS) return;

        List<ImageView> views = waiting.get(key);
        if (views != null) {
            synchronized (views) {
                if (!views.contains(view)) views.add(view);
            }
            return; // ja tem download andando para este pacote
        }
        if (!priority && pool.getQueue().size() >= MAX_QUEUED) {
            return; // fila cheia de coisa obsoleta: placeholder fica, proximo bind tenta
        }
        List<ImageView> fresh = new ArrayList<>();
        fresh.add(view);
        if (waiting.putIfAbsent(key, fresh) != null) {
            List<ImageView> existing = waiting.get(key);
            if (existing != null) {
                synchronized (existing) {
                    if (!existing.contains(view)) existing.add(view);
                }
            }
            return;
        }
        pool.execute(new IconTask(entry, priority));
    }


    /**
     * Imagem generica por URL (capturas de tela, arte de destaque, avatar
     * do GitHub) com cache em memoria/disco e decode no tamanho exibido.
     * Placeholder petroleo imediato; nunca trava a tela (0.8.0).
     */
    public void loadUrl(final String url, final ImageView view, final int targetPx) {
        if (url == null || url.isEmpty()) { view.setImageBitmap(null); return; }
        final String key = url + "@" + targetPx;
        view.setTag(key);
        Bitmap cached = shotMemory.get(key);
        if (cached != null) { view.setImageBitmap(cached); return; }
        view.setImageBitmap(shotPlaceholder());
        pool.execute(new Runnable() {
            @Override public void run() {
                final Bitmap bmp = loadBitmap(url, shotsDir, targetPx);
                if (bmp == null) return;
                shotMemory.put(key, bmp);
                main.post(new Runnable() {
                    @Override public void run() {
                        if (key.equals(view.getTag())) {
                            view.setImageBitmap(bmp);
                            view.setAlpha(0f);
                            view.animate().alpha(1f).setDuration(220).start();
                        }
                    }
                });
            }
        });
    }

    private Bitmap shotPlaceholderBmp;
    private Bitmap shotPlaceholder() {
        if (shotPlaceholderBmp != null) return shotPlaceholderBmp;
        Bitmap bmp = Bitmap.createBitmap(120, 200, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(PETROL);
        canvas.drawRoundRect(0, 0, 120, 200, 14, 14, bg);
        Paint stripe = new Paint(Paint.ANTI_ALIAS_FLAG);
        int x = 0;
        for (int facet : FACETS) {
            stripe.setColor(facet);
            canvas.drawRect(x, 188, x + 30, 200, stripe);
            x += 30;
        }
        shotPlaceholderBmp = bmp;
        return bmp;
    }

    private void fetch(AppEntry entry) {
        final String key = entry.packageName;
        Bitmap bmp = null;
        for (String url : entry.iconUrls()) {
            bmp = loadBitmap(url, dir, TARGET_PX);
            if (bmp != null) break;
        }
        final List<ImageView> views = waiting.remove(key);
        if (bmp == null) {
            failures.put(key, System.currentTimeMillis());
            return;
        }
        failures.remove(key);
        memory.put(key, bmp);
        final Bitmap result = bmp;
        main.post(new Runnable() {
            @Override public void run() {
                if (views == null) return;
                synchronized (views) {
                    for (ImageView v : views) {
                        if (key.equals(v.getTag())) v.setImageBitmap(result);
                    }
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

    private Bitmap loadBitmap(String url, File cacheDir, int targetPx) {
        File f = new File(cacheDir, sha1(url) + ".img");
        try {
            if (f.exists() && f.length() > 0) {
                Bitmap b = decode(f, targetPx);
                if (b != null) return b;
                f.delete(); // arquivo corrompido nao fica preso no cache
            }
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "DroidLivre/0.8.0 (Android)");
            conn.setInstanceFollowRedirects(true);
            if (conn.getResponseCode() != 200) { conn.disconnect(); return null; }
            File tmp = new File(cacheDir, f.getName() + ".part");
            try (InputStream in = new BufferedInputStream(conn.getInputStream());
                 FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
            } finally {
                conn.disconnect();
            }
            if (!tmp.renameTo(f)) { tmp.delete(); return null; }
            Bitmap b = decode(f, targetPx);
            if (b == null) f.delete();
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    /** Decode ja perto do tamanho exibido: nao carrega icone gigante. */
    private Bitmap decode(File f, int targetPx) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = new FileInputStream(f)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            int sample = 1;
            int w = bounds.outWidth, h = bounds.outHeight;
            while (w / (sample * 2) >= targetPx || h / (sample * 2) >= targetPx) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            try (InputStream in = new FileInputStream(f)) {
                return BitmapFactory.decodeStream(in, null, opts);
            }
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
