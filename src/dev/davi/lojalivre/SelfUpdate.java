package dev.davi.lojalivre;

import java.util.Locale;

/** Auto-atualizacao da propria DroidLivre pelas releases do GitHub.
 *  Logica pura e testavel na JVM: parse da release, escolha do APK e
 *  comparacao de versoes. A rede fica em GithubSource e a instalacao
 *  no MainActivity (metodo escolhido pelo usuario). */
public class SelfUpdate {
    public static final String REPO = "ddamasceno785-cloud/DroidLivre";

    public static class Release {
        public String version = "";
        public String tag = "";
        public String notes = "";
        public String apkName = "";
        public String downloadUrl = "";
        public String hash = "";
        public long size = 0;
        public long publishedAt = 0;
        public boolean hasApk() {
            return !downloadUrl.isEmpty() && apkName.toLowerCase(Locale.ROOT).endsWith(".apk");
        }
    }

    /** Converte o JSON da release mais recente da DroidLivre. */
    public static Release parseRelease(String json) {
        if (json == null || json.isEmpty()) return null;
        Release r = new Release();
        r.tag = GithubSource.jsonString(json, "tag_name");
        r.version = r.tag.startsWith("v") || r.tag.startsWith("V")
                ? r.tag.substring(1) : r.tag;
        r.notes = GithubSource.jsonString(json, "body");
        if (r.notes.length() > 4000) r.notes = r.notes.substring(0, 4000);
        r.publishedAt = GithubSource.parseDate(GithubSource.jsonString(json, "published_at"));
        GithubSource.Asset best = null;
        int bestScore = Integer.MIN_VALUE;
        for (GithubSource.Asset a : GithubSource.parseAssets(json)) {
            String n = a.name.toLowerCase(Locale.ROOT);
            if (!n.endsWith(".apk")) continue;
            int score = GithubSource.assetScore(a.name);
            // o APK oficial da loja tem o nome dela; outros APKs da
            // release (se um dia houver) nao sao a auto-atualizacao
            if (n.contains("droidlivre")) score += 100;
            if (n.contains("debug")) score -= 100;
            if (score > bestScore) { bestScore = score; best = a; }
        }
        if (best != null) {
            r.apkName = best.name.replaceAll("[^A-Za-z0-9._-]", "_");
            r.downloadUrl = best.url;
            r.hash = best.digest.startsWith("sha256:") ? best.digest.substring(7) : "";
            r.size = best.size;
        }
        return r.version.isEmpty() ? null : r;
    }

    /** true se "candidate" e mais nova que "current" (ex.: 0.9.0 > 0.8.1). */
    public static boolean isNewer(String candidate, String current) {
        return compare(candidate, current) > 0;
    }

    public static int compare(String a, String b) {
        long[] pa = parts(a), pb = parts(b);
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            long va = i < pa.length ? pa[i] : 0;
            long vb = i < pb.length ? pb[i] : 0;
            if (va != vb) return va > vb ? 1 : -1;
        }
        return 0;
    }

    private static long[] parts(String version) {
        if (version == null) return new long[0];
        String v = version.trim();
        if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        // corta sufixos tipo -beta, +build: compara so os numeros
        int cut = v.length();
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c == '-' || c == '+') { cut = i; break; }
        }
        v = v.substring(0, cut);
        String[] raw = v.split("\\.");
        long[] out = new long[raw.length];
        for (int i = 0; i < raw.length; i++) {
            String digits = raw[i].replaceAll("[^0-9]", "");
            try { out[i] = digits.isEmpty() ? 0 : Long.parseLong(digits); }
            catch (Exception ignored) { out[i] = 0; }
        }
        return out;
    }

    /** AppEntry sintetico para reusar download verificado da Store. */
    public static AppEntry toAppEntry(Release r) {
        AppEntry e = new AppEntry();
        e.packageName = "dev.davi.lojalivre";
        e.name = "DroidLivre";
        e.summary = "Atualizacao da propria loja";
        e.source = "github";
        e.githubRepo = REPO;
        e.repoName = "GitHub";
        e.repoBase = "https://github.com/" + REPO;
        e.versionName = r.version;
        e.apkName = r.apkName;
        e.downloadUrl = r.downloadUrl;
        e.hash = r.hash;
        e.size = r.size;
        e.lastUpdated = r.publishedAt;
        e.whatsNew = r.notes;
        return e;
    }
}
