package dev.davi.lojalivre;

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
    /** Nome+pacote+resumo em minusculas, pre-computado fora da thread principal. */
    public transient String searchText = "";

    public void prepareSearchText() {
        searchText = (displayName() + " " + packageName + " " + summary)
                .toLowerCase(Locale.ROOT);
    }

    public String displayName() {
        return name == null || name.trim().isEmpty() ? packageName : name.trim();
    }

    public String iconUrl() {
        java.util.List<String> urls = iconUrls();
        return urls.isEmpty() ? "" : urls.get(0);
    }

    /** URLs candidatas do icone, em ordem de tentativa: densidades do
     *  campo principal e depois o icone localizado do indice. */
    public java.util.List<String> iconUrls() {
        java.util.List<String> urls = new ArrayList<>();
        if (repoBase == null || repoBase.isEmpty()) return urls;
        if (icon != null && !icon.isEmpty()) {
            for (int d : new int[]{320, 480, 640, 240, 160, 120}) {
                urls.add(repoBase + "/icons-" + d + "/" + icon);
            }
        }
        if (iconLocalized != null && !iconLocalized.isEmpty()
                && iconLocale != null && !iconLocale.isEmpty()) {
            urls.add(repoBase + "/" + packageName + "/" + iconLocale + "/" + iconLocalized);
        }
        return urls;
    }

    public boolean hasIcon() { return !iconUrls().isEmpty(); }

    public String apkUrl() {
        return repoBase + "/" + apkName;
    }

    public boolean hasApk() {
        return apkName != null && !apkName.isEmpty() && hash != null && hash.length() >= 32;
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
