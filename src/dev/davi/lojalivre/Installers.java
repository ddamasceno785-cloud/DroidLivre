package dev.davi.lojalivre;

import java.text.Normalizer;
import java.util.Locale;

/** Central de instaladores: metodos, nomes, descricoes e estado honesto.
 *  Logica pura (testavel na JVM); a deteccao real no aparelho e a
 *  execucao de cada metodo ficam no MainActivity. */
public class Installers {
    public static final String SHIZUKU = "shizuku";
    public static final String SYSTEM = "sistema";
    public static final String INSTALLERX = "installerx";
    public static final String ROOT = "root";
    public static final String SESSION = "sessao";
    public static final String SHARE = "compartilhar";

    public static final String[] METHODS = {
            SHIZUKU, INSTALLERX, SESSION, SYSTEM, ROOT, SHARE
    };

    /** Pacotes conhecidos do InstallerX / InstallerX Revived. */
    public static final String[] INSTALLERX_PACKAGES = {
            "com.rosan.installer.x.revived",
            "com.rosan.installer.x",
            "com.rosan.installer"
    };

    public static String label(String method) {
        if (SHIZUKU.equals(method)) return "Shizuku";
        if (SYSTEM.equals(method)) return "Instalador do celular";
        if (INSTALLERX.equals(method)) return "InstallerX Revived";
        if (ROOT.equals(method)) return "Root";
        if (SESSION.equals(method)) return "Sessão do Android";
        if (SHARE.equals(method)) return "Salvar e compartilhar";
        return "Shizuku";
    }

    public static String description(String method) {
        if (SHIZUKU.equals(method)) {
            return "Instala direto, sem telas do sistema. Recomendado neste aparelho.";
        }
        if (SYSTEM.equals(method)) {
            return "Caminho normal do Android; pode recusar com trava de FRP ativa.";
        }
        if (INSTALLERX.equals(method)) {
            return "Envia o APK para o InstallerX Revived instalar.";
        }
        if (ROOT.equals(method)) {
            return "Instala como root (su), só se o aparelho tiver root funcionando.";
        }
        if (SESSION.equals(method)) {
            return "PackageInstaller do Android, com confirmação na tela.";
        }
        if (SHARE.equals(method)) {
            return "Baixa o arquivo e abre o compartilhamento para outro instalador.";
        }
        return "";
    }

    /** Estado de um metodo no aparelho, para a central e o seletor. */
    public static class State {
        public final String method;
        public final boolean available;
        public final String detail;
        State(String method, boolean available, String detail) {
            this.method = method;
            this.available = available;
            this.detail = detail;
        }
    }

    /**
     * Monta os estados a partir do que foi detectado no aparelho.
     * rootState: "sim", "nao" ou "desconhecido" (ainda nao testado).
     */
    public static State[] states(boolean shizukuActive, boolean shizukuGranted,
                                 boolean installerxInstalled, String rootState) {
        boolean rootOk = "sim".equals(rootState);
        return new State[]{
                new State(SHIZUKU, shizukuActive,
                        !shizukuActive ? "Indisponível: Shizuku não está ativo"
                                : shizukuGranted ? "Disponível e autorizado"
                                : "Disponível: pede autorização ao instalar"),
                new State(INSTALLERX, installerxInstalled,
                        installerxInstalled ? "Disponível: instalado neste aparelho"
                                : "Indisponível: InstallerX Revived não está instalado"),
                new State(SESSION, true,
                        "Disponível: o Android pede confirmação"),
                new State(SYSTEM, true,
                        "Disponível: pode recusar com trava de FRP"),
                new State(ROOT, rootOk,
                        rootOk ? "Disponível: root respondeu neste aparelho"
                                : "nao".equals(rootState)
                                        ? "Indisponível: sem root funcionando"
                                        : "Ainda não testado neste aparelho"),
                new State(SHARE, true,
                        "Disponível: baixa e compartilha o arquivo"),
        };
    }

    public static State stateFor(State[] states, String method) {
        if (states != null) {
            for (State s : states) if (s.method.equals(method)) return s;
        }
        return new State(method, false, "Indisponível");
    }

    /** Nome legivel e seguro para salvar em Downloads/DroidLivre/. */
    public static String savedFileName(String appName, String versionName,
                                       String packageName) {
        String base = appName == null || appName.trim().isEmpty()
                ? (packageName == null ? "app" : packageName) : appName.trim();
        base = Normalizer.normalize(base, Normalizer.Form.NFD)
                .replaceAll("\\p{Mn}+", "");
        base = base.replaceAll("[^A-Za-z0-9._-]+", "-")
                .replaceAll("-+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isEmpty()) base = "app";
        if (base.length() > 60) base = base.substring(0, 60);
        String version = versionName == null ? "" : versionName.trim()
                .replaceAll("[^A-Za-z0-9._-]+", "-")
                .replaceAll("^-+|-+$", "");
        String name = version.isEmpty() ? base : base + "-" + version;
        if (!name.toLowerCase(Locale.ROOT).endsWith(".apk")) name += ".apk";
        return name;
    }
}
