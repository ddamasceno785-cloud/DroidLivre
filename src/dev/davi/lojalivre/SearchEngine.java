package dev.davi.lojalivre;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Busca no catalogo (0.7.1), feita para rodar em segundo plano.
 *
 * Antes a busca rodava na thread principal a cada tecla e ordenava os
 * resultados chamando Recommender.score() a cada comparacao, com
 * tokenizacao por regex dentro do score: digitar "termux" passava por
 * "t" (~6 mil resultados), "te", "ter"... cada um travando a interface.
 * No Moto e22 isso virava 15-20 s ate o resultado aparecer.
 *
 * Agora: indice pre-computado (AppEntry.prepareSearchText), relevancia
 * calculada uma vez por resultado, recomendador como empurrao pequeno
 * (nao manda mais que o nome), cancelamento cooperativo quando o usuario
 * continua digitando e total separado da pagina exibida.
 */
public class SearchEngine {

    public interface Cancel {
        boolean cancelled();
    }

    /** Filtros e ordenacao da pesquisa avancada (0.8.0). */
    public static class Options {
        public String source = "";       // "" = tudo, "github", "fdroid"
        public String category = "";     // categoria do indice ou ""
        public boolean installedOnly = false;
        public Set<String> installed = null;
        public String sort = "relevancia"; // relevancia|recentes|nome|tamanho
    }

    public static class Result {
        public final List<AppEntry> apps; // ordenados por relevancia
        public final int total;
        public final boolean cancelled;

        Result(List<AppEntry> apps, boolean cancelled) {
            this.apps = apps;
            this.total = apps.size();
            this.cancelled = cancelled;
        }
    }

    /**
     * @param catalog   foto do catalogo (lista substituida atomicamente)
     * @param rawQuery  texto digitado
     * @param rec       recomendador ou null (sem influencia)
     * @param now       relogio para recencia
     * @param cancel    checado periodicamente; busca obsoleta desiste cedo
     */
    public static Result search(List<AppEntry> catalog, String rawQuery,
                                Recommender rec, long now, Cancel cancel) {
        return search(catalog, rawQuery, rec, now, cancel, null);
    }

    public static Result search(List<AppEntry> catalog, String rawQuery,
                                Recommender rec, long now, Cancel cancel,
                                Options options) {
        String folded = AppEntry.fold(rawQuery == null ? "" : rawQuery.trim());
        if (folded.isEmpty()) return new Result(new ArrayList<AppEntry>(), false);
        String[] tokens = folded.split("\\s+");

        final List<AppEntry> matches = new ArrayList<>();
        final List<Double> scores = new ArrayList<>();
        boolean useRec = rec != null && rec.hasSignals();
        int scanned = 0;
        for (AppEntry e : catalog) {
            if (cancel != null && (++scanned & 511) == 0 && cancel.cancelled()) {
                return new Result(new ArrayList<AppEntry>(), true);
            }
            if (options != null) {
                if (!options.source.isEmpty() && !options.source.equals(e.source)) continue;
                if (!options.category.isEmpty() && !e.categories.contains(options.category)) continue;
                if (options.installedOnly && (options.installed == null
                        || !options.installed.contains(e.packageName))) continue;
            }
            if (e.searchText == null || e.searchText.isEmpty()) e.prepareSearchText();
            double relevance = relevance(e, folded, tokens);
            if (relevance < 0) continue;
            double s = relevance;
            if (e.lastUpdated > 0) {
                double days = Math.max(0, (now - e.lastUpdated) / 86400000.0);
                s += Math.max(0, 1.0 - days / 365.0);
            }
            matches.add(e);
            scores.add(s);
        }
        if (useRec) {
            // gosto pessoal desempata, mas nao enterra o app procurado
            double[] reco = rec.scoresFor(matches, now);
            for (int i = 0; i < matches.size(); i++) {
                scores.set(i, scores.get(i) + Math.min(reco[i], 30.0) * 0.4);
            }
        }
        List<Integer> order = new ArrayList<>(matches.size());
        for (int i = 0; i < matches.size(); i++) order.add(i);
        final String sort = options == null ? "relevancia" : options.sort;
        Collections.sort(order, new Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                AppEntry ea = matches.get(a), eb = matches.get(b);
                if ("recentes".equals(sort)) {
                    int c = Long.compare(eb.lastUpdated, ea.lastUpdated);
                    if (c != 0) return c;
                } else if ("nome".equals(sort)) {
                    int c = ea.nameFolded.compareTo(eb.nameFolded);
                    if (c != 0) return c;
                } else if ("tamanho".equals(sort)) {
                    int c = Long.compare(ea.size, eb.size);
                    if (c != 0) return c;
                }
                int c = Double.compare(scores.get(b), scores.get(a));
                if (c != 0) return c;
                return Long.compare(eb.lastUpdated, ea.lastUpdated);
            }
        });
        List<AppEntry> out = new ArrayList<>(matches.size());
        for (int idx : order) out.add(matches.get(idx));
        return new Result(out, false);
    }

    /** Sugestoes enquanto digita: nomes que comecam com o texto (0.8.0). */
    public static List<String> suggest(List<AppEntry> catalog, String rawQuery, int limit) {
        List<String> out = new ArrayList<>();
        String folded = AppEntry.fold(rawQuery == null ? "" : rawQuery.trim());
        if (folded.length() < 2) return out;
        java.util.Set<String> seen = new java.util.HashSet<>();
        // primeiro quem comeca com o texto, depois quem contem
        for (int pass = 0; pass < 2 && out.size() < limit; pass++) {
            for (AppEntry e : catalog) {
                if (e.nameFolded == null || e.nameFolded.isEmpty()) e.prepareSearchText();
                boolean hit = pass == 0 ? e.nameFolded.startsWith(folded)
                        : e.nameFolded.contains(folded);
                if (hit && seen.add(e.nameFolded)) {
                    out.add(e.displayName());
                    if (out.size() >= limit) break;
                }
            }
        }
        return out;
    }

    /** -1 = nao casa; maior = mais relevante. Todos os termos precisam casar. */
    static double relevance(AppEntry e, String foldedQuery, String[] tokens) {
        String name = e.nameFolded;
        String hay = e.searchText;
        double s = 0;
        if (name.equals(foldedQuery)) s += 200;
        else if (name.startsWith(foldedQuery)) s += 120;
        else if (name.contains(foldedQuery)) s += 70;
        for (String token : tokens) {
            if (token.isEmpty()) continue;
            if (name.startsWith(token)) s += 40;
            else if (name.contains(token)) s += 25;
            else if (e.packageFolded.contains(token)) s += 15;
            else if (hay.contains(token)) s += 5;
            else return -1;
        }
        return s;
    }
}
