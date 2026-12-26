package dev.davi.lojalivre;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashMap;

/** Algoritmo "Para voce": aprende localmente, no aparelho, sem conta e sem
 *  enviar dados. Sinais: apps instalados pela loja, paginas abertas, buscas
 *  e categorias visitadas. Pontua categorias, autores e termos do resumo. */
public class Recommender {
    public final Map<String, Double> categories = new HashMap<>();
    public final Map<String, Double> authors = new HashMap<>();
    public final Map<String, Double> terms = new HashMap<>();
    public final Set<String> seededInstalled = new HashSet<>();

    /** Sobe a cada sinal novo; a interface usa para invalidar caches. */
    public volatile long signalsVersion = 0;

    public synchronized void record(AppEntry e, double weight) {
        if (e == null) return;
        for (String c : e.categories) add(categories, c, weight);
        if (e.author != null && !e.author.isEmpty()) add(authors, e.author, weight * 0.8);
        for (String t : tokensOf(e)) add(terms, t, weight * 0.35);
        signalsVersion++;
    }

    public synchronized void recordSearch(String query) {
        if (query == null) return;
        for (String t : tokens(query)) add(terms, t, 1.2);
        signalsVersion++;
    }

    public synchronized void recordCategory(String category) {
        if (category != null) { add(categories, category, 1.5); signalsVersion++; }
    }

    /** Semeia com apps ja instalados, uma vez por pacote. */
    public synchronized void seedInstalled(List<AppEntry> catalog, Set<String> installedPkgs) {
        for (AppEntry e : catalog) {
            if (installedPkgs.contains(e.packageName)
                    && seededInstalled.add(e.packageName)) {
                record(e, 2.0);
            }
        }
    }

    public synchronized boolean hasSignals() {
        return !categories.isEmpty() || !terms.isEmpty();
    }

    public synchronized double score(AppEntry e, long now) {
        double s = 0;
        for (String c : e.categories) s += get(categories, c) * 3.0;
        if (e.author != null) s += get(authors, e.author) * 2.0;
        // termos pre-computados no indice: sem regex/toLowerCase por chamada
        for (String t : tokensOf(e)) s += get(terms, t);
        // recencia leve: app atualizado ha pouco ganha um empurrao pequeno
        if (e.lastUpdated > 0) {
            double days = Math.max(0, (now - e.lastUpdated) / 86400000.0);
            s += Math.max(0, 2.0 - days / 90.0);
        }
        return s;
    }

    /** Pontua varios apps com uma trava so (busca com milhares de resultados). */
    public synchronized double[] scoresFor(List<AppEntry> entries, long now) {
        double[] out = new double[entries.size()];
        for (int i = 0; i < entries.size(); i++) out[i] = score(entries.get(i), now);
        return out;
    }

    /** Motivo legivel da recomendacao, ou "" se nao houver sinal forte. */
    public synchronized String reason(AppEntry e, Map<String, String> categoryNames) {
        String best = null;
        double bestVal = 0;
        for (String c : e.categories) {
            double v = get(categories, c);
            if (v > bestVal) { bestVal = v; best = c; }
        }
        if (best != null && bestVal >= 1.5) {
            String name = categoryNames.get(best);
            return "Porque voce gosta de " + (name != null ? name : best);
        }
        if (e.author != null && get(authors, e.author) >= 2.0) {
            return "Porque voce usa apps de " + e.author;
        }
        return "";
    }

    /** Ordena recomendacoes: exclui instalados, maior pontuacao primeiro.
     *  Sem sinais, cai para recencia (comeco frio). */
    public synchronized List<AppEntry> recommend(List<AppEntry> catalog,
                                    final Set<String> installedPkgs,
                                    final long now, int limit) {
        return recommendExcluding(catalog, installedPkgs, null, now, limit);
    }

    /** Como recommend(), mas tambem exclui pacotes ja mostrados em outra
     *  prateleira (0.9.0: recomendados sem repeticao entre prateleiras). */
    public synchronized List<AppEntry> recommendExcluding(List<AppEntry> catalog,
                                    final Set<String> installedPkgs,
                                    final Set<String> excludePkgs,
                                    final long now, int limit) {
        // 0.7.1: pontua cada candidato UMA vez. Antes o comparador chamava
        // score() (com tokenizacao por regex) a cada comparacao da
        // ordenacao do catalogo inteiro, na thread principal: ~293 ms na
        // JVM da VM para 6134 apps, muito mais no Moto e22, a cada
        // abertura do Inicio e a cada lote da sincronizacao.
        final List<AppEntry> pool = new ArrayList<>();
        final List<Double> scores = new ArrayList<>();
        for (AppEntry e : catalog) {
            if (!installedPkgs.contains(e.packageName) && e.hasApk()
                    && (excludePkgs == null || !excludePkgs.contains(e.packageName))) {
                pool.add(e);
                scores.add(score(e, now));
            }
        }
        List<Integer> order = new ArrayList<>(pool.size());
        for (int i = 0; i < pool.size(); i++) order.add(i);
        Collections.sort(order, new Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                double sa = scores.get(a), sb = scores.get(b);
                if (Math.abs(sa - sb) > 0.001) return Double.compare(sb, sa);
                return Long.compare(pool.get(b).lastUpdated, pool.get(a).lastUpdated);
            }
        });
        // variedade: no maximo 4 da mesma categoria principal no topo
        List<AppEntry> out = new ArrayList<>();
        Set<AppEntry> chosen = new HashSet<>();
        Map<String, Integer> perCat = new HashMap<>();
        for (int idx : order) {
            AppEntry e = pool.get(idx);
            String main = e.categories.isEmpty() ? "" : e.categories.get(0);
            int n = perCat.containsKey(main) ? perCat.get(main) : 0;
            if (n >= 4 && out.size() < limit) continue;
            perCat.put(main, n + 1);
            out.add(e);
            chosen.add(e);
            if (out.size() >= limit) break;
        }
        if (out.size() < limit) {
            for (int idx : order) {
                AppEntry e = pool.get(idx);
                if (chosen.add(e)) out.add(e);
                if (out.size() >= limit) break;
            }
        }
        return out;
    }


    // ---------- 0.9.0: prateleiras por afinidade ----------
    /** Uma prateleira personalizada ("Porque voce gosta de X"). */
    public static class Shelf {
        public final String kind; // "categoria" ou "autor"
        public final String key;
        public final List<AppEntry> apps;
        Shelf(String kind, String key, List<AppEntry> apps) {
            this.kind = kind; this.key = key; this.apps = apps;
        }
    }

    private List<Map.Entry<String, Double>> topSignals(Map<String, Double> map,
                                                       int limit, double min) {
        List<Map.Entry<String, Double>> list = new ArrayList<>();
        for (Map.Entry<String, Double> e : map.entrySet()) {
            if (e.getValue() >= min) list.add(e);
        }
        Collections.sort(list, new Comparator<Map.Entry<String, Double>>() {
            @Override public int compare(Map.Entry<String, Double> a,
                                         Map.Entry<String, Double> b) {
                return Double.compare(b.getValue(), a.getValue());
            }
        });
        return list.size() > limit ? new ArrayList<>(list.subList(0, limit)) : list;
    }

    public synchronized List<String> topCategories(int limit) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Double> e : topSignals(categories, limit, 1.5)) {
            out.add(e.getKey());
        }
        return out;
    }

    public synchronized List<String> topAuthors(int limit) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Double> e : topSignals(authors, limit, 2.0)) {
            out.add(e.getKey());
        }
        return out;
    }

    /**
     * Prateleiras "Porque voce gosta de X" (categorias e autores mais
     * fortes), sem repetir app entre prateleiras, sem instalados e sem
     * os pacotes de excludePkgs (ja mostrados em "Para voce").
     * Sem sinais fortes devolve vazio: o Inicio usa as prateleiras
     * normais (comeco frio continua util).
     */
    public synchronized List<Shelf> affinityShelves(List<AppEntry> catalog,
                                    Set<String> installedPkgs,
                                    Set<String> excludePkgs,
                                    long now, int perShelf, int maxShelves) {
        List<Shelf> out = new ArrayList<>();
        Set<String> used = new HashSet<>();
        if (excludePkgs != null) used.addAll(excludePkgs);
        List<String[]> wanted = new ArrayList<>();
        for (String c : topCategories(3)) wanted.add(new String[]{"categoria", c});
        for (String a : topAuthors(2)) wanted.add(new String[]{"autor", a});
        for (String[] w : wanted) {
            if (out.size() >= maxShelves) break;
            List<AppEntry> pool = new ArrayList<>();
            List<Double> scores = new ArrayList<>();
            for (AppEntry e : catalog) {
                if (!e.hasApk() || installedPkgs.contains(e.packageName)
                        || used.contains(e.packageName)) continue;
                boolean match = "categoria".equals(w[0])
                        ? e.categories.contains(w[1])
                        : w[1].equals(e.author);
                if (!match) continue;
                pool.add(e);
                scores.add(score(e, now));
            }
            if (pool.size() < 4) continue; // prateleira fraca nao entra
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < pool.size(); i++) order.add(i);
            final List<Double> sc = scores;
            final List<AppEntry> pl = pool;
            Collections.sort(order, new Comparator<Integer>() {
                @Override public int compare(Integer a, Integer b) {
                    double sa = sc.get(a), sb = sc.get(b);
                    if (Math.abs(sa - sb) > 0.001) return Double.compare(sb, sa);
                    return Long.compare(pl.get(b).lastUpdated, pl.get(a).lastUpdated);
                }
            });
            List<AppEntry> apps = new ArrayList<>();
            for (int idx : order) {
                AppEntry e = pool.get(idx);
                if (used.add(e.packageName)) apps.add(e);
                if (apps.size() >= perShelf) break;
            }
            if (apps.size() >= 4) out.add(new Shelf(w[0], w[1], apps));
        }
        return out;
    }

    public synchronized void clear() {
        categories.clear();
        authors.clear();
        terms.clear();
        seededInstalled.clear();
        signalsVersion++;
    }

    // ---------- persistencia leve (texto) ----------
    public synchronized String serialize() {
        StringBuilder sb = new StringBuilder();
        writeMap(sb, "c", categories);
        writeMap(sb, "a", authors);
        writeMap(sb, "t", terms);
        for (String p : seededInstalled) sb.append("s\t").append(p).append('\n');
        return sb.toString();
    }

    public static Recommender deserialize(String raw) {
        Recommender r = new Recommender();
        if (raw == null) return r;
        for (String line : raw.split("\n")) {
            String[] parts = line.split("\t", -1);
            if (parts.length == 3) {
                try {
                    double v = Double.parseDouble(parts[2]);
                    if ("c".equals(parts[0])) r.categories.put(parts[1], v);
                    else if ("a".equals(parts[0])) r.authors.put(parts[1], v);
                    else if ("t".equals(parts[0])) r.terms.put(parts[1], v);
                } catch (Exception ignored) { }
            } else if (parts.length == 2 && "s".equals(parts[0])) {
                r.seededInstalled.add(parts[1]);
            }
        }
        return r;
    }

    private static void writeMap(StringBuilder sb, String kind, Map<String, Double> map) {
        // guarda so os 120 sinais mais fortes de cada tipo
        List<Map.Entry<String, Double>> list = new ArrayList<>(map.entrySet());
        Collections.sort(list, new Comparator<Map.Entry<String, Double>>() {
            @Override public int compare(Map.Entry<String, Double> a,
                                         Map.Entry<String, Double> b) {
                return Double.compare(b.getValue(), a.getValue());
            }
        });
        int n = 0;
        for (Map.Entry<String, Double> e : list) {
            if (n++ >= 120) break;
            sb.append(kind).append('\t')
                    .append(e.getKey().replace("\t", " ").replace("\n", " "))
                    .append('\t').append(String.format(Locale.US, "%.3f", e.getValue()))
                    .append('\n');
        }
    }

    static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        for (String t : AppEntry.tokenize(AppEntry.fold(text))) out.add(t);
        return out;
    }

    /** Termos do app, do indice pre-computado (calcula uma vez se faltar). */
    static String[] tokensOf(AppEntry e) {
        if (e.recoTokens == null) e.prepareSearchText();
        return e.recoTokens;
    }

    private static void add(Map<String, Double> map, String key, double delta) {
        Double cur = map.get(key);
        map.put(key, (cur == null ? 0 : cur) + delta);
    }

    private static double get(Map<String, Double> map, String key) {
        Double v = map.get(key);
        return v == null ? 0 : v;
    }
}
