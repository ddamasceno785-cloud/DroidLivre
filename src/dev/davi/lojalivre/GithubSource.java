package dev.davi.lojalivre;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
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

    // Verificados na VM em 24-25/12/2026: release mais recente com APK.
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
        new Project("immich-app/immich", "app.alextran.immich", "Immich",
                "Fotos e videos no seu proprio servidor", "Multimedia", "AGPL-3.0"),
        new Project("jellyfin/jellyfin-android", "org.jellyfin.mobile", "Jellyfin",
                "Cliente do servidor de midia Jellyfin", "Multimedia", "GPL-2.0"),
        new Project("organicmaps/organicmaps", "app.organicmaps", "Organic Maps",
                "Mapas offline livres, sem rastreio", "Navigation", "Apache-2.0"),
        new Project("thunderbird/thunderbird-android", "com.fsck.k9", "Thunderbird",
                "E-mail livre (K-9 Mail)", "Internet", "Apache-2.0"),
        new Project("Kunzisoft/KeePassDX", "com.kunzisoft.keepass.libre", "KeePassDX",
                "Cofre de senhas KeePass no celular", "Security", "GPL-3.0"),
        new Project("beemdevelopment/Aegis", "com.beemdevelopment.aegis", "Aegis",
                "Autenticador de dois fatores livre", "Security", "GPL-3.0"),
        new Project("KRTirtho/spotube", "oss.krtirtho.spotube", "Spotube",
                "Musica livre com cara de streaming", "Multimedia", "BSD-4-Clause"),
        new Project("recloudstream/cloudstream", "com.lagradost.cloudstream3", "CloudStream",
                "Filmes e series de fontes livres", "Multimedia", "GPL-3.0"),
        new Project("FossifyOrg/Calendar", "org.fossify.calendar", "Fossify Calendar",
                "Calendario sem rastreio", "System", "GPL-3.0"),
        new Project("FossifyOrg/File-Manager", "org.fossify.filemanager", "Fossify File Manager",
                "Arquivos sem rastreio", "System", "GPL-3.0"),
        new Project("FossifyOrg/Messages", "org.fossify.messages", "Fossify Messages",
                "SMS sem rastreio", "Messaging", "GPL-3.0"),
        new Project("florisboard/florisboard", "dev.patrickgold.florisboard", "FlorisBoard",
                "Teclado livre e personalizavel", "Writing", "Apache-2.0"),
        new Project("samolego/Canta", "io.github.samolego.canta", "Canta",
                "Remove apps do sistema com Shizuku", "System", "GPL-3.0"),
        new Project("MuntashirAkon/AppManager", "io.github.muntashirakon.AppManager", "App Manager",
                "Gerenciador avancado de apps", "System", "GPL-3.0"),
        new Project("celzero/rethink-app", "com.celzero.bravedns", "RethinkDNS",
                "Firewall e DNS privado sem root", "Security", "Apache-2.0"),
        new Project("koreader/koreader", "org.koreader.launcher", "KOReader",
                "Leitor de livros e PDFs poderoso", "Reading", "AGPL-3.0"),
        new Project("00-Evan/shattered-pixel-dungeon", "com.shatteredpixel.shatteredpixeldungeon",
                "Shattered Pixel Dungeon", "Roguelike livre muito bem avaliado",
                "Puzzle Game", "GPL-3.0"),
        // 0.9.0: verificados na VM em 26/12/2026 (release com APK)
        new Project("T8RIN/ImageToolbox", "ru.tech.imageresizerdebug", "Image Toolbox",
                "Edita, comprime e converte imagens", "Multimedia", "GPL-3.0"),
        new Project("anilbeesetti/nextplayer", "dev.anilbeesetti.nextplayer", "Next Player",
                "Player de video leve e moderno", "Multimedia", "Apache-2.0"),
        new Project("OxygenCobalt/Auxio", "org.oxycblt.auxio", "Auxio",
                "Player de musica local, simples e rapido", "Multimedia", "GPL-3.0"),
        new Project("InfinityLoop1308/PipePipe", "InfinityLoop1308.NewPipeEnhanced", "PipePipe",
                "Videos livres, fork avancado do NewPipe", "Multimedia", "GPL-3.0"),
        new Project("deniscerri/ytdlnis", "com.deniscerri.ytdl", "YTDLnis",
                "Baixa videos e audios com yt-dlp", "Multimedia", "GPL-3.0"),
        new Project("proninyaroslav/libretorrent", "org.proninyaroslav.libretorrent", "LibreTorrent",
                "Cliente torrent livre e completo", "Internet", "GPL-3.0"),
        new Project("foobnix/LibreraReader", "com.foobnix.pro.pdf.reader", "Librera Reader",
                "Leitor de livros, PDFs e quadrinhos", "Reading", "GPL-3.0"),
        new Project("komikku-app/komikku", "app.komikku", "Komikku",
                "Manga e quadrinhos, fork do Mihon", "Reading", "Apache-2.0"),
        new Project("element-hq/element-x-android", "io.element.android.x", "Element X",
                "Mensageiro Matrix rapido e seguro", "Messaging", "AGPL-3.0"),
        new Project("simplex-chat/simplex-chat", "chat.simplex.app", "SimpleX",
                "Mensagens sem identificadores de usuario", "Messaging", "AGPL-3.0"),
        new Project("M66B/FairEmail", "eu.faircode.email", "FairEmail",
                "E-mail livre, privado e completo", "Internet", "GPL-3.0"),
        new Project("nextcloud/android", "com.nextcloud.client", "Nextcloud",
                "Arquivos do seu servidor Nextcloud", "Connectivity", "GPL-2.0"),
        new Project("tasks/tasks", "org.tasks", "Tasks.org",
                "Tarefas e lembretes sincronizaveis", "System", "GPL-3.0"),
        new Project("breezy-weather/breezy-weather", "org.breezyweather", "Breezy Weather",
                "Previsao do tempo bonita e livre", "Science & Education", "LGPL-3.0"),
        new Project("LawnchairLauncher/lawnchair", "app.lawnchair", "Lawnchair",
                "Launcher estilo Pixel, personalizavel", "System", "Apache-2.0"),
        new Project("aistra0528/Hail", "com.aistra.hail", "Hail",
                "Congela apps com Shizuku ou root", "System", "GPL-3.0"),
        new Project("NeoApplications/Neo-Store", "com.machiav3lli.fdroid", "Neo Store",
                "Cliente F-Droid moderno e completo", "App Store & Updater", "GPL-3.0"),
        new Project("aefyr/SAI", "com.aefyr.sai.fdroid", "SAI",
                "Instala APKs divididos (split APKs)", "System", "GPL-3.0"),
        new Project("bitfireAT/davx5-ose", "at.bitfire.davdroid", "DAVx5",
                "Sincroniza contatos e calendarios CalDAV", "Connectivity", "GPL-3.0"),
        new Project("brave/brave-browser", "com.brave.browser", "Brave",
                "Navegador com bloqueio de anuncios", "Internet", "MPL-2.0"),
        new Project("yairm210/Unciv", "com.unciv.app", "Unciv",
                "Estrategia por turnos estilo Civilization", "Puzzle Game", "MPL-2.0"),
        new Project("Swordfish90/Lemuroid", "com.swordfish.lemuroid", "Lemuroid",
                "Emulador de varios consoles classicos", "Puzzle Game", "GPL-3.0"),
        new Project("FossifyOrg/Notes", "org.fossify.notes", "Fossify Notes",
                "Notas simples sem rastreio", "Writing", "GPL-3.0"),
        new Project("FossifyOrg/Clock", "org.fossify.clock", "Fossify Clock",
                "Relogio, alarme e cronometro sem rastreio", "System", "GPL-3.0"),
    };

    public interface Progress { void onStatus(String message); }

    /** Busca todos os projetos (curados + personalizados). Falha de um
     *  projeto nao derruba os outros; rate limit vira erro claro. */
    public static List<AppEntry> fetchAll(List<String> customRepos, Progress progress)
            throws IOException {
        return fetchAll(customRepos, progress, null);
    }

    /** Com cache ETag em disco: sincronizar de novo nao gasta o limite
     *  da API (resposta 304 usa o JSON guardado) e rate limit com cache
     *  nao derruba a fonte. Essencial com 58 projetos curados. */
    public static List<AppEntry> fetchAll(List<String> customRepos, Progress progress,
                                          File cacheDir)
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
                AppEntry e = fetchOne(p, cacheDir);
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
        return fetchOne(p, null);
    }

    public static AppEntry fetchOne(Project p, File cacheDir) throws IOException {
        String url = "https://api.github.com/repos/" + p.repo + "/releases/latest";
        File jsonFile = null, etagFile = null;
        String etag = "";
        if (cacheDir != null) {
            try {
                if (!cacheDir.exists()) cacheDir.mkdirs();
                String safe = p.repo.replaceAll("[^A-Za-z0-9._-]", "_");
                jsonFile = new File(cacheDir, safe + ".json");
                etagFile = new File(cacheDir, safe + ".etag");
                if (etagFile.isFile() && jsonFile.isFile()) {
                    etag = readSmallFile(etagFile).trim();
                }
            } catch (Throwable ignored) { jsonFile = null; etagFile = null; etag = ""; }
        }
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "DroidLivre/0.9.0 (Android)");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        if (!etag.isEmpty()) conn.setRequestProperty("If-None-Match", etag);
        int code = conn.getResponseCode();
        if (code == 304 && jsonFile != null && jsonFile.isFile()) {
            conn.disconnect();
            return parseRelease(readSmallFile(jsonFile), p);
        }
        if (code == 403 || code == 429) {
            conn.disconnect();
            // com cache guardado, rate limit nao apaga o app do catalogo
            if (jsonFile != null && jsonFile.isFile()) {
                return parseRelease(readSmallFile(jsonFile), p);
            }
            throw new RateLimit();
        }
        if (code != 200) { conn.disconnect(); throw new IOException("GitHub HTTP " + code); }
        String newEtag = conn.getHeaderField("ETag");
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
        String json = sb.toString();
        if (jsonFile != null) {
            try {
                writeSmallFile(jsonFile, json);
                if (newEtag != null && etagFile != null) {
                    writeSmallFile(etagFile, newEtag);
                }
            } catch (Throwable ignored) { }
        }
        return parseRelease(json, p);
    }

    private static String readSmallFile(File f) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (InputStream in = new FileInputStream(f);
             BufferedReader r = new BufferedReader(
                     new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) >= 0) sb.append(buf, 0, n);
        }
        return sb.toString();
    }

    private static void writeSmallFile(File f, String content) throws IOException {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
        if (!tmp.renameTo(f)) {
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(content.getBytes(StandardCharsets.UTF_8));
            }
            tmp.delete();
        }
    }

    /** Release mais recente da propria DroidLivre (auto-atualizacao). */
    public static SelfUpdate.Release fetchSelfUpdate() throws IOException {
        String json = httpGet("https://api.github.com/repos/" + SelfUpdate.REPO
                + "/releases/latest", "application/vnd.github+json");
        SelfUpdate.Release r = SelfUpdate.parseRelease(json);
        if (r == null) throw new IOException("Release da DroidLivre sem versao legivel.");
        return r;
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
    public static int assetScore(String name) {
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
        if (n.contains("libre") || n.contains("generic") || n.contains("foss")
                || n.contains("stable") || n.contains("core")) s += 8;
        if (n.contains("proprietary") || n.contains("gplay") || n.contains("huawei")
                || n.contains("preview") || n.contains("-pro") || n.contains("full")) s -= 12;
        // nunca o APK errado da release: webview, relogio, chave de teste
        if (n.contains("webview") || n.contains("shell")) s -= 120;
        if (n.contains("wearos") || n.contains("wear-os") || n.contains("testkey")) s -= 100;
        if (n.contains("nonfree") || n.contains("non-free")) s -= 40;
        if (n.contains("patreon")) s -= 25;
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


    // ---------- 0.8.0: repositorio de verdade dentro da loja ----------

    /** Metadados publicos de um repositorio (busca e pagina do app). */
    public static class RepoInfo {
        public String repo = "", description = "", language = "", license = "";
        public String avatarUrl = "", defaultBranch = "main";
        public long stars = -1, updatedAt = 0;
    }

    private static String httpGet(String url, String accept) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(12000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("User-Agent", "DroidLivre/0.9.0 (Android)");
        if (accept != null) conn.setRequestProperty("Accept", accept);
        int code = conn.getResponseCode();
        if (code == 403 || code == 429) {
            conn.disconnect();
            throw new IOException("O GitHub limitou as consultas por agora "
                    + "(rate limit). Tente de novo daqui a pouco.");
        }
        if (code == 404) { conn.disconnect(); throw new IOException("Nao encontrado no GitHub (404)."); }
        if (code != 200) { conn.disconnect(); throw new IOException("GitHub HTTP " + code); }
        StringBuilder sb = new StringBuilder();
        try (InputStream in = conn.getInputStream();
             BufferedReader r = new BufferedReader(
                     new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) >= 0) {
                sb.append(buf, 0, n);
                if (sb.length() > 2_000_000) break; // README gigante nao trava
            }
        } finally {
            conn.disconnect();
        }
        return sb.toString();
    }

    /** Busca repositorios na API publica, ordenados por estrelas. */
    public static List<RepoInfo> searchRepos(String query) throws IOException {
        String q = java.net.URLEncoder.encode(
                query.trim() + " in:name,description", "UTF-8");
        String json = httpGet("https://api.github.com/search/repositories?q=" + q
                + "&sort=stars&order=desc&per_page=20",
                "application/vnd.github+json");
        return parseSearchResults(json);
    }

    /** Parse da resposta de busca (testavel na JVM). */
    public static List<RepoInfo> parseSearchResults(String json) {
        List<RepoInfo> out = new ArrayList<>();
        for (String obj : topLevelObjects(json, "items")) {
            RepoInfo info = parseRepoObject(obj);
            if (!info.repo.isEmpty()) out.add(info);
            if (out.size() >= 20) break;
        }
        return out;
    }

    /** Metadados de um repositorio (estrelas, linguagem, licenca...). */
    public static RepoInfo fetchRepoInfo(String repo) throws IOException {
        String json = httpGet("https://api.github.com/repos/" + repo,
                "application/vnd.github+json");
        return parseRepoObject(json);
    }

    static RepoInfo parseRepoObject(String json) {
        RepoInfo info = new RepoInfo();
        info.repo = jsonString(json, "full_name");
        info.description = jsonString(json, "description");
        info.language = jsonString(json, "language");
        info.defaultBranch = jsonString(json, "default_branch");
        if (info.defaultBranch.isEmpty()) info.defaultBranch = "main";
        Matcher sm = Pattern.compile("\"stargazers_count\"\\s*:\\s*(\\d+)").matcher(json);
        if (sm.find()) {
            try { info.stars = Long.parseLong(sm.group(1)); } catch (Exception ignored) { }
        }
        info.updatedAt = parseDate(jsonString(json, "pushed_at"));
        int lic = json.indexOf("\"license\"");
        if (lic >= 0) {
            String tail = json.substring(lic, Math.min(json.length(), lic + 400));
            info.license = jsonString(tail, "spdx_id");
            if ("NOASSERTION".equals(info.license)) info.license = "";
        }
        int owner = json.indexOf("\"owner\"");
        if (owner >= 0) {
            String tail = json.substring(owner, Math.min(json.length(), owner + 800));
            info.avatarUrl = jsonString(tail, "avatar_url");
        }
        if (info.avatarUrl.isEmpty() && info.repo.contains("/")) {
            info.avatarUrl = "https://github.com/"
                    + info.repo.substring(0, info.repo.indexOf('/')) + ".png?size=128";
        }
        return info;
    }

    /** Objetos de primeiro nivel dentro de um array JSON nomeado. */
    static List<String> topLevelObjects(String json, String arrayKey) {
        List<String> out = new ArrayList<>();
        int idx = json.indexOf("\"" + arrayKey + "\"");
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
            out.add(json.substring(open, j + 1));
            i = j + 1;
        }
        return out;
    }

    /** Imagens do README como capturas (sem badges/logos pequenos). */
    public static List<String> fetchReadmeImages(String repo, String branch)
            throws IOException {
        String md = httpGet("https://api.github.com/repos/" + repo + "/readme",
                "application/vnd.github.raw+json");
        return extractReadmeImages(md, repo, branch);
    }

    public static List<String> extractReadmeImages(String md, String repo, String branch) {
        List<String> out = new ArrayList<>();
        if (md == null) return out;
        Pattern p = Pattern.compile(
                "!\\[[^\\]]*\\]\\(([^)\\s]+)[^)]*\\)|<img[^>]+src=[\"']([^\"']+)[\"']",
                Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(md);
        while (m.find() && out.size() < 8) {
            String url = m.group(1) != null ? m.group(1) : m.group(2);
            if (url == null) continue;
            url = url.trim();
            String lower = url.toLowerCase(Locale.ROOT);
            if (lower.contains("shields.io") || lower.contains("badge")
                    || lower.contains("img.shields") || lower.endsWith(".svg")
                    || lower.contains("github.com/user-attachments") == false
                    && (lower.contains("logo") || lower.contains("icon"))) {
                // badges e logos nao sao capturas de tela
                if (!lower.contains("screenshot") && !lower.contains("screen")) continue;
            }
            if (url.startsWith("http://")) continue;
            if (!url.startsWith("https://")) {
                String rel = url.startsWith("./") ? url.substring(2) : url;
                if (rel.startsWith("/")) rel = rel.substring(1);
                url = "https://raw.githubusercontent.com/" + repo + "/"
                        + (branch == null || branch.isEmpty() ? "main" : branch)
                        + "/" + rel;
            } else if (url.contains("github.com/") && url.contains("/blob/")) {
                url = url.replace("github.com/", "raw.githubusercontent.com/")
                        .replace("/blob/", "/");
            }
            if (!out.contains(url)) out.add(url);
        }
        return out;
    }

    /** Confere se o repositorio tem APK na release e devolve o app. */
    public static AppEntry checkRepoHasApk(RepoInfo info) throws IOException {
        String name = info.repo.contains("/")
                ? info.repo.substring(info.repo.indexOf('/') + 1) : info.repo;
        Project p = new Project(info.repo,
                "github." + info.repo.toLowerCase(Locale.ROOT)
                        .replaceAll("[^a-z0-9]+", "."),
                name,
                info.description.isEmpty()
                        ? "App do repositorio " + info.repo + " no GitHub"
                        : info.description,
                "System", info.license);
        AppEntry e = fetchOne(p);
        if (e != null) {
            e.githubStars = info.stars;
            e.githubLanguage = info.language;
            e.githubDescription = info.description;
        }
        return e;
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
