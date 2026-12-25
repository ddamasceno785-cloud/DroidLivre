package dev.davi.lojalivre;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parser em streaming do index-v1.json de um repositorio F-Droid.
 * Guarda so o necessario e so a versao sugerida de cada app.
 */
public class IndexParser {
    public interface Progress {
        void onApps(int count);
        /** Lote parcial durante o parse, para a lista ir aparecendo aos poucos. */
        void onBatch(List<AppEntry> partial);
    }

    private final String repoBase;
    private final String repoName;
    private final Progress progress;

    public IndexParser(String repoBase, String repoName, Progress progress) {
        this.repoBase = repoBase;
        this.repoName = repoName;
        this.progress = progress;
    }

    public List<AppEntry> parse(Reader reader) throws IOException {
        MiniJson json = new MiniJson(reader);
        Map<String, AppEntry> apps = new LinkedHashMap<>();
        json.expect('{');
        if (!json.consume('}')) {
            while (true) {
                String key = json.readString();
                json.expect(':');
                if ("apps".equals(key)) parseApps(json, apps);
                else if ("packages".equals(key)) parsePackages(json, apps);
                else json.skipValue();
                if (json.consume(',')) continue;
                json.expect('}');
                break;
            }
        }
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry e : apps.values()) if (e.hasApk()) out.add(e);
        return out;
    }

    private void parseApps(MiniJson json, Map<String, AppEntry> apps) throws IOException {
        json.expect('[');
        if (json.consume(']')) return;
        int count = 0;
        while (true) {
            AppEntry e = parseApp(json);
            if (e != null && !e.packageName.isEmpty()) apps.put(e.packageName, e);
            if (progress != null && (++count % 250 == 0)) {
                progress.onApps(count);
                progress.onBatch(new ArrayList<>(apps.values()));
            }
            if (json.consume(',')) continue;
            json.expect(']');
            return;
        }
    }

    private AppEntry parseApp(MiniJson json) throws IOException {
        if (json.peekChar() != '{') { json.skipValue(); return null; }
        AppEntry e = new AppEntry();
        e.repoBase = repoBase;
        e.repoName = repoName;
        // candidatos de idioma: pt-BR > pt > en-US > primeiro
        String[][] loc = new String[4][6]; // name, summary, description, whatsNew, icon, featureGraphic
        String[] locLang = new String[4];
        @SuppressWarnings("unchecked")
        List<String>[] locShots = new List[4];
        @SuppressWarnings("unchecked")
        List<String>[] locTabletShots = new List[4];
        json.expect('{');
        if (!json.consume('}')) {
            while (true) {
                String key = json.readString();
                json.expect(':');
                switch (key) {
                    case "packageName": e.packageName = json.readScalarAsString(); break;
                    case "authorName": e.author = json.readScalarAsString(); break;
                    case "license": e.license = json.readScalarAsString(); break;
                    case "icon": e.icon = json.readScalarAsString(); break;
                    case "name": e.name = json.readScalarAsString(); break;
                    case "summary": e.summary = json.readScalarAsString(); break;
                    case "description": e.description = truncate(json.readScalarAsString(), 3000); break;
                    case "whatsNew": e.whatsNew = truncate(json.readScalarAsString(), 1500); break;
                    case "suggestedVersionCode":
                        try { e.suggestedVersionCode = Long.parseLong(json.readScalarAsString().trim()); }
                        catch (Exception ex) { e.suggestedVersionCode = 0; }
                        break;
                    case "suggestedVersionName": e.suggestedVersionName = json.readScalarAsString(); break;
                    case "lastUpdated": e.lastUpdated = json.readLong(); break;
                    case "added": e.added = json.readLong(); break;
                    case "categories": e.categories = readStringArray(json); break;
                    case "localized": parseLocalized(json, loc, locLang, locShots, locTabletShots); break;
                    default: json.skipValue(); break;
                }
                if (json.consume(',')) continue;
                json.expect('}');
                break;
            }
        }
        for (int i = 0; i < 4; i++) {
            if (loc[i][0] != null || loc[i][1] != null || loc[i][2] != null) {
                if (e.name.isEmpty() && loc[i][0] != null) e.name = loc[i][0];
                if (e.summary.isEmpty() && loc[i][1] != null) e.summary = loc[i][1];
                if (e.description.isEmpty() && loc[i][2] != null) e.description = loc[i][2];
                if (e.whatsNew.isEmpty() && loc[i][3] != null) e.whatsNew = loc[i][3];
                if (!e.name.isEmpty() && !e.summary.isEmpty()) break;
            }
        }
        // capturas de tela: primeiro idioma preferido que tiver (0.8.0).
        // URL publica: <repo>/<pacote>/<locale>/phoneScreenshots/<arquivo>
        for (int i = 0; i < 4; i++) {
            List<String> shots = locShots[i] != null && !locShots[i].isEmpty()
                    ? locShots[i] : locTabletShots[i];
            if (shots != null && !shots.isEmpty() && locLang[i] != null) {
                String kind = shots == locShots[i] ? "phoneScreenshots" : "sevenInchScreenshots";
                for (String file : shots) {
                    if (e.screenshots.size() >= 10) break;
                    if (file != null && !file.isEmpty()) {
                        e.screenshots.add(repoBase + "/" + e.packageName + "/"
                                + locLang[i] + "/" + kind + "/" + file);
                    }
                }
                break;
            }
        }
        for (int i = 0; i < 4; i++) {
            if (loc[i][5] != null && !loc[i][5].isEmpty() && locLang[i] != null) {
                e.featureGraphic = repoBase + "/" + e.packageName + "/"
                        + locLang[i] + "/" + loc[i][5];
                break;
            }
        }
        // icone localizado: primeiro idioma preferido que tiver um
        for (int i = 0; i < 4; i++) {
            if (loc[i][4] != null && !loc[i][4].isEmpty()) {
                e.iconLocalized = loc[i][4];
                e.iconLocale = locLang[i] == null ? "" : locLang[i];
                break;
            }
        }
        if (e.name.isEmpty()) e.name = e.packageName;
        return e;
    }

    private void parseLocalized(MiniJson json, String[][] loc, String[] locLang,
                                List<String>[] locShots,
                                List<String>[] locTabletShots) throws IOException {
        if (json.peekChar() != '{') { json.skipValue(); return; }
        json.expect('{');
        if (json.consume('}')) return;
        while (true) {
            String locale = json.readString();
            json.expect(':');
            int slot;
            if (locale.equalsIgnoreCase("pt-BR")) slot = 0;
            else if (locale.toLowerCase().startsWith("pt")) slot = 1;
            else if (locale.equalsIgnoreCase("en-US") || locale.equalsIgnoreCase("en")) slot = 2;
            else slot = 3;
            if (slot < 3 || loc[3][0] == null) {
                if (locLang[slot] == null) locLang[slot] = locale;
                parseLocaleFields(json, loc[slot], locShots, locTabletShots, slot);
            } else {
                json.skipValue();
            }
            if (json.consume(',')) continue;
            json.expect('}');
            return;
        }
    }

    private void parseLocaleFields(MiniJson json, String[] fields,
                                   List<String>[] locShots,
                                   List<String>[] locTabletShots, int slot) throws IOException {
        if (json.peekChar() != '{') { json.skipValue(); return; }
        json.expect('{');
        if (json.consume('}')) return;
        while (true) {
            String key = json.readString();
            json.expect(':');
            switch (key) {
                case "name": fields[0] = json.readScalarAsString(); break;
                case "summary": fields[1] = json.readScalarAsString(); break;
                case "description": fields[2] = truncate(json.readScalarAsString(), 3000); break;
                case "whatsNew": fields[3] = truncate(json.readScalarAsString(), 1500); break;
                case "icon": fields[4] = json.readScalarAsString(); break;
                case "featureGraphic": fields[5] = json.readScalarAsString(); break;
                case "phoneScreenshots":
                    if (locShots[slot] == null) locShots[slot] = readStringArray(json);
                    else json.skipValue();
                    break;
                case "sevenInchScreenshots":
                case "tenInchScreenshots":
                    if (locTabletShots[slot] == null) locTabletShots[slot] = readStringArray(json);
                    else json.skipValue();
                    break;
                default: json.skipValue(); break;
            }
            if (json.consume(',')) continue;
            json.expect('}');
            return;
        }
    }

    private void parsePackages(MiniJson json, Map<String, AppEntry> apps) throws IOException {
        json.expect('{');
        if (json.consume('}')) return;
        while (true) {
            String pkg = json.readString();
            json.expect(':');
            AppEntry e = apps.get(pkg);
            if (e == null) {
                json.skipValue();
            } else {
                parseVersions(json, e);
            }
            if (json.consume(',')) continue;
            json.expect('}');
            return;
        }
    }

    private void parseVersions(MiniJson json, AppEntry e) throws IOException {
        json.expect('[');
        if (json.consume(']')) return;
        boolean foundSuggested = false;
        while (true) {
            // le a versao inteira para campos temporarios; fica com a sugerida
            // ou, se ela nao existir, com a primeira (mais recente) da lista
            Version v = parseVersion(json);
            boolean isSuggested = e.suggestedVersionCode > 0 && v.versionCode == e.suggestedVersionCode;
            if (isSuggested || (!foundSuggested && e.apkName.isEmpty())) {
                apply(e, v);
                if (isSuggested) foundSuggested = true;
            }
            if (json.consume(',')) continue;
            json.expect(']');
            return;
        }
    }

    private static class Version {
        String apkName = "", hash = "", versionName = "";
        long size = 0, versionCode = 0;
        int minSdk = 0;
        List<String> permissions = new ArrayList<>();
        List<String> nativeCode = new ArrayList<>();
    }

    private Version parseVersion(MiniJson json) throws IOException {
        Version v = new Version();
        if (json.peekChar() != '{') { json.skipValue(); return v; }
        json.expect('{');
        if (!json.consume('}')) {
            while (true) {
                String key = json.readString();
                json.expect(':');
                switch (key) {
                    case "apkName": v.apkName = json.readScalarAsString(); break;
                    case "hash": v.hash = json.readScalarAsString(); break;
                    case "versionName": v.versionName = json.readScalarAsString(); break;
                    case "versionCode": v.versionCode = json.readLong(); break;
                    case "size": v.size = json.readLong(); break;
                    case "minSdkVersion": v.minSdk = (int) json.readLong(); break;
                    case "nativecode": v.nativeCode = readStringArray(json); break;
                    case "uses-permission": v.permissions = readPermissions(json); break;
                    default: json.skipValue(); break;
                }
                if (json.consume(',')) continue;
                json.expect('}');
                break;
            }
        }
        return v;
    }

    private void apply(AppEntry e, Version v) {
        e.apkName = v.apkName;
        e.hash = v.hash;
        e.size = v.size;
        e.minSdk = v.minSdk;
        e.versionCode = v.versionCode;
        e.versionName = v.versionName.isEmpty() ? e.suggestedVersionName : v.versionName;
        e.permissions = v.permissions;
        e.nativeCode = v.nativeCode;
    }

    private List<String> readStringArray(MiniJson json) throws IOException {
        List<String> out = new ArrayList<>();
        if (json.peekChar() != '[') { json.skipValue(); return out; }
        json.expect('[');
        if (json.consume(']')) return out;
        while (true) {
            if (json.peekChar() == '"') out.add(json.readString());
            else json.skipValue();
            if (json.consume(',')) continue;
            json.expect(']');
            return out;
        }
    }

    /** uses-permission: [["android.permission.INTERNET", null], ...] */
    private List<String> readPermissions(MiniJson json) throws IOException {
        List<String> out = new ArrayList<>();
        if (json.peekChar() != '[') { json.skipValue(); return out; }
        json.expect('[');
        if (json.consume(']')) return out;
        while (true) {
            if (json.peekChar() == '[') {
                json.expect('[');
                if (!json.consume(']')) {
                    String perm = json.readScalarAsString();
                    if (!perm.isEmpty() && out.size() < 60) out.add(perm);
                    while (json.consume(',')) json.skipValue();
                    json.expect(']');
                }
            } else if (json.peekChar() == '"') {
                out.add(json.readString());
            } else {
                json.skipValue();
            }
            if (json.consume(',')) continue;
            json.expect(']');
            return out;
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
