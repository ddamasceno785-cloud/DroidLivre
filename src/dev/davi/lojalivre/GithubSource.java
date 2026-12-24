package dev.davi.lojalivre;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fonte GitHub: apps open source que publicam APK nas releases oficiais.
 *  Lista curada e verificada; cada projeto e consultado na API publica do
 *  GitHub (sem token), com cache do catalogo segurando o rate limit. */
public class GithubSource {
    public static class Project {
        public final String repo, pkg, name, summary, category, license;
        Project(String repo, String pkg, String name, String summary,
                String category, String license) {
            this.repo = repo; this.pkg = pkg; this.name = name;
            this.summary = summary; this.category = category; this.license = license;
        }
    }

    // Verificados na VM em 24/12/2026: release mais recente com asset .apk.
    public static final Project[] CURATED = {
        new Project("ImranR98/Obtainium", "dev.imranr.obtainium", "Obtainium",
                "Atualiza apps direto das releases do GitHub", "App Store & Updater", "GPL-3.0"),
        new Project("RikkaApps/Shizuku", "moe.shizuku.privileged.api", "Shizuku",
                "Acesso privilegiado sem root para outros apps", "System", "Apache-2.0"),
        new Project("Droid-ify/client", "com.looker.droidify", "Droid-ify",
                "Cliente F-Droid com instalador Shizuku", "App Store & Updater", "GPL-3.0"),
        new Project("TeamNewPipe/NewPipe", "org.schabi.newpipe", "NewPipe",
                "YouTube livre, sem conta e sem rastreio", "Multimedia", "GPL-3.0"),
        new Project("JunkFood02/Seal", "com.junkfood.seal", "Seal",
                "Baixa videos e audios de varios sites", "Multimedia", "GPL-3.0"),
        new Project("Ashinch/ReadYou", "me.ash.reader", "Read You",
                "Leitor de RSS limpo e rapido", "Reading", "GPL-3.0"),
        new Project("mihonapp/mihon", "app.mihon", "Mihon",
                "Leitor de manga livre e extensivel", "Reading", "Apache-2.0"),
        new Project("aniyomiorg/aniyomi", "eu.kanade.tachiyomi.aniyomi", "Aniyomi",
                "Manga e anime em um app so", "Multimedia", "Apache-2.0"),
        new Project("libre-tube/LibreTube", "com.github.libretube", "LibreTube",
                "YouTube livre com inscricoes locais", "Multimedia", "GPL-3.0"),
        new Project("vfsfitvnm/ViMusic", "it.vfsfitvnm.vimusic", "ViMusic",
                "Musica do YouTube Music em app livre", "Multimedia", "GPL-3.0"),
        new Project("deadlyjack/Acode", "com.foxdebug.acodefree", "Acode",
                "Editor de codigo completo no celular", "Development", "MIT"),
        new Project("zhanghai/MaterialFiles", "me.zhanghai.android.files", "Material Files",
                "Gerenciador de arquivos leve e livre", "System", "GPL-3.0"),
        new Project("FossifyOrg/Gallery", "org.fossify.gallery", "Fossify Gallery",
                "Galeria de fotos sem rastreio", "Multimedia", "GPL-3.0"),
        new Project("HeliBorg/HeliBoard", "helium314.keyboard", "HeliBoard",
                "Teclado livre baseado no AOSP", "Writing", "GPL-3.0"),
        new Project("localsend/localsend", "org.localsend.localsend_app", "LocalSend",
                "Envia arquivos pela rede local, sem nuvem", "Connectivity", "Apache-2.0"),
        new Project("syncthing/syncthing-android", "com.nutomic.syncthingandroid", "Syncthing",
                "Sincroniza pastas entre aparelhos", "Connectivity", "MPL-2.0"),
        new Project("bitwarden/mobile", "com.x8bit.bitwarden", "Bitwarden",
                "Gerenciador de senhas oficial", "Security", "GPL-3.0"),
    };

    public interface Progress { void onStatus(String message); }

    /** Busca todos os projetos (curados + personalizados). Falha de um
     *  projeto nao derruba os outros; rate limit vira erro claro. */
    public static List<AppEntry> fetchAll(List<String> customRepos, Progress progress)
            throws IOException {
        List<Project> all = new ArrayList<>();
        for (Project p : CURATED) all.add(p);
        for (String repo : customRepos) {
            String name = repo.contains("/") ? repo.substring(repo.indexOf('/') + 1) : repo;
            all.add(new Project(repo, "github." + repo.toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9]+", "."), name,
                    "App do repositorio " + repo + " no GitHub", "System", ""));
        }
        List<AppEntry> out = new ArrayList<>();
        int rateLimited = 0;
        for (Project p : all) {
            if (progress != null) progress.onStatus("GitHub: buscando " + p.name + "…");
            try {
                AppEntry e = fetchOne(p);
                if (e != null) out.add(e);
            } catch (RateLimit e) {
                rateLimited++;
            } catch (IOException ignored) {
                // projeto fora do ar nao derruba a fonte inteira
            }
        }
        if (out.isEmpty() && rateLimited > 0) {
            throw new IOException("GitHub limitou as consultas por agora (rate limit). "
                    + "O catalogo guardado continua valendo; tente sincronizar mais tarde.");
        }
        return out;
    }

    private static class RateLimit extends IOException { }

    public static AppEntry fetchOne(Project p) throws IOException {
        String url = "https://api.github.com/repos/" + p.repo + "/releases/latest";
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "DroidLivre/0.7.1 (Android)");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        int code = conn.getResponseCode();
        if (code == 403 || code == 429) { conn.disconnect(); throw new RateLimit(); }
        if (code != 200) { conn.disconnect(); throw new IOException("GitHub HTTP " + code); }
        StringBuilder sb = new StringBuilder();
        try (InputStream in = conn.getInputStream();
             BufferedReader r = new BufferedReader(
                     new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) >= 0) sb.append(buf, 0, n);
        } finally {
            conn.disconnect();
        }
        return parseRelease(sb.toString(), p);
    }

    /** Converte o JSON da release mais recente em AppEntry (testavel na JVM). */
    public static AppEntry parseRelease(String json, Project p) {
        String tag = jsonString(json, "tag_name");
        String published = jsonString(json, "published_at");
        String body = jsonString(json, "body");
        Asset best = null;
        int bestScore = -1;
        for (Asset a : parseAssets(json)) {
            if (!a.name.toLowerCase(Locale.ROOT).endsWith(".apk")) continue;
            int s = assetScore(a.name);
            if (s > bestScore) { bestScore = s; best = a; }
        }
        if (best == null || best.url.isEmpty()) return null;
        AppEntry e = new AppEntry();
        e.packageName = p.pkg;
        e.name = p.name;
        e.summary = p.summary;
        e.description = p.summary + "\n\nFonte: release oficial do projeto no GitHub ("
                + p.repo + "). A DroidLivre baixa o APK direto da release; "
                + "quando a release publica o checksum, ele e conferido antes de instalar.";
        e.whatsNew = body.length() > 3000 ? body.substring(0, 3000) : body;
        e.author = p.repo.contains("/") ? p.repo.substring(0, p.repo.indexOf('/')) : p.repo;
        e.license = p.license;
        e.repoName = "GitHub";
        e.repoBase = "https://github.com/" + p.repo;
        e.source = "github";
        e.githubRepo = p.repo;
        e.downloadUrl = best.url;
        e.apkName = best.name.replaceAll("[^A-Za-z0-9._-]", "_");
        e.hash = best.digest.startsWith("sha256:") ? best.digest.substring(7) : "";
        e.size = best.size;
        e.versionName = tag.startsWith("v") ? tag.substring(1) : tag;
        e.versionCode = versionCodeFromTag(e.versionName);
        e.lastUpdated = parseDate(published);
        e.added = e.lastUpdated;
        e.categories.add(p.category);
        e.iconDirect = "https://github.com/" + e.author + ".png?size=128";
        e.prepareSearchText();
        return e;
    }

    static class Asset {
        String name = "", url = "", digest = "";
        long size = 0;
    }

    static List<Asset> parseAssets(String json) {
        List<Asset> out = new ArrayList<>();
        int idx = json.indexOf("\"assets\"");
        if (idx < 0) return out;
        int arr = json.indexOf('[', idx);
        if (arr < 0) return out;
        int i = arr + 1;
        while (i < json.length()) {
            int open = json.indexOf('{', i);
            int closeArr = json.indexOf(']', i);
            if (open < 0 || (closeArr >= 0 && closeArr < open)) break;
            int depth = 0;
            boolean inStr = false, esc = false;
            int j = open;
            for (; j < json.length(); j++) {
                char c = json.charAt(j);
                if (inStr) {
                    if (esc) esc = false;
                    else if (c == '\\') esc = true;
                    else if (c == '"') inStr = false;
                } else if (c == '"') inStr = true;
                else if (c == '{') depth++;
                else if (c == '}' && --depth == 0) break;
            }
            if (j >= json.length()) break;
            String obj = json.substring(open, j + 1);
            Asset a = new Asset();
            a.name = jsonString(obj, "name");
            a.url = jsonString(obj, "browser_download_url");
            a.digest = jsonString(obj, "digest");
            Matcher sm = Pattern.compile("\"size\"\\s*:\\s*(\\d+)").matcher(obj);
            if (sm.find()) {
                try { a.size = Long.parseLong(sm.group(1)); } catch (Exception ignored) { }
            }
            if (!a.name.isEmpty() && !a.url.isEmpty()) out.add(a);
            i = j + 1;
        }
        return out;
    }

    /** Prefere universal/arm64 release; evita x86, debug e variantes fdroid
     *  quando ha a normal (assinatura da release oficial). */
    static int assetScore(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        int s = 0;
        if (n.contains("universal")) s += 50;
        if (n.contains("arm64")) s += 40;
        if (n.contains("release")) s += 10;
        if (n.contains("x86")) s -= 80;
        if (n.contains("armeabi") || n.contains("arm32") || n.contains("armv7")) s -= 30;
        if (n.contains("debug")) s -= 60;
        if (n.contains("fdroid")) s -= 15;
        if (n.contains("apksigner")) s -= 40;
        if (n.contains("google-play") || n.contains("play-store")) s -= 20;
        return s;
    }

    static long versionCodeFromTag(String version) {
        long code = 0;
        String[] parts = version.split("[^0-9]+");
        int used = 0;
        for (String part : parts) {
            if (part.isEmpty() || used >= 4) continue;
            try {
                code = code * 1000 + Math.min(999, Long.parseLong(part));
                used++;
            } catch (Exception ignored) { }
        }
        while (used < 4) { code *= 1000; used++; }
        return code;
    }

    static long parseDate(String iso) {
        if (iso == null || iso.isEmpty()) return 0;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            return f.parse(iso).getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    static String jsonString(String json, String key) {
        // leitura manual: regex sobre o body longo da release estoura a pilha
        String needle = "\"" + key + "\"";
        int i = json.indexOf(needle);
        if (i < 0) return "";
        i = json.indexOf(':', i + needle.length());
        if (i < 0) return "";
        i++;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        if (i >= json.length() || json.charAt(i) != '"') return "";
        StringBuilder raw = new StringBuilder();
        for (int j = i + 1; j < json.length(); j++) {
            char c = json.charAt(j);
            if (c == '\\' && j + 1 < json.length()) {
                raw.append(c).append(json.charAt(++j));
            } else if (c == '"') {
                break;
            } else {
                raw.append(c);
            }
        }
        return unescape(raw.toString());
    }

    static String unescape(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char e = s.charAt(++i);
                switch (e) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': break;
                    case 'u':
                        if (i + 4 < s.length()) {
                            try {
                                sb.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                                i += 4;
                            } catch (Exception ignored) { }
                        }
                        break;
                    default: sb.append(e);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Valida "dono/repo" ou URL github.com/dono/repo. */
    public static String parseRepoInput(String input) {
        if (input == null) throw new IllegalArgumentException("Informe o repositorio (dono/repo).");
        String s = input.trim();
        s = s.replaceFirst("(?i)^https?://(www\\.)?github\\.com/", "");
        s = s.replaceFirst("(?i)\\.git$", "");
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        if (!s.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) {
            throw new IllegalArgumentException(
                    "Use o formato dono/repo, ex.: localsend/localsend");
        }
        return s;
    }
}
