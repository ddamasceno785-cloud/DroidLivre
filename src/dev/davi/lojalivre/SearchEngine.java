package dev.davi.lojalivre;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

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
        Collections.sort(order, new Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                int c = Double.compare(scores.get(b), scores.get(a));
                if (c != 0) return c;
                return Long.compare(matches.get(b).lastUpdated,
                        matches.get(a).lastUpdated);
            }
        });
        List<AppEntry> out = new ArrayList<>(matches.size());
        for (int idx : order) out.add(matches.get(idx));
        return new Result(out, false);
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
