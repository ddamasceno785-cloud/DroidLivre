package dev.davi.lojalivre;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Validacao/normalizacao de URL de loja personalizada (repositorio F-Droid).
 * Logica pura, sem Android, para poder ser testada na JVM.
 *
 * Aceita a URL do repositorio (https://exemplo.org/fdroid/repo), a mesma com
 * fingerprint (https://exemplo.org/fdroid/repo?fingerprint=ABCD...) e ate a
 * URL direta do indice (.../repo/index-v1.json). So HTTPS: loja personalizada
 * em HTTP e bloqueada, porque o indice manda baixar e instalar APKs.
 */
public final class RepoUrl {
    public final String base;        // sem barra final, sem query
    public final String fingerprint; // pode ser ""
    public final String host;

    private RepoUrl(String base, String fingerprint, String host) {
        this.base = base;
        this.fingerprint = fingerprint;
        this.host = host;
    }

    public static RepoUrl parse(String raw) throws IllegalArgumentException {
        if (raw == null) throw new IllegalArgumentException("Informe a URL da loja.");
        String s = raw.trim();
        if (s.isEmpty()) throw new IllegalArgumentException("Informe a URL da loja.");
        if (!s.contains("://")) s = "https://" + s;
        URI uri;
        try {
            uri = new URI(s);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("URL inválida: " + raw.trim());
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if ("http".equals(scheme)) {
            throw new IllegalArgumentException(
                    "Loja em HTTP não é aceita por segurança: o índice manda baixar "
                    + "e instalar APKs, então precisa ser HTTPS.");
        }
        if (!"https".equals(scheme)) {
            throw new IllegalArgumentException("A URL precisa começar com https://");
        }
        String host = uri.getHost();
        if (host == null || host.isEmpty() || !host.contains(".")) {
            throw new IllegalArgumentException("URL sem endereço válido: " + raw.trim());
        }
        String fingerprint = "";
        String query = uri.getRawQuery();
        if (query != null) {
            for (String part : query.split("&")) {
                int eq = part.indexOf('=');
                if (eq > 0 && part.substring(0, eq).equalsIgnoreCase("fingerprint")) {
                    fingerprint = part.substring(eq + 1).trim().toUpperCase();
                }
            }
        }
        if (!fingerprint.isEmpty() && !fingerprint.matches("[0-9A-F]{16,128}")) {
            throw new IllegalArgumentException(
                    "Fingerprint inválida na URL (esperado hexadecimal).");
        }
        String path = uri.getPath() == null ? "" : uri.getPath();
        // URL direta do indice -> volta para a base do repositorio
        if (path.endsWith("/index-v1.json")) {
            path = path.substring(0, path.length() - "/index-v1.json".length());
        } else if (path.endsWith("/index-v2.json")) {
            path = path.substring(0, path.length() - "/index-v2.json".length());
        }
        while (path.endsWith("/")) path = path.substring(0, path.length() - 1);
        StringBuilder base = new StringBuilder("https://").append(host.toLowerCase());
        if (uri.getPort() > 0) base.append(':').append(uri.getPort());
        base.append(path);
        return new RepoUrl(base.toString(), fingerprint, host.toLowerCase());
    }

    /** Nome padrao da loja quando a pessoa nao digita um. */
    public String defaultName() {
        return host;
    }
}
