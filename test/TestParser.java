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

        // 6) GitHub: parse de release (asset certo, digest, versao)
        String release = "{\"tag_name\":\"v1.13.1\",\"published_at\":\"2026-12-01T10:00:00Z\","
                + "\"body\":\"Novidades\\n- correcoes\",\"assets\":["
                + "{\"name\":\"Seal-1.13.1-x86_64-release.apk\",\"size\":111,\"digest\":\"sha256:aaaa\","
                + "\"browser_download_url\":\"https://github.com/JunkFood02/Seal/releases/download/v1.13.1/x86.apk\"},"
                + "{\"name\":\"Seal-1.13.1-universal-release.apk\",\"size\":222,"
                + "\"digest\":\"sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef\","
                + "\"browser_download_url\":\"https://github.com/JunkFood02/Seal/releases/download/v1.13.1/universal.apk\"}]}";
        GithubSource.Project seal = null;
        for (GithubSource.Project pr : GithubSource.CURATED) {
            if (pr.repo.equals("JunkFood02/Seal")) seal = pr;
        }
        AppEntry gh = GithubSource.parseRelease(release, seal);
        check("github release parseia", gh != null && "github".equals(gh.source));
        check("github escolhe universal, nao x86", gh != null
                && gh.apkName.contains("universal") && gh.size == 222);
        check("github digest vira hash", gh != null && gh.hash.length() == 64);
        check("github versao da tag", gh != null && gh.versionName.equals("1.13.1")
                && gh.versionCode > 0 && gh.lastUpdated > 0);
        check("github hasApk e url direta", gh != null && gh.hasApk()
                && gh.apkUrl().startsWith("https://github.com/"));
        check("github icone do dono", gh != null
                && gh.iconUrl().equals("https://github.com/JunkFood02.png?size=128"));
        check("github curados >= 12", GithubSource.CURATED.length >= 12);
        check("github repo input url", GithubSource.parseRepoInput(
                "https://github.com/localsend/localsend/").equals("localsend/localsend"));
        boolean ghInvalid = false;
        try { GithubSource.parseRepoInput("sem-barra"); }
        catch (IllegalArgumentException e) { ghInvalid = true; }
        check("github repo invalido rejeitado", ghInvalid);

        // 7) Algoritmo Para voce: historico Multimidia/Internet prioriza essas
        Recommender rec = new Recommender();
        List<AppEntry> catalog = new ArrayList<>();
        String[][] fake = {
            {"a.video", "Video Livre", "player de video e musica", "Multimedia"},
            {"a.musica", "Musica Livre", "player de musica offline", "Multimedia"},
            {"a.chat", "Chat Livre", "mensagens pela internet", "Internet"},
            {"a.banco", "Banco Livre", "financas e contas", "Finance Manager"},
            {"a.jogo", "Jogo Livre", "jogo de logica", "Puzzle Game"},
            {"a.foto", "Foto Livre", "galeria de fotos e video", "Multimedia"},
        };
        for (String[] f : fake) {
            AppEntry e = new AppEntry();
            e.packageName = f[0]; e.name = f[1]; e.summary = f[2];
            e.categories.add(f[3]);
            e.apkName = f[0] + ".apk"; e.hash = "0123456789abcdef0123456789abcdef";
            e.lastUpdated = System.currentTimeMillis();
            catalog.add(e);
        }
        rec.record(catalog.get(0), 5.0);   // instalou video
        rec.record(catalog.get(1), 1.0);   // abriu musica
        rec.recordCategory("Internet");
        rec.recordSearch("video musica");
        Set<String> installed = new HashSet<>(Arrays.asList("a.video"));
        List<AppEntry> reco = rec.recommend(catalog, installed,
                System.currentTimeMillis(), 4);
        check("reco exclui instalado", !reco.contains(catalog.get(0)));
        check("reco prioriza multimidia/internet no topo",
                reco.size() >= 2 && (reco.get(0).categories.contains("Multimedia")
                        || reco.get(0).categories.contains("Internet")));
        check("reco banco/jogo nao lideram",
                !reco.get(0).packageName.equals("a.banco")
                        && !reco.get(0).packageName.equals("a.jogo"));
        Map<String, String> catNames = new HashMap<>();
        catNames.put("Multimedia", "Multimídia");
        check("reco motivo legivel", rec.reason(catalog.get(5), catNames)
                .contains("Multimídia"));
        Recommender restored = Recommender.deserialize(rec.serialize());
        check("reco persiste sinais", restored.hasSignals()
                && restored.score(catalog.get(5), System.currentTimeMillis()) > 0);
        rec.clear();
        check("reco apagar aprendizado", !rec.hasSignals());

        // 8) Busca/desempenho (0.7.1): catalogo real expandido p/ 6134 apps,
        // como no aparelho do Davi. Antes: busca "t" ~272 ms e recommend
        // ~293 ms na JVM da VM, na thread principal, a cada tecla/aba.
        List<AppEntry> big = new ArrayList<>(apps);
        int extra = 0;
        while (big.size() < 6134) {
            AppEntry src = apps.get(extra++ % apps.size());
            AppEntry e = new AppEntry();
            e.packageName = src.packageName + ".extra" + extra;
            e.name = src.name; e.summary = src.summary; e.author = src.author;
            e.categories = src.categories; e.lastUpdated = src.lastUpdated;
            e.added = src.added; e.apkName = src.apkName; e.hash = src.hash;
            e.versionCode = src.versionCode; e.versionName = src.versionName;
            big.add(e);
        }
        for (AppEntry e : big) e.prepareSearchText();
        Recommender recPerf = new Recommender();
        for (int k = 0; k < 30; k++) recPerf.record(big.get(k * 37 % big.size()), 2.0);
        long nowPerf = System.currentTimeMillis();
        for (String q : new String[]{"t", "te", "ter", "termux"}) {
            long best = Long.MAX_VALUE;
            SearchEngine.Result r = null;
            for (int rep = 0; rep < 3; rep++) {
                long ts = System.nanoTime();
                r = SearchEngine.search(big, q, recPerf, nowPerf, null);
                best = Math.min(best, System.nanoTime() - ts);
            }
            System.out.printf("busca nova '%s': %d resultados, %.1f ms%n",
                    q, r.total, best / 1e6);
            check("busca '" + q + "' rapida (<150 ms na VM)", best / 1e6 < 150);
        }
        SearchEngine.Result termux = SearchEngine.search(big, "termux", recPerf, nowPerf, null);
        check("busca termux acha resultados", termux.total > 0);
        check("busca termux: Termux no topo (relevancia manda)",
                !termux.apps.isEmpty()
                        && termux.apps.get(0).displayName().equalsIgnoreCase("Termux"));
        SearchEngine.Result multi = SearchEngine.search(big, "termux terminal", null, nowPerf, null);
        check("busca multi-termo exige todos os termos",
                multi.total > 0 && multi.total <= termux.total);
        SearchEngine.Result accent = SearchEngine.search(big, "musica", null, nowPerf, null);
        SearchEngine.Result accent2 = SearchEngine.search(big, "música", null, nowPerf, null);
        check("busca sem acento casa com acento", accent.total == accent2.total);
        SearchEngine.Result cancelled = SearchEngine.search(big, "t", recPerf, nowPerf,
                new SearchEngine.Cancel() {
                    public boolean cancelled() { return true; }
                });
        check("busca obsoleta cancela cedo", cancelled.cancelled);
        long bestReco = Long.MAX_VALUE;
        for (int rep = 0; rep < 3; rep++) {
            long tr = System.nanoTime();
            recPerf.recommend(big, new HashSet<String>(), nowPerf, 12);
            bestReco = Math.min(bestReco, System.nanoTime() - tr);
        }
        System.out.printf("recommend(12) novo: %.1f ms%n", bestReco / 1e6);
        check("recommend rapido (<150 ms na VM)", bestReco / 1e6 < 150);
        check("indice de busca com autor/categoria",
                big.get(0).searchText.contains(AppEntry.fold(big.get(0).author))
                        || big.get(0).author.isEmpty());

        // 9) 0.8.0: capturas de tela do indice real
        int comShots = 0, comFeature = 0;
        AppEntry termuxApp = null;
        for (AppEntry e : apps) {
            if (!e.screenshots.isEmpty()) comShots++;
            if (!e.featureGraphic.isEmpty()) comFeature++;
            if (e.packageName.equals("com.termux")) termuxApp = e;
        }
        System.out.println("comShots=" + comShots + "/" + apps.size()
                + " comFeature=" + comFeature);
        check("maioria dos apps com capturas resolviveis", comShots > apps.size() * 0.7);
        check("featureGraphic capturado", comFeature > 1000);
        check("termux tem capturas com URL do repo", termuxApp != null
                && !termuxApp.screenshots.isEmpty()
                && termuxApp.screenshots.get(0).startsWith(
                        "https://f-droid.org/repo/com.termux/")
                && termuxApp.screenshots.get(0).contains("/phoneScreenshots/"));
        check("capturas limitadas a 10", apps.stream()
                .allMatch(e -> e.screenshots.size() <= 10));
        String miniShots = "{\"apps\":[{\"packageName\":\"a.b\",\"name\":\"Teste\","
                + "\"localized\":{\"en-US\":{\"phoneScreenshots\":[\"1.png\",\"2.png\"],"
                + "\"featureGraphic\":\"featureGraphic_x=.png\"}},"
                + "\"suggestedVersionCode\":\"5\",\"lastUpdated\":123}],"
                + "\"packages\":{\"a.b\":[{\"apkName\":\"a.b_5.apk\","
                + "\"hash\":\"0123456789abcdef0123456789abcdef\","
                + "\"versionName\":\"1.0\",\"versionCode\":5,\"size\":1000,"
                + "\"minSdkVersion\":26}]}}";
        List<AppEntry> shotApps = new IndexParser("https://x/repo", "X", null)
                .parse(new StringReader(miniShots));
        check("screenshot URL montada", shotApps.size() == 1
                && shotApps.get(0).screenshots.size() == 2
                && shotApps.get(0).screenshots.get(0)
                        .equals("https://x/repo/a.b/en-US/phoneScreenshots/1.png")
                && shotApps.get(0).featureGraphic
                        .equals("https://x/repo/a.b/en-US/featureGraphic_x=.png"));

        // 10) 0.8.0: GitHub busca/metadados/README
        check("github curados >= 55", GithubSource.CURATED.length >= 55);
        String searchJson = "{\"total_count\":2,\"items\":["
                + "{\"full_name\":\"localsend/localsend\",\"description\":\"Envia arquivos\","
                + "\"language\":\"Dart\",\"stargazers_count\":42000,"
                + "\"default_branch\":\"main\",\"pushed_at\":\"2026-12-20T10:00:00Z\","
                + "\"license\":{\"spdx_id\":\"Apache-2.0\"},"
                + "\"owner\":{\"login\":\"localsend\",\"avatar_url\":\"https://avatars.example/1\"}},"
                + "{\"full_name\":\"a/b\",\"description\":null,\"language\":null,"
                + "\"stargazers_count\":3,\"license\":null,\"owner\":{\"login\":\"a\"}}]}";
        List<GithubSource.RepoInfo> found = GithubSource.parseSearchResults(searchJson);
        check("busca github parseia itens", found.size() == 2
                && found.get(0).repo.equals("localsend/localsend")
                && found.get(0).stars == 42000
                && found.get(0).language.equals("Dart")
                && found.get(0).license.equals("Apache-2.0")
                && found.get(0).avatarUrl.equals("https://avatars.example/1"));
        String readme = "# App\n![badge](https://img.shields.io/badge/x.svg)\n"
                + "![tela](docs/screenshot1.png)\n"
                + "<img src=\"https://github.com/a/b/blob/main/shots/2.png\">\n"
                + "![logo](assets/logo.png)\n";
        List<String> readmeImgs = GithubSource.extractReadmeImages(readme, "a/b", "main");
        check("readme imagens sem badge/logo", readmeImgs.size() == 2
                && readmeImgs.get(0).equals(
                        "https://raw.githubusercontent.com/a/b/main/docs/screenshot1.png")
                && readmeImgs.get(1).equals(
                        "https://raw.githubusercontent.com/a/b/main/shots/2.png"));

        // 11) 0.8.0: filtros, ordenacao e sugestoes da pesquisa
        List<AppEntry> filt = new ArrayList<>();
        String[][] fake2 = {
            {"f.um", "Video Um", "player", "Multimedia", "fdroid"},
            {"f.dois", "Video Dois", "player", "Multimedia", "github"},
            {"f.tres", "Video Tres", "player", "Internet", "github"},
        };
        for (int i = 0; i < fake2.length; i++) {
            AppEntry e = new AppEntry();
            e.packageName = fake2[i][0]; e.name = fake2[i][1]; e.summary = fake2[i][2];
            e.categories.add(fake2[i][3]); e.source = fake2[i][4];
            e.size = (3 - i) * 1000L; e.lastUpdated = 1000L * (i + 1);
            e.prepareSearchText();
            filt.add(e);
        }
        SearchEngine.Options onlyGh = new SearchEngine.Options();
        onlyGh.source = "github";
        check("filtro fonte github", SearchEngine.search(filt, "video", null,
                System.currentTimeMillis(), null, onlyGh).total == 2);
        SearchEngine.Options catOpt = new SearchEngine.Options();
        catOpt.category = "Internet";
        check("filtro categoria", SearchEngine.search(filt, "video", null,
                System.currentTimeMillis(), null, catOpt).total == 1);
        SearchEngine.Options instOpt = new SearchEngine.Options();
        instOpt.installedOnly = true;
        instOpt.installed = new HashSet<>(Arrays.asList("f.um"));
        check("filtro instalados", SearchEngine.search(filt, "video", null,
                System.currentTimeMillis(), null, instOpt).total == 1);
        SearchEngine.Options sizeOpt = new SearchEngine.Options();
        sizeOpt.sort = "tamanho";
        SearchEngine.Result bySize = SearchEngine.search(filt, "video", null,
                System.currentTimeMillis(), null, sizeOpt);
        check("ordenacao menor tamanho", bySize.apps.get(0).packageName.equals("f.tres"));
        SearchEngine.Options nameOpt = new SearchEngine.Options();
        nameOpt.sort = "nome";
        check("ordenacao nome", SearchEngine.search(filt, "video", null,
                System.currentTimeMillis(), null, nameOpt)
                .apps.get(0).packageName.equals("f.dois"));
        List<String> sugg = SearchEngine.suggest(filt, "vid", 5);
        check("sugestoes enquanto digita", sugg.size() == 3
                && sugg.get(0).startsWith("Video"));

        // 12) 0.8.1: decode dimensionado com teto de pixels (crash/OOM)
        // captura 1080x2400 no carrossel (alvo 480): sample 4 = 270x600,
        // leve para rolar com varias capturas na tela ao mesmo tempo
        check("sample captura carrossel", ImageMath.computeSampleSize(1080, 2400, 480) == 4);
        // tela cheia (alvo 900): teto de pixels forca sample 2 mesmo
        // cabendo no lado alvo, senao seriam ~10 MB em ARGB
        check("sample tela cheia com teto de pixels",
                ImageMath.computeSampleSize(1080, 2400, 900) == 2);
        long shotBytes = ImageMath.estimatedBytes(1080, 2400,
                ImageMath.computeSampleSize(1080, 2400, 900), 2); // RGB_565
        check("captura tela cheia <= ~1,3 MB em RGB_565", shotBytes <= 1_400_000);
        check("sample arte gigante", ImageMath.computeSampleSize(8000, 8000, 900) >= 8);
        check("sample icone pequeno nao reduz demais",
                ImageMath.computeSampleSize(512, 512, 192) == 2
                        && ImageMath.computeSampleSize(192, 192, 192) == 1);
        check("sample dimensoes invalidas nao quebra",
                ImageMath.computeSampleSize(0, -5, 480) == 1
                        && ImageMath.computeSampleSize(100, 100, 0) >= 1);
        // app sem captura: secao simplesmente nao aparece (lista vazia)
        AppEntry semShot = new AppEntry();
        check("app sem captura tem lista vazia (sem secao)",
                semShot.screenshots != null && semShot.screenshots.isEmpty());


        // 13) 0.9.0: auto-atualizacao, instaladores, arquivo e afinidade
        check("versao 0.9.0 mais nova que 0.8.1",
                SelfUpdate.isNewer("0.9.0", "0.8.1")
                        && SelfUpdate.isNewer("v1.0.0", "0.9.9")
                        && !SelfUpdate.isNewer("0.8.1", "0.8.1")
                        && !SelfUpdate.isNewer("0.8.0", "0.9.0")
                        && SelfUpdate.compare("0.10.0", "0.9.0") > 0);
        String selfJson = "{\"tag_name\":\"v0.9.0\","
                + "\"published_at\":\"2026-12-26T10:00:00Z\","
                + "\"body\":\"Novidades da loja\",\"assets\":["
                + "{\"name\":\"outro.apk\",\"size\":1,"
                + "\"browser_download_url\":\"https://github.com/x/outro.apk\"},"
                + "{\"name\":\"DroidLivre-0.9.0.apk\",\"size\":300000,"
                + "\"digest\":\"sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef\","
                + "\"browser_download_url\":\"https://github.com/ddamasceno785-cloud/DroidLivre/releases/download/v0.9.0/DroidLivre-0.9.0.apk\"}]}";
        SelfUpdate.Release self = SelfUpdate.parseRelease(selfJson);
        check("self-update parseia release da loja", self != null
                && self.version.equals("0.9.0") && self.hasApk()
                && self.apkName.equals("DroidLivre-0.9.0.apk")
                && self.hash.length() == 64 && self.size == 300000);
        AppEntry selfEntry = SelfUpdate.toAppEntry(self);
        check("self-update vira download verificado", selfEntry.hasApk()
                && selfEntry.packageName.equals("dev.davi.lojalivre"));
        check("nome de arquivo salvo legivel",
                Installers.savedFileName("Não Faça Barulho", "0.6.3", "a.b")
                        .equals("Nao-Faca-Barulho-0.6.3.apk")
                        && Installers.savedFileName("", "", "com.termux")
                                .equals("com.termux.apk")
                        && Installers.savedFileName("A/B:C", "1.0 beta", "a.b")
                                .equals("A-B-C-1.0-beta.apk"));
        Installers.State[] states = Installers.states(true, true, false, "nao");
        check("instaladores: estados honestos",
                Installers.stateFor(states, Installers.SHIZUKU).available
                        && !Installers.stateFor(states, Installers.INSTALLERX).available
                        && !Installers.stateFor(states, Installers.ROOT).available
                        && Installers.stateFor(states, Installers.SESSION).available
                        && Installers.stateFor(states, Installers.SHARE).available
                        && states.length == 6);
        Installers.State[] states2 = Installers.states(false, false, true, "sim");
        check("instaladores: installerx e root detectados",
                Installers.stateFor(states2, Installers.INSTALLERX).available
                        && Installers.stateFor(states2, Installers.ROOT).available
                        && !Installers.stateFor(states2, Installers.SHIZUKU).available);
        // afinidade: sem repetir entre prateleiras, sem instalados
        Recommender recAff = new Recommender();
        List<AppEntry> affCatalog = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            AppEntry e = new AppEntry();
            e.packageName = "aff." + i;
            e.name = "App " + i;
            e.summary = "video musica player " + i;
            e.author = i < 8 ? "AutorVideo" : "Outro";
            e.categories.add(i < 12 ? "Multimedia" : "Internet");
            e.apkName = "aff" + i + ".apk";
            e.hash = "0123456789abcdef0123456789abcdef";
            e.lastUpdated = System.currentTimeMillis() - i * 1000L;
            e.prepareSearchText();
            affCatalog.add(e);
        }
        recAff.record(affCatalog.get(0), 5.0);
        recAff.record(affCatalog.get(1), 5.0);
        Set<String> affInstalled = new HashSet<>(Arrays.asList("aff.0", "aff.1"));
        List<AppEntry> affForYou = recAff.recommend(affCatalog, affInstalled,
                System.currentTimeMillis(), 4);
        Set<String> affUsed = new HashSet<>();
        for (AppEntry e : affForYou) affUsed.add(e.packageName);
        List<Recommender.Shelf> affShelves = recAff.affinityShelves(
                affCatalog, affInstalled, affUsed,
                System.currentTimeMillis(), 6, 3);
        boolean affNoRepeat = true;
        Set<String> seen = new HashSet<>(affUsed);
        for (Recommender.Shelf shelf : affShelves) {
            for (AppEntry e : shelf.apps) {
                if (!seen.add(e.packageName)) affNoRepeat = false;
                if (affInstalled.contains(e.packageName)) affNoRepeat = false;
            }
        }
        check("afinidade gera prateleiras", !affShelves.isEmpty());
        check("afinidade sem repeticao nem instalados", affNoRepeat);
        check("afinidade categoria forte no topo",
                recAff.topCategories(1).contains("Multimedia"));
        Recommender cold = new Recommender();
        check("comeco frio sem afinidade inventada",
                cold.affinityShelves(affCatalog, new HashSet<String>(),
                        null, System.currentTimeMillis(), 6, 3).isEmpty());
        // asset errado da release nunca vence (webview/testkey)
        check("asset webview/testkey penalizado",
                GithubSource.assetScore("arm64_ChromePublic.apk")
                        > GithubSource.assetScore("arm64_SystemWebView.apk")
                        && GithubSource.assetScore("app.apk")
                                > GithubSource.assetScore("app-testkey.apk"));
        Set<String> curatedRepos = new HashSet<>();
        boolean curatedDup = false;
        for (GithubSource.Project pr : GithubSource.CURATED) {
            if (!curatedRepos.add(pr.repo.toLowerCase())) curatedDup = true;
        }
        check("curados github sem duplicado", !curatedDup);
        System.out.println("curados github=" + GithubSource.CURATED.length);

        System.out.println("RESULTADO " + passed + "/" + (passed + failed));
        if (failed > 0) System.exit(1);
    }
}
