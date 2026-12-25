package dev.davi.lojalivre;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AppEntry {
    public String packageName = "";
    public String name = "";
    public String summary = "";
    public String description = "";
    public String whatsNew = "";
    public String author = "";
    public String license = "";
    public String icon = "";
    /** Icone do campo localized (icon_...png) e seu idioma; muitos apps
     *  recentes so tem icone aqui, sem o campo icon principal. */
    public String iconLocalized = "";
    public String iconLocale = "";
    public String repoBase = "";
    public String repoName = "";
    public List<String> categories = new ArrayList<>();
    public long suggestedVersionCode = 0;
    public String suggestedVersionName = "";
    public long lastUpdated = 0;
    public long added = 0;
    // pacote sugerido
    public String apkName = "";
    public String hash = "";
    public long size = 0;
    public int minSdk = 0;
    public long versionCode = 0;
    public String versionName = "";
    public List<String> permissions = new ArrayList<>();
    public List<String> nativeCode = new ArrayList<>();
    // fonte: "fdroid" (padrao) ou "github" (release oficial do projeto)
    public String source = "fdroid";
    public String downloadUrl = "";   // URL direta do APK (GitHub)
    public String iconDirect = "";    // URL direta do icone (GitHub)
    public String githubRepo = "";    // dono/repo quando source=github
    /** Capturas de tela (URLs completas) e arte de destaque (0.8.0). */
    public List<String> screenshots = new ArrayList<>();
    public String featureGraphic = "";
    /** Metadados do repositorio GitHub, preenchidos sob demanda (0.8.0). */
    public long githubStars = -1;
    public String githubLanguage = "";
    public String githubDescription = "";
    /** Indice de busca pre-computado fora da thread principal (0.7.1):
     *  nome/pacote/resumo/autor/categorias sem acento e em minusculas,
     *  nome normalizado separado (relevancia) e termos do recomendador.
     *  Antes, score() tokenizava nome+resumo com regex a CADA comparacao
     *  de ordenacao: buscar "t" ordenava ~6 mil apps recalculando tudo,
     *  na thread principal, a cada tecla. */
    public transient String searchText = "";
    public transient String nameFolded = "";
    public transient String packageFolded = "";
    public transient String[] recoTokens = null;
    private transient String cachedDisplayName = null;
    private transient String cachedDisplaySource = null;
    private transient List<String> cachedIconUrls = null;

    public void prepareSearchText() {
        String display = displayName();
        nameFolded = fold(display);
        packageFolded = fold(packageName);
        StringBuilder sb = new StringBuilder();
        sb.append(nameFolded).append(' ').append(packageFolded).append(' ')
                .append(fold(summary)).append(' ').append(fold(author));
        if (categories != null) {
            for (String c : categories) sb.append(' ').append(fold(c));
        }
        searchText = sb.toString();
        recoTokens = tokenize(fold(summary) + " " + nameFolded);
    }

    /** Minusculas sem acento: "Música" e "musica" casam na busca. */
    public static String fold(String s) {
        if (s == null || s.isEmpty()) return "";
        String lower = s.toLowerCase(Locale.ROOT);
        // caminho rapido: texto ja sem acento nao precisa do Normalizer
        boolean ascii = true;
        for (int i = 0; i < lower.length(); i++) {
            if (lower.charAt(i) > 127) { ascii = false; break; }
        }
        if (ascii) return lower;
        return Normalizer.normalize(lower, Normalizer.Form.NFD)
                .replaceAll("\\p{Mn}+", "");
    }

    private static final java.util.Set<String> STOP = new java.util.HashSet<>();
    static {
        String[] stop = {"para", "com", "sem", "que", "uma", "app", "apps",
                "livre", "livres", "android", "the", "and", "for", "your"};
        java.util.Collections.addAll(STOP, stop);
    }

    /** Tokeniza sem regex (split com regex era o gargalo do score()). */
    public static String[] tokenize(String folded) {
        if (folded == null || folded.isEmpty()) return new String[0];
        List<String> out = new ArrayList<>();
        int start = -1;
        for (int i = 0; i <= folded.length(); i++) {
            char c = i < folded.length() ? folded.charAt(i) : ' ';
            boolean word = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
            if (word && start < 0) start = i;
            if (!word && start >= 0) {
                if (i - start >= 4) {
                    String t = folded.substring(start, i);
                    if (!STOP.contains(t)) out.add(t);
                }
                start = -1;
            }
        }
        return out.toArray(new String[0]);
    }

    public String displayName() {
        if (cachedDisplayName != null && name == cachedDisplaySource) {
            return cachedDisplayName;
        }
        cachedDisplaySource = name;
        cachedDisplayName = name == null || name.trim().isEmpty()
                ? packageName : name.trim();
        return cachedDisplayName;
    }

    public String iconUrl() {
        java.util.List<String> urls = iconUrls();
        return urls.isEmpty() ? "" : urls.get(0);
    }

    /** URLs candidatas do icone, em ordem de tentativa: densidades do
     *  campo principal e depois o icone localizado do indice. */
    public java.util.List<String> iconUrls() {
        // cache: era reconstruida (lista + 7 strings) a cada bind da lista
        if (cachedIconUrls != null) return cachedIconUrls;
        java.util.List<String> urls = new ArrayList<>();
        if (iconDirect != null && !iconDirect.isEmpty()) urls.add(iconDirect);
        if (repoBase != null && !repoBase.isEmpty()) {
            if (icon != null && !icon.isEmpty()) {
                for (int d : new int[]{320, 480, 640, 240, 160, 120}) {
                    urls.add(repoBase + "/icons-" + d + "/" + icon);
                }
            }
            if (iconLocalized != null && !iconLocalized.isEmpty()
                    && iconLocale != null && !iconLocale.isEmpty()) {
                urls.add(repoBase + "/" + packageName + "/" + iconLocale + "/" + iconLocalized);
            }
        }
        if (!urls.isEmpty()) cachedIconUrls = urls;
        return urls;
    }

    public boolean hasIcon() { return !iconUrls().isEmpty(); }

    public String apkUrl() {
        if (downloadUrl != null && !downloadUrl.isEmpty()) return downloadUrl;
        return repoBase + "/" + apkName;
    }

    public boolean hasApk() {
        if (apkName == null || apkName.isEmpty()) return false;
        // GitHub: nem toda release publica checksum; hash e conferido se houver
        if ("github".equals(source)) return downloadUrl != null && !downloadUrl.isEmpty();
        return hash != null && hash.length() >= 32;
    }

    public boolean compatibleWith(int deviceSdk, String[] abis) {
        if (minSdk > 0 && minSdk > deviceSdk) return false;
        if (nativeCode == null || nativeCode.isEmpty()) return true;
        for (String abi : abis) if (nativeCode.contains(abi)) return true;
        return false;
    }

    /** true se a versao do indice e mais nova que a instalada. */
    public boolean isUpdateFor(long installedVersionCode) {
        return installedVersionCode > 0 && versionCode > installedVersionCode;
    }

    public static String formatSize(long bytes) {
        if (bytes <= 0) return "tamanho desconhecido";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0);
    }

    public static String stripHtml(String s) {
        if (s == null) return "";
        String out = s.replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</p>", "\n\n")
                .replaceAll("(?i)<li>", "• ")
                .replaceAll("(?i)</li>", "\n")
                .replaceAll("<[^>]+>", "");
        out = out.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ");
        return out.replaceAll("\n{3,}", "\n\n").trim();
    }
}
