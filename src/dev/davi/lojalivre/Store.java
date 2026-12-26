package dev.davi.lojalivre;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Repositorios, cache do indice, download de APK com verificacao SHA-256. */
public class Store {
    public static final String FDROID_BASE = "https://f-droid.org/repo";
    public static final String IZZY_BASE = "https://apt.izzysoft.de/fdroid/repo";
    private static final int CACHE_VERSION = 5;

    /** Uma loja/repositorio F-Droid dentro do app. */
    public static class Repo {
        public final String id, name, description, base;
        public final boolean defaultEnabled;
        public final boolean custom;
        public final String fingerprint;
        Repo(String id, String name, String description, String base, boolean def) {
            this(id, name, description, base, def, false, "");
        }
        Repo(String id, String name, String description, String base, boolean def,
             boolean custom, String fingerprint) {
            this.id = id; this.name = name; this.description = description;
            this.base = base; this.defaultEnabled = def;
            this.custom = custom;
            this.fingerprint = fingerprint == null ? "" : fingerprint;
        }
    }

    // Todos verificados na VM (indice acessivel e parseando) antes de entrar.
    public static final Repo[] REPOS = {
        new Repo("fdroid", "F-Droid oficial", "Catálogo principal de apps livres",
                FDROID_BASE, true),
        new Repo("newpipe", "NewPipe", "Loja oficial do NewPipe (YouTube livre)",
                "https://archive.newpipe.net/fdroid/repo", true),
        new Repo("molly", "Molly", "Mensageiro Molly, fork reforçado do Signal",
                "https://molly.im/fdroid/repo", true),
        new Repo("briar", "Briar", "Mensageiro Briar, sem servidor central",
                "https://briarproject.org/fdroid/repo", true),
        new Repo("bitwarden", "Bitwarden", "Gerenciador de senhas Bitwarden oficial",
                "https://mobileapp.bitwarden.com/fdroid/repo", true),
        new Repo("session", "Session", "Mensageiro Session oficial",
                "https://fdroid.getsession.org/fdroid/repo", true),
        new Repo("threema", "Threema", "Mensageiro Threema oficial",
                "https://releases.threema.ch/fdroid/repo", true),
        new Repo("izzy", "IzzyOnDroid", "Grande catálogo extra da comunidade",
                IZZY_BASE, false),
        new Repo("guardian", "Guardian Project", "Apps de privacidade e segurança",
                "https://guardianproject.info/fdroid/repo", false),
        new Repo("microg", "microG", "Serviços microG (substituto dos do Google)",
                "https://microg.org/fdroid/repo", false),
        new Repo("kde", "KDE", "Apps do KDE (versões de teste/nightly)",
                "https://cdn.kde.org/android/fdroid/repo", false),
    };
    private static final long CACHE_MAX_AGE_MS = 24L * 60 * 60 * 1000;

    public interface Progress {
        void onStatus(String message, int percent); // percent -1 = indeterminado
    }

    /** Recebe lotes parciais do catalogo durante a sincronizacao. */
    public interface PartialListener {
        void onPartial(int count);
    }

    private final Context context;
    private final SharedPreferences prefs;
    public List<AppEntry> apps = new ArrayList<>();
    public long lastSync = 0;
    /** Sobe quando o catalogo e substituido; caches da interface usam. */
    public volatile long appsVersion = 0;
    private long lastPartialPublish = 0;

    public Store(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = context.getSharedPreferences("loja", Context.MODE_PRIVATE);
        this.lastSync = prefs.getLong("lastSync", 0);
    }

    public boolean repoEnabled(Repo r) {
        // migra a preferencia antiga do IzzyOnDroid
        if ("izzy".equals(r.id) && prefs.contains("izzy")) {
            return prefs.getBoolean("izzy", false);
        }
        return prefs.getBoolean("repo_" + r.id, r.defaultEnabled);
    }
    public void setRepoEnabled(Repo r, boolean v) {
        prefs.edit().putBoolean("repo_" + r.id, v).apply();
    }
    public int repoCount(Repo r) { return prefs.getInt("count_" + r.id, -1); }
    public long repoLastSync(Repo r) { return prefs.getLong("sync_" + r.id, 0); }
    public String repoError(Repo r) { return prefs.getString("error_" + r.id, ""); }

    // ---------- preferencias: tema e metodo de instalacao ----------
    public static final String THEME_LIGHT = "claro";
    public static final String THEME_DARK = "escuro";
    public static final String THEME_SYSTEM = "sistema";
    public String themeMode() { return prefs.getString("theme", THEME_SYSTEM); }
    public void setThemeMode(String mode) { prefs.edit().putString("theme", mode).apply(); }

    public static final String INSTALL_SHIZUKU = Installers.SHIZUKU;
    public static final String INSTALL_SYSTEM = Installers.SYSTEM;
    public String installMethod() { return prefs.getString("install_method", INSTALL_SHIZUKU); }
    public void setInstallMethod(String method) {
        prefs.edit().putString("install_method", method).apply();
    }

    // ---------- auto-atualizacao da loja (0.9.0) ----------
    public boolean selfUpdateCheckEnabled() {
        return prefs.getBoolean("self_update_check", true);
    }
    public void setSelfUpdateCheckEnabled(boolean v) {
        prefs.edit().putBoolean("self_update_check", v).apply();
    }
    public boolean selfUpdateAutoEnabled() {
        return prefs.getBoolean("self_update_auto", false);
    }
    public void setSelfUpdateAutoEnabled(boolean v) {
        prefs.edit().putBoolean("self_update_auto", v).apply();
    }
    public long selfUpdateLastCheck() {
        return prefs.getLong("self_update_last_check", 0);
    }
    public void setSelfUpdateLastCheck(long when) {
        prefs.edit().putLong("self_update_last_check", when).apply();
    }
    /** Estado do root ja testado: "sim", "nao" ou "desconhecido". */
    public String rootState() {
        return prefs.getString("root_state", "desconhecido");
    }
    public void setRootState(String state) {
        prefs.edit().putString("root_state", state).apply();
    }

    // ---------- fonte GitHub + recomendacoes ----------
    public boolean githubEnabled() { return prefs.getBoolean("github_enabled", true); }
    public void setGithubEnabled(boolean v) {
        prefs.edit().putBoolean("github_enabled", v).apply();
    }
    public int githubCount() { return prefs.getInt("count_github", -1); }
    public long githubLastSync() { return prefs.getLong("sync_github", 0); }
    public String githubError() { return prefs.getString("error_github", ""); }

    public List<String> customGithubRepos() {
        List<String> out = new ArrayList<>();
        String raw = prefs.getString("custom_github", "");
        if (raw != null) for (String line : raw.split("\n")) {
            if (!line.trim().isEmpty()) out.add(line.trim());
        }
        return out;
    }
    public String addCustomGithubRepo(String input) {
        String repo = GithubSource.parseRepoInput(input);
        List<String> list = customGithubRepos();
        for (String r : list) if (r.equalsIgnoreCase(repo)) {
            throw new IllegalArgumentException("Esse repositorio ja esta na lista: " + r);
        }
        for (GithubSource.Project p : GithubSource.CURATED) {
            if (p.repo.equalsIgnoreCase(repo)) {
                throw new IllegalArgumentException(
                        "Esse projeto ja vem na fonte GitHub: " + p.name);
            }
        }
        list.add(repo);
        prefs.edit().putString("custom_github", String.join("\n", list)).apply();
        return repo;
    }
    public void removeCustomGithubRepo(String repo) {
        List<String> list = customGithubRepos();
        list.remove(repo);
        prefs.edit().putString("custom_github", String.join("\n", list)).apply();
    }

    public boolean recommendationsEnabled() {
        return prefs.getBoolean("reco_enabled", true);
    }
    public void setRecommendationsEnabled(boolean v) {
        prefs.edit().putBoolean("reco_enabled", v).apply();
    }
    public Recommender loadRecommender() {
        return Recommender.deserialize(prefs.getString("reco_signals", ""));
    }
    public void saveRecommender(Recommender r) {
        prefs.edit().putString("reco_signals", r.serialize()).apply();
    }
    public void clearRecommender() {
        prefs.edit().remove("reco_signals").apply();
    }

    // ---------- lojas personalizadas ----------
    // Persistidas em SharedPreferences, uma por linha:
    // id | nome | base | fingerprint (separador interno invisivel)
    private static final String SEP = "\u0001";

    public List<Repo> allRepos() {
        List<Repo> out = new ArrayList<>();
        Collections.addAll(out, REPOS);
        out.addAll(customRepos());
        return out;
    }

    public List<Repo> customRepos() {
        List<Repo> out = new ArrayList<>();
        String raw = prefs.getString("custom_repos", "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            String[] parts = line.split(SEP, -1);
            if (parts.length < 3) continue;
            out.add(new Repo(parts[0], parts[1], "Loja personalizada", parts[2],
                    true, true, parts.length > 3 ? parts[3] : ""));
        }
        return out;
    }

    /** Valida e guarda uma loja personalizada; devolve a loja criada. */
    public Repo addCustomRepo(String name, String url) {
        RepoUrl parsed = RepoUrl.parse(url); // IllegalArgumentException com motivo
        for (Repo r : allRepos()) {
            if (r.base.equalsIgnoreCase(parsed.base)) {
                throw new IllegalArgumentException(
                        "Essa loja já está na lista: " + r.name);
            }
        }
        String cleanName = name == null ? "" : name.trim().replace(SEP, " ").replace("\n", " ");
        if (cleanName.isEmpty()) cleanName = parsed.defaultName();
        String id = "custom_" + Integer.toHexString(parsed.base.toLowerCase().hashCode());
        Repo repo = new Repo(id, cleanName, "Loja personalizada", parsed.base,
                true, true, parsed.fingerprint);
        List<Repo> custom = customRepos();
        custom.add(repo);
        saveCustomRepos(custom);
        setRepoEnabled(repo, true);
        return repo;
    }

    public void removeCustomRepo(Repo repo) {
        List<Repo> custom = customRepos();
        List<Repo> kept = new ArrayList<>();
        for (Repo r : custom) if (!r.id.equals(repo.id)) kept.add(r);
        saveCustomRepos(kept);
        prefs.edit().remove("repo_" + repo.id).remove("count_" + repo.id)
                .remove("sync_" + repo.id).remove("error_" + repo.id).apply();
    }

    private void saveCustomRepos(List<Repo> custom) {
        StringBuilder sb = new StringBuilder();
        for (Repo r : custom) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(r.id).append(SEP).append(r.name).append(SEP)
                    .append(r.base).append(SEP).append(r.fingerprint);
        }
        prefs.edit().putString("custom_repos", sb.toString()).apply();
    }
    public boolean izzyEnabled() { return repoEnabled(REPOS[7]); }
    public boolean cacheStale() {
        return apps.isEmpty() || System.currentTimeMillis() - lastSync > CACHE_MAX_AGE_MS;
    }

    private File cacheFile() { return new File(context.getFilesDir(), "indice.cache"); }

    // ---------- cache resumido ----------
    public boolean loadCache() {
        File f = cacheFile();
        if (!f.exists()) return false;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            if (in.readInt() != CACHE_VERSION) { f.delete(); return false; }
            lastSync = in.readLong();
            int n = in.readInt();
            if (n <= 0 || n > 30000) throw new IOException("cache invalido: " + n);
            List<AppEntry> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                AppEntry e = new AppEntry();
                e.packageName = in.readUTF();
                e.name = in.readUTF();
                e.summary = in.readUTF();
                e.description = in.readUTF();
                e.whatsNew = in.readUTF();
                e.author = in.readUTF();
                e.license = in.readUTF();
                e.icon = in.readUTF();
                e.iconLocalized = in.readUTF();
                e.iconLocale = in.readUTF();
                e.repoBase = in.readUTF();
                e.repoName = in.readUTF();
                e.categories = readList(in);
                e.suggestedVersionCode = in.readLong();
                e.suggestedVersionName = in.readUTF();
                e.lastUpdated = in.readLong();
                e.added = in.readLong();
                e.apkName = in.readUTF();
                e.hash = in.readUTF();
                e.size = in.readLong();
                e.minSdk = in.readInt();
                e.versionCode = in.readLong();
                e.versionName = in.readUTF();
                e.permissions = readList(in);
                e.nativeCode = readList(in);
                e.source = in.readUTF();
                e.downloadUrl = in.readUTF();
                e.iconDirect = in.readUTF();
                e.githubRepo = in.readUTF();
                e.screenshots = readList(in);
                e.featureGraphic = in.readUTF();
                e.githubStars = in.readLong();
                e.githubLanguage = in.readUTF();
                e.githubDescription = in.readUTF();
                e.prepareSearchText();
                list.add(e);
            }
            apps = list;
            appsVersion++;
            return !apps.isEmpty();
        } catch (Throwable e) {
            // cache corrompido nao pode travar a abertura: descarta e ressincroniza
            f.delete();
            apps = new ArrayList<>();
            return false;
        }
    }

    private void saveCache() throws IOException {
        File tmp = new File(context.getFilesDir(), "indice.cache.tmp");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))) {
            out.writeInt(CACHE_VERSION);
            out.writeLong(lastSync);
            out.writeInt(apps.size());
            for (AppEntry e : apps) {
                out.writeUTF(safe(e.packageName));
                out.writeUTF(safe(e.name));
                out.writeUTF(safe(e.summary));
                out.writeUTF(safe(e.description));
                out.writeUTF(safe(e.whatsNew));
                out.writeUTF(safe(e.author));
                out.writeUTF(safe(e.license));
                out.writeUTF(safe(e.icon));
                out.writeUTF(safe(e.iconLocalized));
                out.writeUTF(safe(e.iconLocale));
                out.writeUTF(safe(e.repoBase));
                out.writeUTF(safe(e.repoName));
                writeList(out, e.categories);
                out.writeLong(e.suggestedVersionCode);
                out.writeUTF(safe(e.suggestedVersionName));
                out.writeLong(e.lastUpdated);
                out.writeLong(e.added);
                out.writeUTF(safe(e.apkName));
                out.writeUTF(safe(e.hash));
                out.writeLong(e.size);
                out.writeInt(e.minSdk);
                out.writeLong(e.versionCode);
                out.writeUTF(safe(e.versionName));
                writeList(out, e.permissions);
                writeList(out, e.nativeCode);
                out.writeUTF(safe(e.source));
                out.writeUTF(safe(e.downloadUrl));
                out.writeUTF(safe(e.iconDirect));
                out.writeUTF(safe(e.githubRepo));
                writeList(out, e.screenshots);
                out.writeUTF(safe(e.featureGraphic));
                out.writeLong(e.githubStars);
                out.writeUTF(safe(e.githubLanguage));
                out.writeUTF(safe(e.githubDescription));
            }
        }
        if (!tmp.renameTo(cacheFile())) throw new IOException("Nao foi possivel salvar o cache");
    }

    private static String safe(String s) {
        if (s == null) return "";
        // writeUTF tem limite de 64KB; descricao ja vem truncada do parser
        return s.length() > 20000 ? s.substring(0, 20000) : s;
    }

    private static void writeList(DataOutputStream out, List<String> list) throws IOException {
        out.writeInt(list == null ? 0 : list.size());
        if (list != null) for (String s : list) out.writeUTF(safe(s));
    }

    private static List<String> readList(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > 500) throw new IOException("cache invalido: lista " + n);
        List<String> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(in.readUTF());
        return list;
    }


    // ---------- 0.8.0: buscas recentes e cache da busca GitHub ----------
    public List<String> recentSearches() {
        List<String> out = new ArrayList<>();
        String raw = prefs.getString("recent_searches", "");
        if (raw != null) for (String line : raw.split("\n")) {
            if (!line.trim().isEmpty()) out.add(line.trim());
        }
        return out;
    }
    public void recordRecentSearch(String query) {
        String q = query == null ? "" : query.trim();
        if (q.length() < 2) return;
        List<String> list = recentSearches();
        list.removeIf(x -> x.equalsIgnoreCase(q));
        list.add(0, q);
        while (list.size() > 8) list.remove(list.size() - 1);
        prefs.edit().putString("recent_searches", String.join("\n", list)).apply();
    }
    public void clearRecentSearches() {
        prefs.edit().remove("recent_searches").apply();
    }

    /** Cache de 1h da busca de repositorios (rate limit da API). */
    public List<GithubSource.RepoInfo> cachedGithubSearch(String query) {
        long at = prefs.getLong("gh_search_at", 0);
        if (System.currentTimeMillis() - at > 60L * 60 * 1000) return null;
        if (!query.trim().equalsIgnoreCase(prefs.getString("gh_search_q", ""))) return null;
        String raw = prefs.getString("gh_search_results", "");
        if (raw == null || raw.isEmpty()) return null;
        List<GithubSource.RepoInfo> out = new ArrayList<>();
        for (String line : raw.split("\n")) {
            String[] parts = line.split(SEP, -1);
            if (parts.length < 7) continue;
            GithubSource.RepoInfo info = new GithubSource.RepoInfo();
            info.repo = parts[0]; info.description = parts[1];
            info.language = parts[2]; info.license = parts[3];
            info.avatarUrl = parts[4]; info.defaultBranch = parts[5];
            try { info.stars = Long.parseLong(parts[6]); } catch (Exception ignored) { }
            out.add(info);
        }
        return out.isEmpty() ? null : out;
    }
    public void cacheGithubSearch(String query, List<GithubSource.RepoInfo> results) {
        StringBuilder sb = new StringBuilder();
        for (GithubSource.RepoInfo info : results) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(clean(info.repo)).append(SEP).append(clean(info.description))
                    .append(SEP).append(clean(info.language)).append(SEP)
                    .append(clean(info.license)).append(SEP)
                    .append(clean(info.avatarUrl)).append(SEP)
                    .append(clean(info.defaultBranch)).append(SEP).append(info.stars);
        }
        prefs.edit().putString("gh_search_q", query.trim())
                .putLong("gh_search_at", System.currentTimeMillis())
                .putString("gh_search_results", sb.toString()).apply();
    }
    private static String clean(String s) {
        return s == null ? "" : s.replace(SEP, " ").replace("\n", " ");
    }

    // ---------- sincronizacao ----------
    public void sync(final Progress progress, final PartialListener partial) throws IOException {
        final List<AppEntry> merged = new ArrayList<>();
        final List<String> failures = new ArrayList<>();
        for (final Repo repo : allRepos()) {
            if (!repoEnabled(repo)) continue;
            progress.onStatus("Baixando " + repo.name + " aos poucos…", -1);
            try {
                final List<AppEntry> base = new ArrayList<>(merged);
                final List<AppEntry> live = new ArrayList<>();
                List<AppEntry> got = fetchRepo(repo.base, repo.name, progress,
                        new PartialListener() {
                            @Override public void onPartial(int count) {
                                publishPartial(partial, base, live);
                            }
                        }, live);
                merged.addAll(got);
                prefs.edit().putInt("count_" + repo.id, got.size())
                        .putLong("sync_" + repo.id, System.currentTimeMillis())
                        .remove("error_" + repo.id).apply();
            } catch (IOException e) {
                // uma loja fora do ar nao derruba as outras
                failures.add(repo.name + ": " + e.getMessage());
                prefs.edit().putString("error_" + repo.id,
                        String.valueOf(e.getMessage())).apply();
                progress.onStatus(repo.name + " falhou, seguindo com as outras…", -1);
            }
        }
        if (githubEnabled()) {
            progress.onStatus("Buscando apps do GitHub aos poucos…", -1);
            try {
                List<AppEntry> got = GithubSource.fetchAll(customGithubRepos(),
                        new GithubSource.Progress() {
                            @Override public void onStatus(String message) {
                                progress.onStatus(message, -1);
                            }
                        }, new File(context.getCacheDir(), "github-releases"));
                merged.addAll(got);
                prefs.edit().putInt("count_github", got.size())
                        .putLong("sync_github", System.currentTimeMillis())
                        .remove("error_github").apply();
                publishPartial(partial, merged);
            } catch (IOException e) {
                failures.add("GitHub: " + e.getMessage());
                prefs.edit().putString("error_github",
                        String.valueOf(e.getMessage())).apply();
            }
        }
        if (merged.isEmpty()) {
            throw new IOException(failures.isEmpty()
                    ? "Nenhum repositório ativado. Ative ao menos um nos Ajustes."
                    : String.join(" • ", failures));
        }
        // dedupe por pacote: fica a versao mais nova; empate fica a primeira
        // loja da lista (F-Droid oficial vem primeiro)
        Map<String, AppEntry> byPkg = new LinkedHashMap<>();
        for (AppEntry e : merged) {
            AppEntry cur = byPkg.get(e.packageName);
            if (cur == null) { byPkg.put(e.packageName, e); continue; }
            boolean curGithub = "github".equals(cur.source);
            boolean newGithub = "github".equals(e.source);
            // mesmo app nas duas fontes: F-Droid vence (hash e versionCode reais)
            if (curGithub && !newGithub) byPkg.put(e.packageName, e);
            else if (curGithub == newGithub && e.versionCode > cur.versionCode) {
                byPkg.put(e.packageName, e);
            }
        }
        List<AppEntry> list = new ArrayList<>(byPkg.values());
        sortByUpdated(list);
        for (AppEntry e : list) e.prepareSearchText();
        apps = list;
        appsVersion++;
        lastSync = System.currentTimeMillis();
        prefs.edit().putLong("lastSync", lastSync).apply();
        try {
            saveCache();
        } catch (Throwable ignored) {
            // falhar ao gravar cache nao derruba a sincronizacao ja feita
        }
        progress.onStatus(apps.size() + " apps sincronizados"
                + (failures.isEmpty() ? "" : " (falhou: " + String.join(", ", failures) + ")"), 100);
    }

    private static void sortByUpdated(List<AppEntry> list) {
        Collections.sort(list, new Comparator<AppEntry>() {
            @Override public int compare(AppEntry a, AppEntry b) {
                return Long.compare(b.lastUpdated, a.lastUpdated);
            }
        });
    }

    // Publica o que ja chegou para a lista ir aparecendo durante a sincronizacao.
    // Os lotes do parser sao anexados em "live" pelo fetchRepo; aqui so ordenamos
    // uma copia e avisamos a interface. Entradas ainda sem APK (pacotes vem depois
    // no indice) aparecem na lista, mas so instalam quando a sincronizacao termina.
    @SafeVarargs
    private final void publishPartial(PartialListener partial, List<AppEntry>... sources) {
        // 0.7.1: publicar a cada lote de 250 apps copiava/deduplicava/
        // ordenava o catalogo inteiro sem parar, competindo com a
        // interface no aparelho fraco. No maximo 1 publicacao por 900 ms;
        // o fim da sincronizacao sempre publica o catalogo completo.
        long now = System.currentTimeMillis();
        if (now - lastPartialPublish < 900) return;
        lastPartialPublish = now;
        try {
            List<AppEntry> snapshot = new ArrayList<>();
            for (List<AppEntry> live : sources) {
                synchronized (live) { snapshot.addAll(live); }
            }
            if (snapshot.isEmpty()) return;
            Map<String, AppEntry> byPkg = new LinkedHashMap<>();
            for (AppEntry e : snapshot) {
                AppEntry cur = byPkg.get(e.packageName);
                if (cur == null || e.versionCode > cur.versionCode) byPkg.put(e.packageName, e);
            }
            List<AppEntry> list = new ArrayList<>(byPkg.values());
            sortByUpdated(list);
            for (AppEntry e : list) if (e.searchText.isEmpty()) e.prepareSearchText();
            apps = list;
            appsVersion++;
            if (partial != null) partial.onPartial(list.size());
        } catch (Throwable ignored) { }
    }

    private List<AppEntry> fetchRepo(String base, String name, final Progress progress,
                                     final PartialListener partial,
                                     final List<AppEntry> live) throws IOException {
        HttpURLConnection conn = open(base + "/index-v1.json");
        conn.setRequestProperty("Accept-Encoding", "gzip");
        int code = conn.getResponseCode();
        if (code != 200) throw new IOException(name + " respondeu HTTP " + code);
        long total = conn.getContentLengthLong();
        InputStream raw = new BufferedInputStream(conn.getInputStream(), 65536);
        if ("gzip".equalsIgnoreCase(conn.getContentEncoding())) raw = new GZIPInputStream(raw, 65536);
        CountingInputStream counting = new CountingInputStream(raw, new CountingInputStream.Listener() {
            @Override public void onBytes(long read) {
                progress.onStatus("Baixando catálogo aos poucos… "
                        + String.format(java.util.Locale.US, "%.1f MB", read / 1048576.0), -1);
            }
        });
        // BufferedReader e essencial: sem ele o parse de 79 MB trava o aparelho
        try (Reader reader = new BufferedReader(
                new InputStreamReader(counting, StandardCharsets.UTF_8), 65536)) {
            return new IndexParser(base, name, new IndexParser.Progress() {
                @Override public void onApps(int count) {
                    progress.onStatus("Baixando catálogo aos poucos… " + count + " apps", -1);
                }
                @Override public void onBatch(List<AppEntry> batch) {
                    synchronized (live) {
                        live.clear();
                        live.addAll(batch);
                    }
                    if (partial != null) partial.onPartial(batch.size());
                }
            }).parse(reader);
        } finally {
            conn.disconnect();
        }
    }

    // ---------- download de APK ----------
    public File downloadApk(AppEntry entry, Progress progress) throws IOException {
        return downloadApk(entry, progress, null);
    }

    /** Download verificado com cancelamento (botao Cancelar na pagina). */
    public File downloadApk(AppEntry entry, Progress progress,
                            java.util.concurrent.atomic.AtomicBoolean cancel)
            throws IOException {
        File dir = new File(context.getCacheDir(), "apks");
        if (!dir.exists()) dir.mkdirs();
        File out = new File(dir, entry.apkName);
        // reaproveita se ja baixado e hash confere
        boolean hashKnown = entry.hash != null && entry.hash.length() >= 32;
        if (out.exists() && entry.size > 0 && out.length() == entry.size
                && (!hashKnown || sha256(out).equalsIgnoreCase(entry.hash))) {
            progress.onStatus("APK já baixado e verificado", 100);
            return out;
        }
        HttpURLConnection conn = open(entry.apkUrl());
        int code = conn.getResponseCode();
        if (code != 200) throw new IOException("Download respondeu HTTP " + code);
        long total = conn.getContentLengthLong();
        if (total <= 0) total = entry.size;
        File tmp = new File(dir, entry.apkName + ".part");
        MessageDigest digest = newDigest();
        try (InputStream in = new BufferedInputStream(conn.getInputStream(), 65536);
             OutputStream os = new BufferedOutputStream(new FileOutputStream(tmp))) {
            byte[] buf = new byte[65536];
            long read = 0;
            int n;
            while ((n = in.read(buf)) >= 0) {
                if (cancel != null && cancel.get()) {
                    throw new IOException("Download cancelado");
                }
                os.write(buf, 0, n);
                digest.update(buf, 0, n);
                read += n;
                if (total > 0) {
                    int pct = (int) Math.min(100, read * 100 / total);
                    progress.onStatus("Baixando " + entry.displayName() + "… " + pct + "%", pct);
                }
            }
        } finally {
            conn.disconnect();
        }
        String actual = hex(digest.digest());
        if (hashKnown && !actual.equalsIgnoreCase(entry.hash)) {
            tmp.delete();
            throw new IOException("SHA-256 não confere. Esperado " + entry.hash
                    + ", recebido " + actual + ". Download descartado.");
        }
        if (out.exists()) out.delete();
        if (!tmp.renameTo(out)) throw new IOException("Não foi possível guardar o APK baixado");
        progress.onStatus(hashKnown
                ? "Download verificado (SHA-256 confere)"
                : "Download concluido (release sem checksum publicado)", 100);
        return out;
    }


    /** Arquivo salvo em Downloads/DroidLivre/ ("baixar arquivo do app"). */
    public static class SavedApk {
        public android.net.Uri uri;
        public String fileName = "";
        public String displayPath = "";
    }

    /**
     * Baixa (com SHA-256 quando houver) e salva o APK em
     * Downloads/DroidLivre/, sem instalar nada. Android 10+ usa
     * MediaStore (sem permissao ampla); Android 8/9 usa a pasta publica
     * (permissao pedida pela tela antes de chamar).
     */
    public SavedApk saveApkToDownloads(AppEntry entry, Progress progress,
                                       java.util.concurrent.atomic.AtomicBoolean cancel)
            throws IOException {
        File apk = downloadApk(entry, progress, cancel);
        String fileName = Installers.savedFileName(
                entry.displayName(), entry.versionName, entry.packageName);
        progress.onStatus("Salvando " + fileName + " em Downloads/DroidLivre/…", -1);
        SavedApk saved = new SavedApk();
        saved.fileName = fileName;
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.content.ContentResolver resolver = context.getContentResolver();
            android.net.Uri collection = android.provider.MediaStore.Downloads
                    .getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY);
            // arquivo nosso com o mesmo nome: substitui em vez de duplicar
            String selection = android.provider.MediaStore.MediaColumns.DISPLAY_NAME
                    + "=? AND " + android.provider.MediaStore.MediaColumns.RELATIVE_PATH
                    + " LIKE ?";
            try {
                resolver.delete(collection, selection,
                        new String[]{fileName, "Download/DroidLivre%"});
            } catch (Throwable ignored) { }
            android.content.ContentValues values = new android.content.ContentValues();
            values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE,
                    "application/vnd.android.package-archive");
            values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                    "Download/DroidLivre");
            values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1);
            android.net.Uri uri = resolver.insert(collection, values);
            if (uri == null) throw new IOException("O Android nao deixou criar o arquivo em Downloads");
            try {
                try (InputStream in = new BufferedInputStream(new FileInputStream(apk));
                     OutputStream out = new BufferedOutputStream(
                             resolver.openOutputStream(uri))) {
                    byte[] buf = new byte[65536];
                    long total = apk.length(), read = 0;
                    int n;
                    while ((n = in.read(buf)) >= 0) {
                        if (cancel != null && cancel.get()) {
                            throw new IOException("Download cancelado");
                        }
                        out.write(buf, 0, n);
                        read += n;
                        if (total > 0) {
                            int pct = (int) Math.min(100, read * 100 / total);
                            progress.onStatus("Salvando " + fileName + "… " + pct + "%", pct);
                        }
                    }
                }
                android.content.ContentValues done = new android.content.ContentValues();
                done.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0);
                resolver.update(uri, done, null, null);
            } catch (IOException e) {
                try { resolver.delete(uri, null, null); } catch (Throwable ignored) { }
                throw e;
            }
            saved.uri = uri;
            saved.displayPath = "Downloads/DroidLivre/" + fileName;
        } else {
            File dir = new File(android.os.Environment
                    .getExternalStoragePublicDirectory(
                            android.os.Environment.DIRECTORY_DOWNLOADS), "DroidLivre");
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IOException("Nao foi possivel criar Downloads/DroidLivre");
            }
            File outFile = new File(dir, fileName);
            try (InputStream in = new BufferedInputStream(new FileInputStream(apk));
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(outFile))) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) >= 0) {
                    if (cancel != null && cancel.get()) {
                        outFile.delete();
                        throw new IOException("Download cancelado");
                    }
                    out.write(buf, 0, n);
                }
            }
            saved.uri = android.net.Uri.fromFile(outFile);
            saved.displayPath = "Downloads/DroidLivre/" + fileName;
        }
        progress.onStatus("Salvo em " + saved.displayPath, 100);
        return saved;
    }

    public static String sha256(File f) throws IOException {
        MessageDigest digest = newDigest();
        try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) >= 0) digest.update(buf, 0, n);
        }
        return hex(digest.digest());
    }

    private static MessageDigest newDigest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    public void clearCache() {
        cacheFile().delete();
        new File(context.getFilesDir(), "indice.cache.tmp").delete();
        deleteDir(new File(context.getCacheDir(), "apks"));
        deleteDir(new File(context.getCacheDir(), "icons"));
        deleteDir(new File(context.getCacheDir(), "shots"));
        deleteDir(new File(context.getCacheDir(), "github-releases"));
        apps = new ArrayList<>();
        appsVersion++;
        lastSync = 0;
        prefs.edit().putLong("lastSync", 0).apply();
    }

    private static void deleteDir(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteDir(k);
        f.delete();
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "DroidLivre/0.9.0 (Android)");
        conn.setInstanceFollowRedirects(true);
        return conn;
    }

    private static class CountingInputStream extends InputStream {
        interface Listener { void onBytes(long read); }
        private final InputStream in;
        private final Listener listener;
        private long read = 0;
        private long lastReport = 0;
        CountingInputStream(InputStream in, Listener listener) {
            this.in = in; this.listener = listener;
        }
        @Override public int read() throws IOException {
            int c = in.read();
            if (c >= 0) report(1);
            return c;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            int n = in.read(b, off, len);
            if (n > 0) report(n);
            return n;
        }
        private void report(long n) {
            read += n;
            if (read - lastReport > 262144) { lastReport = read; listener.onBytes(read); }
        }
        @Override public void close() throws IOException { in.close(); }
    }
}
