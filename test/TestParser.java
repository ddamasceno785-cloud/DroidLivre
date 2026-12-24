import dev.davi.lojalivre.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

public class TestParser {
    static int passed = 0, failed = 0;
    static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + name);
        if (ok) passed++; else failed++;
    }
    public static void main(String[] args) throws Exception {
        // 1) parse do indice real completo
        long t0 = System.currentTimeMillis();
        List<AppEntry> apps;
        final int[] batches = {0};
        final int[] firstBatch = {0};
        // Reader sem buffer de proposito: o MiniJson precisa ser rapido sozinho
        try (Reader r = new InputStreamReader(
                new FileInputStream(args[0]), StandardCharsets.UTF_8)) {
            apps = new IndexParser("https://f-droid.org/repo", "F-Droid",
                    new IndexParser.Progress() {
                        public void onApps(int count) { }
                        public void onBatch(List<AppEntry> partial) {
                            batches[0]++;
                            if (firstBatch[0] == 0) firstBatch[0] = partial.size();
                        }
                    }).parse(r);
        }
        System.out.println("batches=" + batches[0] + " firstBatch=" + firstBatch[0]);
        check("lotes progressivos publicados", batches[0] > 5 && firstBatch[0] > 0);
        long ms = System.currentTimeMillis() - t0;
        System.out.println("apps=" + apps.size() + " parseMs=" + ms);
        check("indice real tem >4000 apps com APK", apps.size() > 4000);
        AppEntry droidify = null;
        for (AppEntry e : apps) if (e.packageName.equals("com.looker.droidify")) droidify = e;
        check("Droid-ify presente", droidify != null);
        if (droidify != null) {
            check("nome Droid-ify", droidify.displayName().equals("Droid-ify"));
            check("versao sugerida 780", droidify.versionCode == 780 && droidify.versionName.equals("0.7.8"));
            check("apkName", droidify.apkName.equals("com.looker.droidify_780.apk"));
            check("hash sha256", droidify.hash.equals("bb23d12e8b82a5cba906e61def49dc39c11468d2333633a72e107ca422e8f879"));
            check("tamanho", droidify.size == 5997579);
            check("minSdk 23", droidify.minSdk == 23);
            check("permissoes incluem INTERNET", droidify.permissions.contains("android.permission.INTERNET"));
            check("categorias", droidify.categories.contains("System"));
            check("icone url 320 primeiro", droidify.iconUrl().equals("https://f-droid.org/repo/icons-320/com.looker.droidify.780.png"));
            check("icone urls densidades", droidify.iconUrls().size() >= 6
                    && droidify.iconUrls().contains("https://f-droid.org/repo/icons-640/com.looker.droidify.780.png"));
            check("compativel arm64 sdk31", droidify.compatibleWith(31, new String[]{"arm64-v8a"}));
            check("update detectado", droidify.isUpdateFor(770) && !droidify.isUpdateFor(780) && !droidify.isUpdateFor(0));
        }
        int comIcone = 0, soLocalizado = 0;
        for (AppEntry e : apps) {
            if (e.hasIcon()) comIcone++;
            if (e.icon.isEmpty() && !e.iconLocalized.isEmpty()) soLocalizado++;
        }
        System.out.println("comIcone=" + comIcone + "/" + apps.size() + " soLocalizado=" + soLocalizado);
        check("quase todos com icone resolvivel", comIcone > apps.size() * 0.90);
        check("icone localizado capturado", soLocalizado > 1000);
        int semNome = 0, semResumo = 0;
        for (AppEntry e : apps) { if (e.displayName().isEmpty()) semNome++; if (e.summary.isEmpty()) semResumo++; }
        System.out.println("semNome=" + semNome + " semResumo=" + semResumo);
        check("todos com nome", semNome == 0);
        int comWhatsNew = 0, comAdded = 0;
        for (AppEntry e : apps) { if (!e.whatsNew.isEmpty()) comWhatsNew++; if (e.added > 0) comAdded++; }
        System.out.println("comWhatsNew=" + comWhatsNew + " comAdded=" + comAdded);
        check("whatsNew presente no indice real", comWhatsNew > 100);
        check("added presente (Novidades)", comAdded > 4000);

        // 2) hash de APK pequeno baixado confere com o indice
        if (args.length > 1 && droidify != null) {
            byte[] data = Files.readAllBytes(Paths.get(args[1]));
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            StringBuilder hex = new StringBuilder();
            for (byte b : md.digest(data)) hex.append(String.format("%02x", b));
            check("sha256 do APK baixado == indice", hex.toString().equals(droidify.hash));
        }
        // 3) formatacao
        check("formatSize MB", AppEntry.formatSize(5997579).equals("5.7 MB"));
        check("stripHtml", AppEntry.stripHtml("<b>Oi</b><br>mundo &amp; cia").equals("Oi\nmundo & cia"));
        // 4) abertura/progressivo: skipString com escapes e indice pequeno
        String mini = "{\"apps\":[{\"packageName\":\"a.b\",\"name\":\"Teste\","
                + "\"summary\":\"s\",\"added\":456,\"localized\":{\"en-US\":{\"icon\":\"icon_abc=.png\"},\"pt-BR\":{\"description\":\"x\\\"y\\\\z\\u00e7\",\"whatsNew\":\"novidade teste\"}},"
                + "\"suggestedVersionCode\":\"5\",\"lastUpdated\":123}],"
                + "\"packages\":{\"a.b\":[{\"apkName\":\"a.b_5.apk\",\"hash\":\"0123456789abcdef0123456789abcdef\","
                + "\"versionName\":\"1.0\",\"versionCode\":5,\"size\":1000,\"minSdkVersion\":26}]}}";
        List<AppEntry> small = new IndexParser("https://x/repo", "X", null)
                .parse(new StringReader(mini));
        check("indice pequeno com escapes parseia", small.size() == 1
                && small.get(0).hasApk() && small.get(0).versionCode == 5);
        if (!small.isEmpty()) {
            small.get(0).prepareSearchText();
            check("searchText pre-computado", small.get(0).searchText.contains("teste"));
            check("whatsNew localizado", small.get(0).whatsNew.equals("novidade teste"));
            check("added parseado", small.get(0).added == 456);
            check("icone localizado url", small.get(0).iconUrls().contains(
                    "https://x/repo/a.b/en-US/icon_abc=.png"));
        }
        // indice truncado/corrompido deve falhar rapido, nao travar
        boolean threw = false;
        try {
            new IndexParser("https://x/repo", "X", null)
                    .parse(new StringReader("{\"apps\":[{\"packageName\":\"a"));
        } catch (Exception e) { threw = true; }
        check("indice truncado gera erro (sem travar)", threw);
        // 4b) loja personalizada: validacao/normalizacao de URL
        RepoUrl r1 = RepoUrl.parse("https://exemplo.org/fdroid/repo/");
        check("url loja normaliza barra final", r1.base.equals("https://exemplo.org/fdroid/repo")
                && r1.fingerprint.isEmpty() && r1.defaultName().equals("exemplo.org"));
        RepoUrl r2 = RepoUrl.parse("https://exemplo.org/fdroid/repo?fingerprint=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef");
        check("url loja com fingerprint", r2.base.equals("https://exemplo.org/fdroid/repo")
                && r2.fingerprint.startsWith("0123456789ABCDEF"));
        RepoUrl r3 = RepoUrl.parse("exemplo.org/fdroid/repo/index-v1.json");
        check("url direta do indice volta pra base", r3.base.equals("https://exemplo.org/fdroid/repo"));
        String[] invalidas = {"http://exemplo.org/fdroid/repo", "", "https://sem-ponto/repo",
                "ftp://exemplo.org/repo", "https://exemplo.org/repo?fingerprint=xyz"};
        int rejeitadas = 0;
        for (String u : invalidas) {
            try { RepoUrl.parse(u); } catch (IllegalArgumentException e) { rejeitadas++; }
        }
        check("urls invalidas rejeitadas (" + rejeitadas + "/" + invalidas.length + ")",
                rejeitadas == invalidas.length);
        try {
            RepoUrl.parse("http://exemplo.org/fdroid/repo");
            check("http bloqueado com motivo", false);
        } catch (IllegalArgumentException e) {
            check("http bloqueado com motivo", e.getMessage().contains("HTTPS"));
        }
        // 5) indices reais das novas lojas: args[2..] = nome=arquivo
        for (int i = 2; i < args.length; i++) {
            String[] kv = args[i].split("=", 2);
            List<AppEntry> repoApps;
            try (Reader r = new InputStreamReader(new FileInputStream(kv[1]), StandardCharsets.UTF_8)) {
                repoApps = new IndexParser("https://repo.exemplo/repo", kv[0], null).parse(r);
            }
            int icons = 0;
            for (AppEntry e : repoApps) if (e.hasIcon()) icons++;
            System.out.println("repo " + kv[0] + " apps=" + repoApps.size() + " comIcone=" + icons);
            check("repo " + kv[0] + " parseia com APK", !repoApps.isEmpty());
            check("repo " + kv[0] + " icones resolviveis (Briar nao publica icone)", icons > 0 || kv[0].equals("briar"));
        }
        System.out.println("RESULTADO " + passed + "/" + (passed + failed));
        if (failed > 0) System.exit(1);
    }
}
