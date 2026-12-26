package dev.davi.lojalivre;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.provider.Settings;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ViewFlipper;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loja de apps livres estilo F-Droid, com instalador Shizuku e do sistema. */
public class MainActivity extends Activity {
    // Nome do app centralizado: trocar aqui (e o label do manifesto) renomeia a loja.
    static final String APP_NAME = "DroidLivre";
    static final String APP_VERSION = "0.9.0";
    // Cores pre-definidas da logo DroidLivre (amostradas da arte):
    // petroleo #06373B, azul #008DFF, verde #23CB4E, vermelho #FF2E2C,
    // amarelo #FFD404. Petroleo manda; facets sao acentos pontuais.
    // Cores de superficie/texto mudam com o tema (claro/escuro); o petroleo
    // e os facets da logo sao os mesmos nos dois temas.
    static int BG = 0xFFF2F7F7;
    static int SURFACE = 0xFFFFFFFF;
    static int TEXT = 0xFF0A2429;
    static int MUTED = 0xFF527078;
    static int ACCENT = 0xFF06373B;              // petroleo: botoes/selecao
    static final int ACCENT_DARK = 0xFF06373B;   // barra superior (sempre escura)
    // Contraste (0.7.0): texto de botao secundario NUNCA usa o petroleo
    // escuro sobre superficie escura (era o bug dos prints do Davi).
    static int SECONDARY_TEXT = 0xFF06373B;
    static int SECONDARY_BG = 0xFFFFFFFF;
    static int SECONDARY_BORDER = 0xFF06373B;
    static int SWITCH_ON = 0xFF0E7A34;
    static int SWITCH_OFF = 0xFF8AA6AB;
    static int ACCENT_SOFT = 0xFFDCEEEF;
    static int BORDER = 0xFFCFE0E2;
    static final int BLUE = 0xFF008DFF;
    static int BLUE_DARK = 0xFF0069C0;
    static final int GREEN = 0xFF23CB4E;
    static int GREEN_DARK = 0xFF0E7A34;
    static final int RED = 0xFFFF2E2C;
    static int RED_DARK = 0xFFC81E1E;
    static final int YELLOW = 0xFFFFD404;
    static int YELLOW_DARK = 0xFF7A5E00;
    static int WARN = 0xFFC81E1E;
    static final int[] FACETS = {BLUE, GREEN, RED, YELLOW};
    static final int[] FACETS_DARK = new int[4];
    static boolean darkTheme = false;

    /** Aplica a paleta da logo no tema claro ou escuro. */
    static void applyPalette(boolean dark) {
        darkTheme = dark;
        if (dark) {
            BG = 0xFF0A1E22;
            SURFACE = 0xFF123036;
            TEXT = 0xFFEAF4F4;
            MUTED = 0xFFB7D2D6;
            ACCENT = 0xFF0E5560;
            ACCENT_SOFT = 0xFF1B4A52;
            BORDER = 0xFF35636B;
            SECONDARY_TEXT = 0xFFEAF4F4;
            SECONDARY_BG = 0xFF1B4A52;
            SECONDARY_BORDER = 0xFF7FC4CC;
            SWITCH_ON = 0xFF23CB4E;
            SWITCH_OFF = 0xFF5E7E85;
            BLUE_DARK = 0xFF5DB9FF;
            GREEN_DARK = 0xFF4ADE80;
            RED_DARK = 0xFFFF7A78;
            YELLOW_DARK = 0xFFFFD404;
        } else {
            BG = 0xFFF2F7F7;
            SURFACE = 0xFFFFFFFF;
            TEXT = 0xFF0A2429;
            MUTED = 0xFF527078;
            ACCENT = 0xFF06373B;
            ACCENT_SOFT = 0xFFDCEEEF;
            BORDER = 0xFFB9D2D6;
            SECONDARY_TEXT = 0xFF06373B;
            SECONDARY_BG = 0xFFFFFFFF;
            SECONDARY_BORDER = 0xFF06373B;
            SWITCH_ON = 0xFF0E7A34;
            SWITCH_OFF = 0xFF8AA6AB;
            BLUE_DARK = 0xFF0069C0;
            GREEN_DARK = 0xFF0E7A34;
            RED_DARK = 0xFFC81E1E;
            YELLOW_DARK = 0xFF7A5E00;
        }
        WARN = RED_DARK;
        FACETS_DARK[0] = BLUE_DARK;
        FACETS_DARK[1] = GREEN_DARK;
        FACETS_DARK[2] = RED_DARK;
        FACETS_DARK[3] = YELLOW_DARK;
    }

    private Store store;
    private Recommender recommender = new Recommender();
    private IconLoader icons;
    private final ExecutorService bg = Executors.newCachedThreadPool();
    private final Handler main = new Handler(Looper.getMainLooper());

    private FrameLayout content;
    private TextView statusBar;
    private ProgressBar statusProgress;
    private Button statusRetry;
    private Button tabHome, tabCategories, tabUpdates, tabSettings;
    private String currentTab = "home";
    private String lastStatus = "";
    private int lastStatusPercent = -2;
    private AppEntry detailEntry = null;
    private boolean syncing = false;
    // 0.8.1: enquanto o cache nao foi lido, a tela e de carregamento,
    // nunca "catalogo vazio" (reabertura do video do Davi)
    private boolean catalogLoading = true;
    private boolean installing = false;
    private int updatesCount = 0;

    private volatile Map<String, Long> installedVersions = new HashMap<>();
    private volatile boolean refreshingInstalled = false;
    private volatile long lastInstalledRefresh = 0;
    private long lastPartialUi = 0;

    private String query = "";
    private List<AppEntry> filtered = new ArrayList<>();
    private int displayedCount = 0;
    private static final int PAGE_SIZE = 80;
    private AppAdapter adapter;
    private ListView listView;
    private TextView listHeader;
    private Button listMoreButton;
    // busca em segundo plano com debounce e cancelamento (0.7.1)
    private final ExecutorService searchExec = Executors.newSingleThreadExecutor();
    private final java.util.concurrent.atomic.AtomicInteger searchGen =
            new java.util.concurrent.atomic.AtomicInteger();
    private Runnable pendingSearch;
    private String lastRecordedQuery = "";
    private boolean showingSearch = false;
    // caches de tela: trocar de aba nao reconstroi tudo (0.7.1)
    private View cachedHomeView;
    private String cachedHomeKey = "";
    private int homeBuildGen = 0;
    private Map<String, Integer> categoryCountsCache;
    private long categoryCountsVersion = -1;
    private final Map<String, List<AppEntry>> listPageCache = new HashMap<>();
    private long listPageCacheVersion = -1;
    private long installedStamp = 0;
    private Runnable pendingRecoSave;
    // pagina "ver tudo" (secao ou categoria); null = aba normal
    private String listPageTitle = null;
    private String listPageCategory = null;
    private String listPageSection = null;
    private List<AppEntry> novidadesCache = null;
    private ScrollView homeScroll = null;
    private long novidadesCacheVersion = -1;
    // 0.8.0: pesquisa avancada, capturas, GitHub e animacoes
    private EditText searchField;
    private boolean searchPanelOpen = false;
    private String filterSource = "";
    private String filterCategory = "";
    private boolean filterInstalled = false;
    private String sortMode = "relevancia";
    private List<String> currentSuggestions = new ArrayList<>();
    private View screenshotOverlay = null;
    private boolean githubScreenOpen = false;
    // 0.9.0: auto-atualizacao, instaladores e download de arquivo
    private LinearLayout updateBanner;
    private SelfUpdate.Release selfUpdateRelease = null;
    private boolean selfUpdateChecking = false;
    private boolean rootChecking = false;
    private java.util.concurrent.atomic.AtomicBoolean downloadCancel =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private Button detailCancelButton;
    private String githubQuery = "";
    private List<GithubSource.RepoInfo> githubResults = new ArrayList<>();
    private boolean animationsOn = true;

    private static final String[][] CATEGORIES = {
            {"System", "Sistema"},
            {"Internet", "Internet"},
            {"Multimedia", "Multimídia"},
            {"Connectivity", "Conectividade"},
            {"Security", "Segurança"},
            {"Navigation", "Navegação"},
            {"Development", "Desenvolvimento"},
            {"Messaging", "Mensagens"},
            {"Finance Manager", "Finanças"},
            {"Sports & Health", "Saúde e esporte"},
            {"Reading", "Leitura"},
            {"Writing", "Escrita"},
            {"Science & Education", "Ciência e educação"},
            {"Puzzle Game", "Jogos de lógica"},
            {"App Store & Updater", "Lojas e atualizadores"},
    };
    // prateleiras da pagina inicial
    private static final String[][] SHELVES = {
            {"System", "Sistema"},
            {"Internet", "Internet"},
            {"Multimedia", "Multimídia"},
            {"Security", "Segurança"},
            {"Messaging", "Mensagens"},
            {"Development", "Desenvolvimento"},
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyPalette(wantsDarkTheme());
        // Primeira tela minima antes de qualquer inicializacao arriscada.
        LinearLayout splash = new LinearLayout(this);
        splash.setOrientation(LinearLayout.VERTICAL);
        splash.setGravity(Gravity.CENTER);
        splash.setBackgroundColor(ACCENT_DARK);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(120), dp(120)));
        splash.addView(logo);
        TextView name = text(APP_NAME, 26, Color.WHITE, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(14), 0, dp(4));
        splash.addView(name);
        TextView sub = text("Abrindo…", 14, 0xFFB9D8D2, false);
        sub.setGravity(Gravity.CENTER);
        splash.addView(sub);
        setContentView(splash);
        main.post(new Runnable() {
            @Override public void run() {
                try {
                    initialize();
                } catch (Throwable t) {
                    LojaApp.writeError(MainActivity.this, t);
                    showStartupError(t);
                }
            }
        });
    }

    private boolean wantsDarkTheme() {
        SharedPreferences prefs = getSharedPreferences("loja", MODE_PRIVATE);
        String mode = prefs.getString("theme", Store.THEME_SYSTEM);
        if (Store.THEME_DARK.equals(mode)) return true;
        if (Store.THEME_LIGHT.equals(mode)) return false;
        int night = getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // tema "seguir o sistema": reaplica na hora se o sistema trocar
        if (store != null && Store.THEME_SYSTEM.equals(store.themeMode())
                && wantsDarkTheme() != darkTheme) {
            applyPalette(wantsDarkTheme());
            rebuildUi();
        }
    }

    /** Recria as telas com a paleta atual, sem perder aba/busca/detalhe. */
    private void rebuildUi() {
        if (store == null) return;
        setContentView(buildRoot());
        paintTabs();
        if (detailEntry != null) openDetailSafe(detailEntry);
        else refreshCurrent();
        setStatus(lastStatus, lastStatusPercent);
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, darkTheme
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert);
    }

    private void showStartupError(Throwable t) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(32), dp(24), dp(24));
        page.setBackgroundColor(BG);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(72), dp(72)));
        page.addView(logo);
        TextView title = text("A " + APP_NAME + " não conseguiu abrir", 20, TEXT, true);
        title.setPadding(0, dp(14), 0, 0);
        page.addView(title);
        TextView msg = text("Erro: " + t.getClass().getSimpleName()
                + (t.getMessage() != null ? " — " + t.getMessage() : "")
                + "\n\nO detalhe ficou guardado e aparece nos Ajustes "
                + "na próxima abertura. Tire um print desta tela se puder.",
                14, MUTED, false);
        msg.setPadding(0, dp(12), 0, dp(16));
        page.addView(msg);
        Button retry = primaryButton("Tentar abrir de novo");
        retry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { recreate(); }
        });
        page.addView(retry);
        setContentView(page);
    }

    private void initialize() {
        try {
            float scale = android.provider.Settings.Global.getFloat(
                    getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            animationsOn = scale > 0f;
        } catch (Exception ignored) { animationsOn = true; }
        registerPredictiveBack();
        store = new Store(this);
        recommender = store.loadRecommender();
        icons = new IconLoader(this);
        setContentView(buildRoot());
        catalogLoading = true;
        showTab("home");
        setStatus("Abrindo a loja…", -1);
        refreshInstalledAsync(true);
        // auto-atualizacao: verifica em segundo plano, sem travar a
        // abertura, no maximo 1x/dia (interruptor nos Ajustes)
        main.postDelayed(new Runnable() {
            @Override public void run() { checkSelfUpdate(false); }
        }, 3000);
        bg.execute(new Runnable() {
            @Override public void run() {
                boolean had = false;
                try { had = store.loadCache(); } catch (Throwable ignored) { }
                final boolean hadCache = had;
                main.post(new Runnable() {
                    @Override public void run() {
                        catalogLoading = false;
                        refreshCurrent();
                        if (!hadCache) {
                            setStatus("Primeira abertura: baixando o catálogo aos poucos…", -1);
                            syncNow();
                        } else if (store.cacheStale()) {
                            setStatus(store.apps.size()
                                    + " apps no catálogo. Atualizando aos poucos…", -1);
                            syncNow();
                        } else {
                            setStatus(store.apps.size() + " apps no catálogo", -2);
                        }
                    }
                });
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        refreshInstalledAsync(false);
    }

    @Override protected void onDestroy() {
        searchGen.incrementAndGet();
        if (pendingSearch != null) main.removeCallbacks(pendingSearch);
        if (pendingRecoSave != null) main.removeCallbacks(pendingRecoSave);
        searchExec.shutdownNow();
        super.onDestroy();
    }

    /** Voltar preditivo (Android 13+): mesmo comportamento do voltar. */
    private void registerPredictiveBack() {
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    new android.window.OnBackInvokedCallback() {
                        @Override public void onBackInvoked() { handleBack(); }
                    });
        } catch (Throwable ignored) { }
    }

    @Override public void onBackPressed() { handleBack(); }

    private void handleBack() {
        if (screenshotOverlay != null) {
            closeScreenshotOverlay();
        } else if (githubScreenOpen) {
            githubScreenOpen = false;
            refreshCurrent();
        } else if (detailEntry != null) {
            detailEntry = null;
            refreshCurrent();
        } else if (listPageTitle != null) {
            listPageTitle = null;
            listPageCategory = null;
            listPageSection = null;
            showTab(currentTab);
        } else if (!query.isEmpty() || searchPanelOpen) {
            query = "";
            searchPanelOpen = false;
            if (searchField != null) {
                searchField.clearFocus();
                searchField.setText("");
            }
            searchGen.incrementAndGet();
            if (pendingSearch != null) main.removeCallbacks(pendingSearch);
            showingSearch = false;
            showTab(currentTab);
        } else {
            finish();
        }
    }

    // ---------------- animacoes (visual Android 16/17, custo baixo) ----------------
    /**
     * Entrada suave SO com alpha (0.8.1). A 0.8.0 deslocava cada
     * prateleira/cartao 18dp para baixo com atraso em cascata: rolando
     * durante a entrada, titulos e cartoes se sobrepunham na tela
     * (video do Davi). Alpha nao desloca nada, e o fim/cancelamento
     * sempre restaura o estado normal da view.
     */
    private void animateIn(final View v, long delayMs) {
        if (v == null) return;
        resetTransform(v);
        if (!animationsOn) return;
        v.setAlpha(0f);
        v.animate().alpha(1f)
                .setDuration(240).setStartDelay(Math.min(delayMs, 120L))
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override public void run() { resetTransform(v); }
                })
                .start();
    }

    private void animateContentIn() {
        if (content == null || content.getChildCount() == 0) return;
        final View child = content.getChildAt(0);
        resetTransform(child);
        if (!animationsOn) return;
        child.setAlpha(0f);
        child.animate().alpha(1f).setDuration(220)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override public void run() { resetTransform(child); }
                })
                .start();
    }

    /** Cancela animacao e volta a view ao estado normal, sem residuos. */
    private void resetTransform(View v) {
        if (v == null) return;
        try { v.animate().cancel(); } catch (Throwable ignored) { }
        v.setAlpha(1f);
        v.setTranslationX(0f);
        v.setTranslationY(0f);
        v.setScaleX(1f);
        v.setScaleY(1f);
    }

    /** Limpa transformacoes de uma arvore inteira (Inicio reaproveitado). */
    private void resetTransformsDeep(View v) {
        if (v == null) return;
        resetTransform(v);
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) {
                resetTransformsDeep(group.getChildAt(i));
            }
        }
    }

    /** Leve escala ao tocar (cartoes e chips), sem custo de layout. */
    private void addPressEffect(final View v) {
        if (!animationsOn) return;
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.97f).scaleY(0.97f)
                            .setDuration(90).start();
                } else if (event.getAction() == MotionEvent.ACTION_UP
                        || event.getAction() == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(160)
                            .setInterpolator(new OvershootInterpolator(1.2f))
                            .withEndAction(new Runnable() {
                                @Override public void run() {
                                    view.setScaleX(1f);
                                    view.setScaleY(1f);
                                }
                            }).start();
                }
                return false; // nao consome: clique continua funcionando
            }
        });
    }

    /** Esqueleto de carregamento com brilho (shimmer barato). */
    private View skeletonCard(int heightDp) {
        View v = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(14));
        d.setColor(ACCENT_SOFT);
        v.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp));
        lp.setMargins(dp(16), dp(6), dp(16), dp(6));
        v.setLayoutParams(lp);
        if (animationsOn) {
            android.animation.ObjectAnimator pulse =
                    android.animation.ObjectAnimator.ofFloat(v, "alpha", 0.45f, 1f);
            pulse.setDuration(700);
            pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            pulse.setRepeatCount(6);
            pulse.start();
        }
        return v;
    }

    // ---------------- estrutura ----------------
    private View buildRoot() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        // barra superior: logo + nome + busca em destaque
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(ACCENT_DARK);
        header.setPadding(dp(16), dp(14), dp(16), dp(12));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        titleRow.addView(logo);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(12), 0, 0, 0);
        titles.addView(text(APP_NAME, 22, Color.WHITE, true));
        titles.addView(text("Apps livres, do seu jeito de instalar", 12, 0xFFB9D8D2, false));
        titleRow.addView(titles);
        header.addView(titleRow);

        final EditText search = new EditText(this);
        searchField = search;
        search.setHint("🔍  Buscar app, pacote ou autor…");
        if (!query.isEmpty()) {
            search.setText(query);
            search.setSelection(query.length());
        }
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setTextColor(TEXT);
        search.setHintTextColor(MUTED);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setCornerRadius(dp(999));
        searchBg.setColor(SURFACE);
        search.setBackground(searchBg);
        search.setPadding(dp(16), dp(11), dp(16), dp(11));
        search.setElevation(dp(2));
        search.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                // busca que "morfologiza" ao focar: cresce leve e ganha borda
                if (animationsOn) {
                    v.animate().scaleX(hasFocus ? 1.015f : 1f)
                            .scaleY(hasFocus ? 1.04f : 1f)
                            .setDuration(200)
                            .setInterpolator(new OvershootInterpolator(0.8f)).start();
                }
                GradientDrawable bgd = new GradientDrawable();
                bgd.setCornerRadius(dp(999));
                bgd.setColor(SURFACE);
                if (hasFocus) bgd.setStroke(dp(2), BLUE);
                v.setBackground(bgd);
                if (hasFocus && query.trim().isEmpty() && detailEntry == null
                        && !githubScreenOpen) {
                    showSearchPanel();
                }
            }
        });
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.setMargins(0, dp(12), 0, 0);
        search.setLayoutParams(searchLp);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                // 0.7.1: nao busca a cada tecla na thread principal.
                // Espera a digitacao parar (~150 ms), busca em segundo
                // plano e cancela a busca anterior se continuar digitando.
                query = s.toString();
                detailEntry = null;
                listPageTitle = null;
                listPageCategory = null;
                listPageSection = null;
                if (!"home".equals(currentTab)) { currentTab = "home"; paintTabs(); }
                if (pendingSearch != null) main.removeCallbacks(pendingSearch);
                searchGen.incrementAndGet(); // invalida busca em andamento
                if (query.trim().isEmpty()) {
                    showingSearch = false;
                    if (search.hasFocus()) showSearchPanel();
                    else { searchPanelOpen = false; showHome(); }
                    return;
                }
                searchPanelOpen = false;
                if (!showingSearch) showSearching();
                final String wanted = query;
                pendingSearch = new Runnable() {
                    @Override public void run() { runSearch(wanted); }
                };
                main.postDelayed(pendingSearch, 150);
            }
        });
        header.addView(search);
        root.addView(header);
        // faixa com as quatro cores da logo
        LinearLayout stripe = new LinearLayout(this);
        stripe.setOrientation(LinearLayout.HORIZONTAL);
        for (int facet : FACETS) {
            View seg = new View(this);
            seg.setBackgroundColor(facet);
            seg.setLayoutParams(new LinearLayout.LayoutParams(0, dp(4), 1f));
            stripe.addView(seg);
        }
        root.addView(stripe);

        // status discreto da sincronizacao
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(dp(16), dp(5), dp(16), dp(5));
        statusBar = text("", 12, MUTED, false);
        statusBar.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        statusProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        statusProgress.setMax(100);
        statusProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));
        statusProgress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(BLUE));
        statusProgress.setLayoutParams(new LinearLayout.LayoutParams(dp(90), dp(6)));
        statusProgress.setVisibility(View.GONE);
        statusRow.addView(statusBar);
        statusRow.addView(statusProgress);
        statusRetry = new Button(this);
        statusRetry.setText("Tentar de novo");
        statusRetry.setAllCaps(false);
        statusRetry.setTextSize(12);
        statusRetry.setTextColor(SECONDARY_TEXT);
        statusRetry.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable retryBg = new GradientDrawable();
        retryBg.setCornerRadius(dp(999));
        retryBg.setColor(SECONDARY_BG);
        retryBg.setStroke(dp(2), SECONDARY_BORDER);
        statusRetry.setBackground(retryBg);
        statusRetry.setVisibility(View.GONE);
        statusRetry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                statusRetry.setVisibility(View.GONE);
                syncNow();
            }
        });
        statusRow.addView(statusRetry);
        root.addView(statusRow);

        // banner discreto de atualizacao da propria loja (0.9.0)
        updateBanner = new LinearLayout(this);
        updateBanner.setOrientation(LinearLayout.HORIZONTAL);
        updateBanner.setGravity(Gravity.CENTER_VERTICAL);
        updateBanner.setPadding(dp(16), dp(8), dp(10), dp(8));
        GradientDrawable bannerBg = new GradientDrawable();
        bannerBg.setColor(ACCENT_SOFT);
        bannerBg.setStroke(1, BORDER);
        updateBanner.setBackground(bannerBg);
        updateBanner.setVisibility(View.GONE);
        root.addView(updateBanner);
        paintSelfUpdateBanner();

        content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(content);

        // navegacao inferior
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackgroundColor(SURFACE);
        tabs.setPadding(dp(6), dp(6), dp(6), dp(8));
        tabHome = tabButton("⌂\nInício", "home");
        // navegacao com cantos arredondados e sombra leve (visual novo)
        tabs.setElevation(dp(6));
        tabCategories = tabButton("▦\nCategorias", "categories");
        tabUpdates = tabButton("↻\nAtualizações", "updates");
        tabSettings = tabButton("⚙\nAjustes", "settings");
        tabs.addView(tabHome);
        tabs.addView(tabCategories);
        tabs.addView(tabUpdates);
        tabs.addView(tabSettings);
        root.addView(tabs);
        return root;
    }

    private Button tabButton(final String label, final String tab) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, dp(56), 1f));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                detailEntry = null;
                listPageTitle = null;
                listPageCategory = null;
                listPageSection = null;
                showTab(tab);
            }
        });
        return b;
    }

    private void paintTabs() {
        if (tabHome == null) return;
        paintTab(tabHome, "home".equals(currentTab), 0);
        paintTab(tabCategories, "categories".equals(currentTab), 1);
        paintTab(tabUpdates, "updates".equals(currentTab), 2);
        paintTab(tabSettings, "settings".equals(currentTab), 3);
        tabUpdates.setText(updatesCount > 0
                ? "↻\nAtualizações (" + updatesCount + ")" : "↻\nAtualizações");
    }

    private void paintTab(Button b, boolean active, int facet) {
        if (active && animationsOn) {
            b.setScaleX(0.94f); b.setScaleY(0.94f);
            b.animate().scaleX(1f).scaleY(1f).setDuration(220)
                    .setInterpolator(new OvershootInterpolator(1.4f)).start();
        }
        GradientDrawable bgd = new GradientDrawable();
        bgd.setCornerRadius(dp(12));
        bgd.setColor(active ? ACCENT_SOFT : Color.TRANSPARENT);
        if (active) bgd.setStroke(dp(2), FACETS[facet]);
        b.setBackground(bgd);
        b.setTextColor(active ? FACETS_DARK[facet] : MUTED);
        b.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    private void showTab(String tab) {
        currentTab = tab;
        githubScreenOpen = false;
        paintTabs();
        if ("home".equals(tab)) showHome();
        else if ("categories".equals(tab)) showCategories();
        else if ("updates".equals(tab)) showUpdates();
        else showSettings();
    }

    /** Reconstroi a tela atual (sem detalhe) apos dados novos chegarem. */
    private void refreshCurrent() {
        if (detailEntry != null) return;
        if (listPageTitle != null) { showListPage(); return; }
        showTab(currentTab);
    }

    private void setStatus(final String message, final int percent) {
        lastStatus = message;
        lastStatusPercent = percent;
        main.post(new Runnable() {
            @Override public void run() {
                if (statusBar == null) return;
                statusBar.setText(message);
                if (percent >= 0) {
                    statusProgress.setVisibility(View.VISIBLE);
                    statusProgress.setIndeterminate(false);
                    statusProgress.setProgress(percent);
                } else if (percent == -1) {
                    statusProgress.setVisibility(View.VISIBLE);
                    statusProgress.setIndeterminate(true);
                } else {
                    statusProgress.setVisibility(View.GONE);
                }
            }
        });
    }

    // ---------------- inicio: secoes de catalogo ----------------
    private String homeKey() {
        return store.appsVersion + "|" + installedStamp + "|"
                + recommender.signalsVersion + "|" + darkTheme + "|"
                + store.recommendationsEnabled();
    }

    private void showHome() {
        if (!query.trim().isEmpty()) { runSearch(query); return; }
        showingSearch = false;
        if (store.apps.isEmpty()) {
            ScrollView scroll = new ScrollView(this);
            homeScroll = scroll;
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            if (catalogLoading || syncing) {
                // cache ainda lendo (ou primeira sincronizacao): esqueleto
                // + aviso, nunca "catalogo vazio" se pode haver cache
                page.addView(skeletonCard(150));
                page.addView(skeletonCard(64));
                page.addView(skeletonCard(180));
                TextView loadingText = text(catalogLoading
                        ? "Abrindo o catálogo guardado…"
                        : "Baixando o catálogo aos poucos…\nOs apps vão aparecendo aqui.",
                        15, MUTED, false);
                loadingText.setGravity(Gravity.CENTER);
                loadingText.setPadding(dp(24), dp(18), dp(24), dp(24));
                page.addView(loadingText);
                scroll.addView(page);
                content.removeAllViews();
                content.addView(scroll);
                return;
            }
            TextView empty = text(
                    "Catálogo vazio. Toque em Tentar de novo ou sincronize nos Ajustes.",
                    15, MUTED, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(24), dp(48), dp(24), dp(24));
            page.addView(empty);
            scroll.addView(page);
            content.removeAllViews();
            content.addView(scroll);
            return;
        }
        // 0.7.1: Inicio ja construido e reaproveitado ao trocar de aba.
        // Antes cada troca recriava ~96 cartoes e reordenava o catalogo
        // inteiro pelo recomendador, na thread principal.
        final String key = homeKey();
        if (cachedHomeView != null && key.equals(cachedHomeKey)) {
            homeBuildGen++;
            if (cachedHomeView.getParent() != null) {
                ((ViewGroup) cachedHomeView.getParent()).removeView(cachedHomeView);
            }
            homeScroll = (ScrollView) cachedHomeView;
            resetTransformsDeep(cachedHomeView);
            content.removeAllViews();
            content.addView(cachedHomeView);
            return;
        }
        final int gen = ++homeBuildGen;
        final ScrollView scroll = new ScrollView(this);
        homeScroll = scroll;
        final LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, dp(6), 0, dp(16));
        scroll.addView(page);
        final LinearLayout loading = new LinearLayout(this);
        loading.setOrientation(LinearLayout.VERTICAL);
        loading.addView(skeletonCard(150));
        loading.addView(skeletonCard(64));
        loading.addView(skeletonCard(180));
        page.addView(loading);
        content.removeAllViews();
        content.addView(scroll);

        final List<AppEntry> catalog = store.apps;
        final java.util.Set<String> installed = installedVersions.keySet();
        bg.execute(new Runnable() {
            @Override public void run() {
                // dados das prateleiras fora da thread principal
                // meta: titulo, secao, categoria, subtitulo
                final List<String[]> shelfMeta = new ArrayList<>();
                final List<List<AppEntry>> shelfData = new ArrayList<>();
                final java.util.Set<String> recoUsed = new java.util.HashSet<>();
                List<AppEntry> forYou = new ArrayList<>();
                if (store.recommendationsEnabled()) {
                    forYou = recommender.recommend(catalog,
                            installed, System.currentTimeMillis(), 12);
                    for (AppEntry e : forYou) recoUsed.add(e.packageName);
                }
                // destaque do dia: primeiro recomendado/recente com arte
                AppEntry featured = null;
                for (AppEntry e : forYou) {
                    if (!e.featureGraphic.isEmpty() || !e.screenshots.isEmpty()) {
                        featured = e; break;
                    }
                }
                if (featured == null) {
                    for (AppEntry e : catalog) {
                        if (!e.featureGraphic.isEmpty()
                                && !installed.contains(e.packageName)) {
                            featured = e; break;
                        }
                    }
                }
                final AppEntry featuredApp = featured;
                if (featuredApp != null) recoUsed.add(featuredApp.packageName);
                if (store.recommendationsEnabled()) {
                    // destaque nao repete na prateleira de recomendados
                    List<AppEntry> recoShelf = new ArrayList<>();
                    for (AppEntry e : forYou) {
                        if (featuredApp == null
                                || !e.packageName.equals(featuredApp.packageName)) {
                            recoShelf.add(e);
                        }
                    }
                    if (!recoShelf.isEmpty()) {
                        shelfMeta.add(new String[]{"Recomendados para você", "foryou", null,
                                recommender.hasSignals()
                                        ? "Baseado no que você instala, abre e busca"
                                        : "Para começar: recentes e bem avaliados pela comunidade"});
                        shelfData.add(recoShelf);
                    }
                    // prateleiras por afinidade, sem repetir apps nem
                    // mostrar instalados como recomendacao (0.9.0)
                    java.util.Map<String, String> catNames = new HashMap<>();
                    for (String[] c : CATEGORIES) catNames.put(c[0], c[1]);
                    List<Recommender.Shelf> affinity = recommender.affinityShelves(
                            catalog, installed, recoUsed,
                            System.currentTimeMillis(), 10, 3);
                    for (Recommender.Shelf shelf : affinity) {
                        String title = "categoria".equals(shelf.kind)
                                ? "Porque você gosta de "
                                        + (catNames.containsKey(shelf.key)
                                                ? catNames.get(shelf.key) : shelf.key)
                                : "Mais de " + shelf.key;
                        String section = "categoria".equals(shelf.kind)
                                ? "affinity-cat:" + shelf.key
                                : "affinity-author:" + shelf.key;
                        shelfMeta.add(new String[]{title, section, null,
                                "Selecionados pelo seu gosto, sem repetir os de cima"});
                        shelfData.add(shelf.apps);
                        for (AppEntry e : shelf.apps) recoUsed.add(e.packageName);
                    }
                }
                // prateleira propria do GitHub (0.8.0)
                List<AppEntry> githubApps = new ArrayList<>();
                for (AppEntry e : catalog) {
                    if ("github".equals(e.source)) githubApps.add(e);
                    if (githubApps.size() >= 10) break;
                }
                if (!githubApps.isEmpty()) {
                    shelfMeta.add(new String[]{"Do GitHub", "github", null,
                            GithubSource.CURATED.length
                                    + " projetos livres com APK nas releases oficiais"});
                    shelfData.add(githubApps);
                }
                shelfMeta.add(new String[]{"Atualizados recentemente", "recent", null,
                        "Novidades fresquinhas dos repositórios"});
                shelfData.add(topRecent(catalog, 10));
                shelfMeta.add(new String[]{"Novidades", "new", null,
                        "Apps que acabaram de entrar no catálogo"});
                shelfData.add(topNew(catalog, 10));
                Map<String, List<AppEntry>> byShelf = shelfApps(catalog);
                int categoryShelves = 0;
                for (String[] shelf : SHELVES) {
                    // com afinidade na tela, menos prateleiras genericas:
                    // Inicio rico sem pesar a rolagem no Moto e22
                    if (shelfMeta.size() >= 8 && categoryShelves >= 4) break;
                    List<AppEntry> apps = byShelf.get(shelf[0]);
                    if (apps != null && apps.size() >= 4) {
                        shelfMeta.add(new String[]{shelf[1], null, shelf[0], null});
                        shelfData.add(apps);
                        categoryShelves++;
                    }
                }
                main.post(new Runnable() {
                    @Override public void run() {
                        if (gen != homeBuildGen || detailEntry != null
                                || !query.trim().isEmpty()
                                || !"home".equals(currentTab)) return;
                        page.removeView(loading);
                        if (featuredApp != null) page.addView(heroCard(featuredApp));
                        page.addView(categoryChips());
                        addShelvesChunked(page, scroll, shelfMeta, shelfData, 0, gen, key);
                    }
                });
            }
        });
    }

    /** Adiciona prateleiras em pedacos (2 por quadro) para nao travar o toque. */
    private void addShelvesChunked(final LinearLayout page, final ScrollView scroll,
                                   final List<String[]> meta,
                                   final List<List<AppEntry>> data,
                                   final int index, final int gen, final String key) {
        if (gen != homeBuildGen) return;
        int end = Math.min(index + 2, meta.size());
        for (int i = index; i < end; i++) {
            String[] m = meta.get(i);
            int before = page.getChildCount();
            String subtitle = m.length > 3 ? m[3] : null;
            if (m[2] != null) addShelfCategory(page, m[0], m[2], data.get(i));
            else addShelf(page, m[0], m[1], data.get(i), subtitle);
            for (int c = before; c < page.getChildCount(); c++) {
                animateIn(page.getChildAt(c), (i - index) * 70L);
            }
        }
        if (end < meta.size()) {
            main.postDelayed(new Runnable() {
                @Override public void run() {
                    addShelvesChunked(page, scroll, meta, data, end, gen, key);
                }
            }, 16);
        } else if (key.equals(homeKey())) {
            cachedHomeView = scroll;
            cachedHomeKey = key;
        }
    }

    private List<AppEntry> topRecent(List<AppEntry> catalog, int limit) {
        // catalogo ja vem ordenado por lastUpdated desc
        return new ArrayList<>(catalog.subList(0, Math.min(limit, catalog.size())));
    }

    private synchronized List<AppEntry> topNew(List<AppEntry> catalog, int limit) {
        if (novidadesCache == null || novidadesCacheVersion != store.appsVersion) {
            List<AppEntry> copy = new ArrayList<>(catalog);
            Collections.sort(copy, new Comparator<AppEntry>() {
                @Override public int compare(AppEntry a, AppEntry b) {
                    return Long.compare(b.added, a.added);
                }
            });
            novidadesCache = copy;
            novidadesCacheVersion = store.appsVersion;
        }
        return new ArrayList<>(novidadesCache.subList(0,
                Math.min(limit, novidadesCache.size())));
    }

    private Map<String, List<AppEntry>> shelfApps(List<AppEntry> catalog) {
        Map<String, List<AppEntry>> out = new HashMap<>();
        for (String[] shelf : SHELVES) out.put(shelf[0], new ArrayList<AppEntry>());
        for (AppEntry e : catalog) {
            for (String[] shelf : SHELVES) {
                List<AppEntry> list = out.get(shelf[0]);
                if (list.size() < 10 && e.categories.contains(shelf[0])) list.add(e);
            }
        }
        return out;
    }


    /** Destaque do dia: arte do app com nome por cima, toque abre a pagina. */
    private View heroCard(final AppEntry e) {
        FrameLayout hero = new FrameLayout(this);
        GradientDrawable bgd = new GradientDrawable();
        bgd.setCornerRadius(dp(20));
        bgd.setColor(ACCENT_DARK);
        hero.setBackground(bgd);
        hero.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(190));
        lp.setMargins(dp(16), dp(10), dp(16), dp(4));
        hero.setLayoutParams(lp);
        ImageView art = new ImageView(this);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        String artUrl = !e.featureGraphic.isEmpty() ? e.featureGraphic
                : (!e.screenshots.isEmpty() ? e.screenshots.get(0) : "");
        if (!artUrl.isEmpty()) icons.loadUrl(artUrl, art, 900, 2);
        hero.addView(art);
        // veu petroleo para o texto ler sobre qualquer arte
        View veil = new View(this);
        veil.setBackgroundColor(0xB306373B);
        veil.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        hero.addView(veil);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setGravity(Gravity.BOTTOM);
        texts.setPadding(dp(18), dp(14), dp(18), dp(16));
        texts.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView tag = text("DESTAQUE PARA VOCÊ", 11, YELLOW, true);
        texts.addView(tag);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, 0);
        ImageView icon = new ImageView(this);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icons.load(e, icon, true);
        row.addView(icon);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(12), 0, 0, 0);
        names.addView(text(e.displayName(), 20, Color.WHITE, true));
        TextView sum = text(e.summary.isEmpty() ? e.packageName : e.summary,
                13, 0xFFD7E8EA, false);
        sum.setMaxLines(2);
        names.addView(sum);
        row.addView(names);
        texts.addView(row);
        hero.addView(texts);
        hero.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openDetailSafe(e); }
        });
        addPressEffect(hero);
        animateIn(hero, 0);
        return hero;
    }

    /** Chips de categorias no Inicio. */
    private View categoryChips() {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(2));
        int i = 0;
        for (final String[] cat : CATEGORIES) {
            Button chip = chipButton(cat[1], FACETS_DARK[i++ % FACETS.length]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    listPageTitle = cat[1];
                    listPageCategory = cat[0];
                    listPageSection = null;
                    recommender.recordCategory(cat[0]);
                    saveRecommenderAsync();
                    showListPage();
                }
            });
            row.addView(chip);
        }
        hsv.addView(row);
        animateIn(hsv, 60);
        return hsv;
    }

    private Button chipButton(String label, int textColor) {
        Button chip = new Button(this);
        chip.setText(label);
        chip.setAllCaps(false);
        chip.setTextSize(13);
        chip.setTextColor(textColor);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(999));
        d.setColor(SURFACE);
        d.setStroke(dp(1), BORDER);
        chip.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        lp.setMargins(dp(4), 0, dp(4), 0);
        chip.setLayoutParams(lp);
        addPressEffect(chip);
        return chip;
    }

    private void addShelf(LinearLayout page, final String title, final String section,
                          List<AppEntry> apps) {
        addShelf(page, title, section, apps, null);
    }

    private void addShelf(LinearLayout page, final String title, final String section,
                          List<AppEntry> apps, String subtitle) {
        if (apps.isEmpty()) return;
        page.addView(shelfHeader(title, subtitle, new View.OnClickListener() {
            @Override public void onClick(View v) {
                listPageTitle = title;
                listPageSection = section;
                listPageCategory = null;
                showListPage();
            }
        }));
        page.addView(shelfRow(apps));
    }

    private void addShelfCategory(LinearLayout page, final String title, final String category,
                                  List<AppEntry> apps) {
        page.addView(shelfHeader(title, new View.OnClickListener() {
            @Override public void onClick(View v) {
                listPageTitle = title;
                listPageCategory = category;
                listPageSection = null;
                showListPage();
            }
        }));
        page.addView(shelfRow(apps));
    }

    private View shelfHeader(String title, View.OnClickListener seeAll) {
        return shelfHeader(title, null, seeAll);
    }

    private View shelfHeader(String title, String subtitle,
                             View.OnClickListener seeAll) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(16), dp(10), dp(8));
        View bar = new View(this);
        bar.setBackgroundColor(FACETS[Math.abs(title.hashCode()) % FACETS.length]);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(4), dp(20));
        barLp.setMargins(0, 0, dp(8), 0);
        bar.setLayoutParams(barLp);
        row.addView(bar);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titles.addView(text(title, 17, TEXT, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(subtitle, 11, MUTED, false);
            sub.setMaxLines(1);
            titles.addView(sub);
        }
        row.addView(titles);
        Button all = new Button(this);
        all.setText("Ver tudo ›");
        all.setAllCaps(false);
        all.setTextSize(13);
        all.setTextColor(BLUE_DARK);
        all.setBackgroundColor(Color.TRANSPARENT);
        all.setOnClickListener(seeAll);
        row.addView(all);
        return row;
    }

    private View shelfRow(List<AppEntry> apps) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(12), 0, dp(12), dp(4));
        for (final AppEntry e : apps) row.addView(appCard(e));
        hsv.addView(row);
        return hsv;
    }

    private View appCard(final AppEntry e) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable bgd = new GradientDrawable();
        bgd.setCornerRadius(dp(16));
        bgd.setColor(SURFACE);
        bgd.setStroke(1, BORDER);
        card.setBackground(bgd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(138), dp(196));
        lp.setMargins(dp(4), dp(2), dp(4), dp(6));
        card.setLayoutParams(lp);

        ImageView icon = new ImageView(this);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icons.load(e, icon);
        card.addView(icon);

        TextView name = text(e.displayName(), 14, TEXT, true);
        name.setMaxLines(2);
        name.setPadding(0, dp(8), 0, 0);
        card.addView(name);
        TextView summary = text(e.summary.isEmpty() ? e.packageName : e.summary, 11, MUTED, false);
        summary.setMaxLines(2);
        card.addView(summary);
        TextView meta = text("v" + e.versionName + " • " + AppEntry.formatSize(e.size), 11, MUTED, false);
        meta.setSingleLine(true);
        meta.setPadding(0, dp(4), 0, 0);
        card.addView(meta);

        Long installed = installedVersions.get(e.packageName);
        if (installed != null) {
            boolean update = e.isUpdateFor(installed);
            TextView badge = text(update ? "Atualizar" : "Instalado", 10, 0xFF0A2429, true);
            badge.setPadding(dp(7), dp(3), dp(7), dp(3));
            GradientDrawable bb = new GradientDrawable();
            bb.setCornerRadius(dp(999));
            bb.setColor(update ? YELLOW : GREEN); // texto escuro sobre facet claro
            badge.setBackground(bb);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.setMargins(0, dp(6), 0, 0);
            badge.setLayoutParams(blp);
            card.addView(badge);
        }
        if ("github".equals(e.source)) {
            TextView gh = text("GitHub", 10, Color.WHITE, true);
            gh.setPadding(dp(7), dp(3), dp(7), dp(3));
            GradientDrawable gb = new GradientDrawable();
            gb.setCornerRadius(dp(999));
            gb.setColor(0xFF24292F);
            gh.setBackground(gb);
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            glp.setMargins(0, dp(6), 0, 0);
            gh.setLayoutParams(glp);
            card.addView(gh);
        }
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openDetailSafe(e); }
        });
        addPressEffect(card);
        return card;
    }


    /** Painel ao focar a busca: recentes, sugestoes e busca no GitHub. */
    private void showSearchPanel() {
        if (store == null) return;
        searchPanelOpen = true;
        showingSearch = false;
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(10), dp(16), dp(16));
        scroll.addView(page);

        List<String> recents = store.recentSearches();
        if (!recents.isEmpty()) {
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = text("Buscas recentes", 16, TEXT, true);
            t.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(t);
            Button clear = new Button(this);
            clear.setText("Apagar");
            clear.setAllCaps(false);
            clear.setTextSize(13);
            clear.setTextColor(RED_DARK);
            clear.setBackgroundColor(Color.TRANSPARENT);
            clear.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    store.clearRecentSearches();
                    showSearchPanel();
                }
            });
            head.addView(clear);
            page.addView(head);
            for (final String recent : recents) {
                Button row = chipButton("↺  " + recent, TEXT);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
                lp.setMargins(0, dp(4), 0, dp(4));
                row.setLayoutParams(lp);
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { setQuery(recent); }
                });
                page.addView(row);
            }
        }

        page.addView(sectionTitle("Explorar"));
        String[] ideas = {"termux", "musica", "video", "mensagens", "senhas",
                "arquivos", "navegador", "jogos"};
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        int ci = 0;
        for (final String idea : ideas) {
            Button chip = chipButton(idea, FACETS_DARK[ci++ % FACETS.length]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { setQuery(idea); }
            });
            chips.addView(chip);
        }
        hsv.addView(chips);
        page.addView(hsv);

        page.addView(sectionTitle("Não achou na loja?"));
        page.addView(text("Busque o repositório direto no GitHub e adicione "
                + "o app à loja pelo APK da release oficial.", 13, MUTED, false));
        Button gh = primaryButton("Buscar repositório no GitHub");
        gh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showGithubSearch(""); }
        });
        page.addView(gh);

        content.removeAllViews();
        content.addView(scroll);
        animateContentIn();
    }

    private void setQuery(String value) {
        if (searchField != null) {
            searchField.setText(value);
            searchField.setSelection(value.length());
        } else {
            query = value;
            runSearch(value);
        }
    }

    /** Linha de filtros/ordenacao acima dos resultados. */
    private View filterBar() {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(12), dp(4), dp(12), dp(4));
        row.addView(filterChip("Tudo", filterSource.isEmpty() && !filterInstalled
                && filterCategory.isEmpty(), new View.OnClickListener() {
            @Override public void onClick(View v) {
                filterSource = ""; filterCategory = ""; filterInstalled = false;
                runSearch(query);
            }
        }));
        row.addView(filterChip("F-Droid", "fdroid".equals(filterSource),
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        filterSource = "fdroid".equals(filterSource) ? "" : "fdroid";
                        runSearch(query);
                    }
                }));
        row.addView(filterChip("GitHub", "github".equals(filterSource),
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        filterSource = "github".equals(filterSource) ? "" : "github";
                        runSearch(query);
                    }
                }));
        row.addView(filterChip("Instalados", filterInstalled,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        filterInstalled = !filterInstalled;
                        runSearch(query);
                    }
                }));
        final String catLabel = filterCategory.isEmpty() ? "Categoria ▾"
                : categoryLabel(filterCategory) + " ▾";
        row.addView(filterChip(catLabel, !filterCategory.isEmpty(),
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showCategoryFilterDialog(); }
                }));
        row.addView(filterChip("Ordenar: " + sortLabel(sortMode) + " ▾",
                !"relevancia".equals(sortMode), new View.OnClickListener() {
                    @Override public void onClick(View v) { showSortDialog(); }
                }));
        hsv.addView(row);
        return hsv;
    }

    private Button filterChip(String label, boolean active, View.OnClickListener click) {
        Button chip = new Button(this);
        chip.setText(label);
        chip.setAllCaps(false);
        chip.setTextSize(13);
        chip.setTextColor(active ? Color.WHITE : SECONDARY_TEXT);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(999));
        d.setColor(active ? ACCENT : SECONDARY_BG);
        d.setStroke(dp(2), active ? ACCENT : SECONDARY_BORDER);
        chip.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        lp.setMargins(dp(4), 0, dp(4), 0);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(click);
        addPressEffect(chip);
        return chip;
    }

    private String categoryLabel(String category) {
        for (String[] c : CATEGORIES) if (c[0].equals(category)) return c[1];
        return category;
    }

    private String sortLabel(String sort) {
        if ("recentes".equals(sort)) return "mais recentes";
        if ("nome".equals(sort)) return "nome";
        if ("tamanho".equals(sort)) return "menor tamanho";
        return "relevância";
    }

    private void showCategoryFilterDialog() {
        final String[] labels = new String[CATEGORIES.length + 1];
        final String[] values = new String[CATEGORIES.length + 1];
        labels[0] = "Todas as categorias"; values[0] = "";
        for (int i = 0; i < CATEGORIES.length; i++) {
            labels[i + 1] = CATEGORIES[i][1];
            values[i + 1] = CATEGORIES[i][0];
        }
        dialog().setTitle("Filtrar por categoria")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        filterCategory = values[which];
                        runSearch(query);
                    }
                }).show();
    }

    private void showSortDialog() {
        final String[] labels = {"Relevância", "Mais recentes", "Nome", "Menor tamanho"};
        final String[] values = {"relevancia", "recentes", "nome", "tamanho"};
        dialog().setTitle("Ordenar resultados")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        sortMode = values[which];
                        runSearch(query);
                    }
                }).show();
    }

    // ---------------- busca / lista completa ----------------
    /** Tela imediata enquanto a primeira busca roda em segundo plano. */
    private void showSearching() {
        showingSearch = true;
        filtered = new ArrayList<>();
        displayedCount = 0;
        showAppList("Buscando “" + query.trim() + "”…", false);
    }

    /**
     * Busca em segundo plano (0.7.1): debounce no campo, cancelamento da
     * busca obsoleta, relevancia com o gosto pessoal so desempatando e
     * pagina de 80 resultados por vez. Digitar nao trava mais a tela.
     */
    private void runSearch(final String wanted) {
        if (wanted == null || wanted.trim().isEmpty()) { showHome(); return; }
        final int gen = searchGen.incrementAndGet();
        final List<AppEntry> catalog = store.apps;
        final Recommender rec = store.recommendationsEnabled() ? recommender : null;
        final SearchEngine.Options options = new SearchEngine.Options();
        options.source = filterSource;
        options.category = filterCategory;
        options.installedOnly = filterInstalled;
        options.installed = installedVersions.keySet();
        options.sort = sortMode;
        searchExec.execute(new Runnable() {
            @Override public void run() {
                final SearchEngine.Result result = SearchEngine.search(
                        catalog, wanted, rec, System.currentTimeMillis(),
                        new SearchEngine.Cancel() {
                            @Override public boolean cancelled() {
                                return gen != searchGen.get();
                            }
                        }, options);
                final List<String> suggestions =
                        SearchEngine.suggest(catalog, wanted, 6);
                if (result.cancelled) return;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (gen != searchGen.get() || detailEntry != null
                                || !"home".equals(currentTab)
                                || !wanted.equals(query)) return;
                        showingSearch = true;
                        currentSuggestions = suggestions;
                        filtered = result.apps;
                        displayedCount = Math.min(PAGE_SIZE, filtered.size());
                        showAppList(result.total + " resultado(s) para “"
                                + wanted.trim() + "”", false);
                        // aprende com a busca uma vez por termo, sem gravar
                        // na thread principal
                        String term = wanted.trim();
                        if (term.length() >= 2 && result.total > 0) {
                            store.recordRecentSearch(term);
                        }
                        if (term.length() >= 3 && store.recommendationsEnabled()
                                && !term.equalsIgnoreCase(lastRecordedQuery)) {
                            lastRecordedQuery = term;
                            recommender.recordSearch(term);
                            saveRecommenderAsync();
                        }
                    }
                });
            }
        });
    }

    private void showListPage() {
        // dados fora da thread principal, com cache por versao do catalogo;
        // a tela abre na hora com o titulo e preenche quando ficar pronto
        final String title = listPageTitle;
        final String category = listPageCategory;
        final String section = listPageSection;
        final long version = store.appsVersion;
        if (listPageCacheVersion != version) {
            listPageCache.clear();
            listPageCacheVersion = version;
        }
        final String cacheKey = category != null ? "cat:" + category
                : "sec:" + section + ":" + recommender.signalsVersion
                        + ":" + installedStamp;
        List<AppEntry> cached = listPageCache.get(cacheKey);
        if (cached != null) {
            filtered = cached;
            displayedCount = Math.min(PAGE_SIZE, filtered.size());
            showAppList(title + " • " + cached.size() + " apps", true);
            return;
        }
        filtered = new ArrayList<>();
        displayedCount = 0;
        showAppList(title + " • carregando…", true);
        final List<AppEntry> catalog = store.apps;
        final java.util.Set<String> installed = installedVersions.keySet();
        bg.execute(new Runnable() {
            @Override public void run() {
                List<AppEntry> out = new ArrayList<>();
                if (category != null) {
                    for (AppEntry e : catalog) {
                        if (e.categories.contains(category)) out.add(e);
                    }
                } else if ("foryou".equals(section)) {
                    out = recommender.recommend(catalog, installed,
                            System.currentTimeMillis(), 100);
                } else if (section != null && section.startsWith("affinity-cat:")) {
                    String cat = section.substring("affinity-cat:".length());
                    for (AppEntry e : catalog) {
                        if (e.categories.contains(cat) && e.hasApk()
                                && !installed.contains(e.packageName)) out.add(e);
                    }
                } else if (section != null && section.startsWith("affinity-author:")) {
                    String author = section.substring("affinity-author:".length());
                    for (AppEntry e : catalog) {
                        if (author.equals(e.author) && e.hasApk()
                                && !installed.contains(e.packageName)) out.add(e);
                    }
                } else if ("github".equals(section)) {
                    for (AppEntry e : catalog) {
                        if ("github".equals(e.source)) out.add(e);
                    }
                } else if ("new".equals(section)) {
                    out = topNew(catalog, Math.min(300, catalog.size()));
                } else {
                    out = topRecent(catalog, Math.min(300, catalog.size()));
                }
                final List<AppEntry> result = out;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (detailEntry != null || listPageTitle == null
                                || !title.equals(listPageTitle)) return;
                        if (listPageCacheVersion == version) {
                            listPageCache.put(cacheKey, result);
                        }
                        filtered = result;
                        displayedCount = Math.min(PAGE_SIZE, filtered.size());
                        showAppList(title + " • " + result.size() + " apps", true);
                    }
                });
            }
        });
    }

    private void showAppList(String header, boolean withBack) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        if (withBack) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(6), dp(16), dp(2));
            Button back = secondaryButton("‹ Voltar");
            back.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    listPageTitle = null;
                    listPageCategory = null;
                    listPageSection = null;
                    showTab(currentTab);
                }
            });
            row.addView(back);
            page.addView(row);
        }
        listHeader = text(header, 13, MUTED, false);
        listHeader.setPadding(dp(16), dp(6), dp(16), dp(2));
        page.addView(listHeader);
        if (showingSearch && !query.trim().isEmpty()) {
            page.addView(filterBar());
            if (!currentSuggestions.isEmpty()) {
                HorizontalScrollView hsv = new HorizontalScrollView(this);
                hsv.setHorizontalScrollBarEnabled(false);
                LinearLayout chips = new LinearLayout(this);
                chips.setOrientation(LinearLayout.HORIZONTAL);
                chips.setPadding(dp(12), dp(2), dp(12), dp(4));
                chips.addView(text("Sugestões: ", 12, MUTED, false));
                for (final String suggestion : currentSuggestions) {
                    if (suggestion.equalsIgnoreCase(query.trim())) continue;
                    Button chip = chipButton(suggestion, BLUE_DARK);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { setQuery(suggestion); }
                    });
                    chips.addView(chip);
                }
                hsv.addView(chips);
                page.addView(hsv);
            }
        }
        if (filtered.isEmpty()) {
            boolean searching = showingSearch && !query.trim().isEmpty()
                    && header.startsWith("Buscando");
            if (searching) {
                page.addView(skeletonCard(72));
                page.addView(skeletonCard(72));
                page.addView(skeletonCard(72));
            } else {
                TextView empty = text(store.apps.isEmpty() && syncing
                        ? "Baixando o catálogo aos poucos… os apps vão aparecendo aqui."
                        : "Nenhum app encontrado para “" + query.trim() + "”.\n"
                                + "Confira a escrita, tire os filtros ou busque "
                                + "o repositório direto no GitHub.", 14, MUTED, false);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(dp(24), dp(36), dp(24), dp(10));
                page.addView(empty);
                if (showingSearch && !query.trim().isEmpty()) {
                    Button gh = primaryButton("Buscar “" + query.trim() + "” no GitHub");
                    LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
                    glp.setMargins(dp(24), dp(6), dp(24), dp(6));
                    gh.setLayoutParams(glp);
                    gh.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { showGithubSearch(query.trim()); }
                    });
                    page.addView(gh);
                }
            }
        }
        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setPadding(dp(10), 0, dp(10), dp(10));
        listView.setClipToPadding(false);
        // pagina de resultados: so PAGE_SIZE linhas por vez (0.7.1)
        listMoreButton = secondaryButton("");
        listMoreButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                displayedCount = Math.min(displayedCount + PAGE_SIZE, filtered.size());
                if (adapter != null) adapter.notifyDataSetChanged();
                updateMoreButton();
            }
        });
        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER);
        footer.addView(listMoreButton);
        listView.addFooterView(footer);
        adapter = new AppAdapter();
        listView.setAdapter(adapter);
        updateMoreButton();
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                if (pos < filtered.size()) openDetailSafe(filtered.get(pos));
            }
        });
        page.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        content.removeAllViews();
        content.addView(page);
    }

    private void updateMoreButton() {
        if (listMoreButton == null) return;
        int remaining = filtered.size() - displayedCount;
        if (remaining > 0) {
            listMoreButton.setText("Mostrar mais (" + remaining + " restantes)");
            listMoreButton.setVisibility(View.VISIBLE);
        } else {
            listMoreButton.setVisibility(View.GONE);
        }
    }

    // ---------------- categorias ----------------
    private void showCategories() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(12), dp(16), dp(16));
        scroll.addView(page);
        page.addView(text("Categorias", 20, TEXT, true));
        TextView sub = text(store.apps.size() + " apps no catálogo", 13, MUTED, false);
        sub.setPadding(0, dp(2), 0, dp(12));
        page.addView(sub);

        if (categoryCountsCache == null
                || categoryCountsVersion != store.appsVersion) {
            Map<String, Integer> counts = new HashMap<>();
            for (AppEntry e : store.apps) {
                for (String c : e.categories) {
                    Integer n = counts.get(c);
                    counts.put(c, n == null ? 1 : n + 1);
                }
            }
            categoryCountsCache = counts;
            categoryCountsVersion = store.appsVersion;
        }
        Map<String, Integer> counts = categoryCountsCache;
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        int catIndex = 0;
        for (final String[] cat : CATEGORIES) {
            Integer n = counts.get(cat[0]);
            if (n == null || n == 0) continue;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(12), dp(14), dp(12), dp(14));
            GradientDrawable bgd = new GradientDrawable();
            bgd.setCornerRadius(dp(16));
            bgd.setColor(SURFACE);
            bgd.setStroke(1, BORDER);
            card.setBackground(bgd);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            card.setLayoutParams(lp);

            int facet = FACETS[catIndex++ % FACETS.length];
            TextView initial = text(cat[1].substring(0, 1), 17,
                    (facet == YELLOW || facet == GREEN) ? 0xFF0A2429 : Color.WHITE, true);
            initial.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(facet);
            initial.setBackground(circle);
            initial.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
            card.addView(initial);

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(10), 0, 0, 0);
            TextView name = text(cat[1], 14, TEXT, true);
            name.setMaxLines(2);
            texts.addView(name);
            texts.addView(text(n + " apps", 12, MUTED, false));
            card.addView(texts);

            final String category = cat[0];
            final String title = cat[1];
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    listPageTitle = title;
                    listPageCategory = category;
                    listPageSection = null;
                    recommender.recordCategory(category);
                    saveRecommenderAsync();
                    showListPage();
                }
            });
            grid.addView(card);
        }
        page.addView(grid);
        content.removeAllViews();
        content.addView(scroll);
    }

    // ---------------- atualizacoes ----------------
    private void showUpdates() {
        filtered = new ArrayList<>();
        displayedCount = 0;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(6), dp(8), dp(6), dp(8));
        final TextView head = text("Verificando atualizações…", 18, TEXT, true);
        head.setPadding(dp(10), dp(4), dp(10), 0);
        page.addView(head);
        TextView sub = text("Comparado com os apps instalados neste aparelho. "
                + "Atualiza pelo instalador escolhido nos Ajustes ("
                + Installers.label(store.installMethod()) + ").", 13, MUTED, false);
        sub.setPadding(dp(10), dp(4), dp(10), dp(8));
        page.addView(sub);
        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setPadding(dp(4), 0, dp(4), dp(10));
        listView.setClipToPadding(false);
        adapter = new AppAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                if (pos < filtered.size()) openDetailSafe(filtered.get(pos));
            }
        });
        page.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        content.removeAllViews();
        content.addView(page);
        bg.execute(new Runnable() {
            @Override public void run() {
                final List<AppEntry> updates = computeUpdates();
                main.post(new Runnable() {
                    @Override public void run() {
                        updatesCount = updates.size();
                        paintTabs();
                        if (detailEntry != null || !"updates".equals(currentTab)
                                || listPageTitle != null) return;
                        filtered = updates;
                        displayedCount = filtered.size();
                        head.setText(updates.isEmpty()
                                ? "Nenhuma atualização disponível"
                                : updates.size() + " atualização(ões) disponível(is)");
                        if (adapter != null) adapter.notifyDataSetChanged();
                    }
                });
            }
        });
    }

    private List<AppEntry> computeUpdates() {
        List<AppEntry> out = new ArrayList<>();
        Map<String, Long> installed = installedVersions;
        for (AppEntry e : store.apps) {
            Long code = installed.get(e.packageName);
            if (code != null && e.isUpdateFor(code)
                    && e.compatibleWith(Build.VERSION.SDK_INT, Build.SUPPORTED_ABIS)) {
                out.add(e);
            }
        }
        return out;
    }

    // ---------------- ajustes ----------------
    private void showSettings() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(14), dp(18), dp(18));
        scroll.addView(page);

        LinearLayout about = new LinearLayout(this);
        about.setOrientation(LinearLayout.HORIZONTAL);
        about.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        about.addView(logo);
        LinearLayout aboutTexts = new LinearLayout(this);
        aboutTexts.setOrientation(LinearLayout.VERTICAL);
        aboutTexts.setPadding(dp(12), 0, 0, 0);
        aboutTexts.addView(text(APP_NAME + " " + APP_VERSION, 18, TEXT, true));
        aboutTexts.addView(text("Apps livres do F-Droid e do GitHub, download com "
                + "verificação SHA-256 e vários instaladores.", 12, MUTED, false));
        about.addView(aboutTexts);
        page.addView(about);

        page.addView(sectionTitle("Tema"));
        page.addView(choiceRow(
                new String[]{"Claro", "Escuro", "Seguir o sistema"},
                new String[]{Store.THEME_LIGHT, Store.THEME_DARK, Store.THEME_SYSTEM},
                store.themeMode(),
                new ChoiceListener() {
                    @Override public void onChoice(String value) {
                        store.setThemeMode(value);
                        applyPalette(wantsDarkTheme());
                        rebuildUi();
                        toast("Tema aplicado");
                    }
                }));

        // ---- atualizacoes da propria loja (0.9.0) ----
        page.addView(sectionTitle("Atualizações da loja"));
        page.addView(text("A DroidLivre confere as releases do seu repositório "
                + "no GitHub (" + SelfUpdate.REPO + ") e avisa quando sai "
                + "versão nova. Nada é instalado em silêncio sem o "
                + "interruptor de atualizar automaticamente ligado.",
                13, MUTED, false));
        if (selfUpdateRelease != null
                && SelfUpdate.isNewer(selfUpdateRelease.version, APP_VERSION)
                && selfUpdateRelease.hasApk()) {
            TextView avail = text("Versão " + selfUpdateRelease.version
                    + " disponível (" + AppEntry.formatSize(selfUpdateRelease.size)
                    + "). Você está na " + APP_VERSION + ".", 14, GREEN_DARK, true);
            avail.setPadding(0, dp(6), 0, 0);
            page.addView(avail);
            if (!selfUpdateRelease.notes.trim().isEmpty()) {
                String notes = AppEntry.stripHtml(selfUpdateRelease.notes);
                if (notes.length() > 600) notes = notes.substring(0, 600) + "…";
                page.addView(text(notes, 12, MUTED, false));
            }
            Button updateNow = primaryButton(
                    "Atualizar a DroidLivre para " + selfUpdateRelease.version);
            updateNow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { startSelfUpdate(); }
            });
            page.addView(updateNow);
        } else {
            long lastCheck = store.selfUpdateLastCheck();
            page.addView(text("Você está na versão " + APP_VERSION + "."
                    + (lastCheck > 0
                            ? " Última verificação: " + formatDate(lastCheck) + "."
                            : " Ainda não verificou nesta versão."),
                    13, MUTED, false));
        }
        Button checkUpdate = secondaryButton(selfUpdateChecking
                ? "Verificando…" : "Verificar atualização agora");
        checkUpdate.setEnabled(!selfUpdateChecking);
        checkUpdate.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { checkSelfUpdate(true); }
        });
        page.addView(checkUpdate);
        page.addView(switchRow("Verificar automaticamente ao abrir",
                "No máximo uma vez por dia, sem travar a abertura.",
                store.selfUpdateCheckEnabled(),
                new SwitchListener() {
                    @Override public void onSwitch(boolean checked) {
                        store.setSelfUpdateCheckEnabled(checked);
                        toast(checked ? "Verificação automática ligada"
                                : "Verificação automática desligada");
                    }
                }));
        page.addView(switchRow("Atualizar automaticamente",
                "Ao achar versão nova, baixa e instala sozinha pelo método "
                        + "de instalação escolhido. Desligado, só avisa.",
                store.selfUpdateAutoEnabled(),
                new SwitchListener() {
                    @Override public void onSwitch(boolean checked) {
                        store.setSelfUpdateAutoEnabled(checked);
                        toast(checked
                                ? "A loja vai se atualizar sozinha quando houver versão nova"
                                : "A loja só vai avisar; você toca para atualizar");
                    }
                }));

        // ---- central de instaladores (0.9.0) ----
        page.addView(sectionTitle("Central de instaladores"));
        page.addView(text("Escolha o instalador padrão. Na página de cada app "
                + "dá para usar outro só naquela vez. O estado mostra o que "
                + "realmente está disponível neste aparelho.", 13, MUTED, false));
        Installers.State[] states = installerStates();
        for (final Installers.State state : states) {
            page.addView(installerCard(state, true));
        }

        page.addView(sectionTitle("Shizuku"));
        page.addView(text(ShizukuInstaller.statusText(), 14, TEXT, false));
        Button perm = primaryButton("Autorizar no Shizuku");
        perm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!ShizukuInstaller.isAvailable()) {
                    toast("Shizuku não está ativo. Abra o Shizuku e inicie o serviço.");
                    return;
                }
                ShizukuInstaller.requestPermission(new ShizukuInstaller.PermissionCallback() {
                    @Override public void onResult(final boolean granted) {
                        main.post(new Runnable() {
                            @Override public void run() {
                                toast(granted ? "Shizuku autorizado" : "Permissão negada no Shizuku");
                                showSettings();
                            }
                        });
                    }
                });
            }
        });
        page.addView(perm);

        page.addView(sectionTitle("Recomendações “Para você”"));
        page.addView(text("A loja aprende neste aparelho, sem conta e sem enviar "
                + "dados, quais tipos de app você instala, abre e busca — e mostra "
                + "mais desse tipo na prateleira “Para você”.", 13, MUTED, false));
        LinearLayout recoRow = new LinearLayout(this);
        recoRow.setOrientation(LinearLayout.HORIZONTAL);
        recoRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView recoLabel = text("Recomendações ligadas", 15, TEXT, true);
        recoLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        recoRow.addView(recoLabel);
        Switch recoSwitch = new Switch(this);
        recoSwitch.setChecked(store.recommendationsEnabled());
        styleSwitch(recoSwitch);
        recoSwitch.setOnCheckedChangeListener(
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(
                            android.widget.CompoundButton b, boolean checked) {
                        store.setRecommendationsEnabled(checked);
                        toast(checked ? "Recomendações ligadas" : "Recomendações desligadas");
                    }
                });
        recoRow.addView(recoSwitch);
        page.addView(recoRow);
        Button clearReco = secondaryButton("Apagar aprendizado");
        clearReco.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (pendingRecoSave != null) {
                    main.removeCallbacks(pendingRecoSave);
                    pendingRecoSave = null;
                }
                recommender.clear();
                store.clearRecommender();
                toast("Aprendizado apagado. A loja recomeça do zero.");
            }
        });
        page.addView(clearReco);

        page.addView(sectionTitle("Fonte GitHub"));
        page.addView(text("Apps open source que publicam APK nas releases oficiais "
                + "do GitHub (Obtainium, Shizuku, Seal, Mihon, LocalSend e mais), "
                + "integrados ao catálogo com origem “GitHub”.", 13, MUTED, false));
        LinearLayout ghRow = new LinearLayout(this);
        ghRow.setOrientation(LinearLayout.HORIZONTAL);
        ghRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout ghTexts = new LinearLayout(this);
        ghTexts.setOrientation(LinearLayout.VERTICAL);
        ghTexts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ghTexts.addView(text("Apps do GitHub", 15, TEXT, true));
        int ghCount = store.githubCount();
        long ghSync = store.githubLastSync();
        String ghMeta = ghCount >= 0 ? ghCount + " apps" : "ainda não sincronizada";
        if (ghSync > 0) ghMeta += " • " + formatDate(ghSync);
        ghTexts.addView(text(ghMeta, 11, BLUE_DARK, false));
        String ghError = store.githubError();
        if (ghError != null && !ghError.isEmpty()) {
            ghTexts.addView(text("Última sincronização falhou: " + ghError, 11, WARN, false));
        }
        ghRow.addView(ghTexts);
        Switch ghSwitch = new Switch(this);
        ghSwitch.setChecked(store.githubEnabled());
        styleSwitch(ghSwitch);
        ghSwitch.setOnCheckedChangeListener(
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(
                            android.widget.CompoundButton b, boolean checked) {
                        store.setGithubEnabled(checked);
                        toast(checked ? "GitHub ativado. Buscando aos poucos…"
                                : "GitHub desativado. Sincronizando…");
                        syncNow();
                    }
                });
        ghRow.addView(ghSwitch);
        page.addView(ghRow);
        for (final String repo : store.customGithubRepos()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = text("GitHub: " + repo, 13, TEXT, false);
            label.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(label);
            Button remove = secondaryButton("Remover");
            remove.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    store.removeCustomGithubRepo(repo);
                    toast(repo + " removido");
                    showSettings();
                    syncNow();
                }
            });
            row.addView(remove);
            page.addView(row);
        }
        Button searchGithub = primaryButton("Buscar repositório no GitHub");
        searchGithub.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showGithubSearch(""); }
        });
        page.addView(searchGithub);
        Button addGithub = secondaryButton("Adicionar repositório do GitHub");
        addGithub.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showAddGithubDialog(); }
        });
        page.addView(addGithub);

        page.addView(sectionTitle("Lojas e repositórios"));
        page.addView(text("Ligue as lojas que quiser. Cada uma baixa seu catálogo "
                + "aos poucos e os apps mostram de qual loja vieram.", 13, MUTED, false));
        int repoIndex = 0;
        for (final Store.Repo repo : store.allRepos()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            GradientDrawable card = new GradientDrawable();
            card.setCornerRadius(dp(14));
            card.setColor(SURFACE);
            card.setStroke(1, BORDER);
            row.setBackground(card);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.setMargins(0, dp(4), 0, dp(4));
            row.setLayoutParams(rowLp);

            View dot = new View(this);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(FACETS[repoIndex++ % FACETS.length]);
            dot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(12), dp(12));
            dotLp.setMargins(0, 0, dp(10), 0);
            dot.setLayoutParams(dotLp);
            row.addView(dot);

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            texts.addView(text(repo.name, 15, TEXT, true));
            texts.addView(text(repo.description, 12, MUTED, false));
            int count = store.repoCount(repo);
            long repoSync = store.repoLastSync(repo);
            String meta = count >= 0 ? count + " apps" : "ainda não sincronizada";
            if (repoSync > 0) meta += " • " + formatDate(repoSync);
            if (repo.custom) meta += " • personalizada";
            texts.addView(text(meta, 11, BLUE_DARK, false));
            String repoError = store.repoError(repo);
            if (repoError != null && !repoError.isEmpty()) {
                texts.addView(text("Última sincronização falhou: " + repoError, 11, WARN, false));
            }
            if (repo.custom && !repo.fingerprint.isEmpty()) {
                texts.addView(text("Fingerprint: "
                        + repo.fingerprint.substring(0, Math.min(16, repo.fingerprint.length()))
                        + "… (registrada; downloads conferidos por SHA-256)", 11, MUTED, false));
            }
            row.addView(texts);

            Switch sw = new Switch(this);
            sw.setChecked(store.repoEnabled(repo));
            styleSwitch(sw);
            sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                    store.setRepoEnabled(repo, checked);
                    toast(checked ? repo.name + " ativada. Baixando aos poucos…"
                            : repo.name + " desativada. Sincronizando…");
                    syncNow();
                }
            });
            row.addView(sw);
            page.addView(row);
            if (repo.custom) {
                Button remove = secondaryButton("Remover " + repo.name);
                remove.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dialog()
                                .setTitle("Remover loja?")
                                .setMessage("Remover \u201C" + repo.name + "\u201D ("
                                        + repo.base + ")? Os apps dela saem do "
                                        + "catálogo na próxima sincronização. "
                                        + "Nada é desinstalado.")
                                .setPositiveButton("Remover", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int w) {
                                        store.removeCustomRepo(repo);
                                        toast(repo.name + " removida");
                                        showSettings();
                                        syncNow();
                                    }
                                })
                                .setNegativeButton("Cancelar", null)
                                .show();
                    }
                });
                page.addView(remove);
            }
        }

        Button addRepo = primaryButton("Adicionar loja personalizada");
        addRepo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showAddRepoDialog(); }
        });
        page.addView(addRepo);
        page.addView(text("Qualquer repositório no formato F-Droid, por HTTPS. "
                + "Ex.: https://exemplo.org/fdroid/repo ou a URL com "
                + "?fingerprint=… que a loja divulga.", 12, MUTED, false));

        String last = store.lastSync > 0
                ? new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR"))
                        .format(new Date(store.lastSync))
                : "nunca";
        page.addView(text("Última sincronização: " + last + " • " + store.apps.size() + " apps",
                13, MUTED, false));

        Button sync = primaryButton("Sincronizar agora");
        sync.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { syncNow(); }
        });
        page.addView(sync);

        Button clear = secondaryButton("Limpar cache");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dialog()
                        .setTitle("Limpar cache?")
                        .setMessage("Apaga o catálogo, ícones e APKs baixados. "
                                + "Na próxima abertura a loja sincroniza de novo.")
                        .setPositiveButton("Limpar", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                bg.execute(new Runnable() {
                                    @Override public void run() {
                                        store.clearCache();
                                        main.post(new Runnable() {
                                            @Override public void run() {
                                                toast("Cache limpo");
                                                showSettings();
                                                syncNow();
                                            }
                                        });
                                    }
                                });
                            }
                        })
                        .setNegativeButton("Cancelar", null)
                        .show();
            }
        });
        page.addView(clear);

        String lastError = LojaApp.readError(this);
        if (lastError != null) {
            page.addView(sectionTitle("Último erro registrado"));
            TextView err = text(lastError.length() > 1200
                    ? lastError.substring(0, 1200) + "…" : lastError, 11, WARN, false);
            err.setTextIsSelectable(true);
            page.addView(err);
        }

        content.removeAllViews();
        content.addView(scroll);
    }

    private interface SwitchListener { void onSwitch(boolean checked); }

    /** Linha titulo + descricao + interruptor (Ajustes). */
    private View switchRow(String title, String description, boolean checked,
                           final SwitchListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(4));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        texts.addView(text(title, 15, TEXT, true));
        if (description != null && !description.isEmpty()) {
            texts.addView(text(description, 12, MUTED, false));
        }
        row.addView(texts);
        Switch sw = new Switch(this);
        sw.setChecked(checked);
        styleSwitch(sw);
        sw.setOnCheckedChangeListener(
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(
                            android.widget.CompoundButton b, boolean isChecked) {
                        listener.onSwitch(isChecked);
                    }
                });
        row.addView(sw);
        return row;
    }

    private interface ChoiceListener { void onChoice(String value); }

    /** Fileira de opcoes selecionaveis (tema, metodo de instalacao). */
    private View choiceRow(String[] labels, final String[] values, String current,
                           final ChoiceListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, dp(6));
        for (int i = 0; i < labels.length; i++) {
            final String value = values[i];
            boolean active = value.equals(current);
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setAllCaps(false);
            b.setTextSize(13);
            b.setTextColor(active ? Color.WHITE : SECONDARY_TEXT);
            b.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            GradientDrawable d = new GradientDrawable();
            d.setCornerRadius(dp(999));
            d.setColor(active ? ACCENT : SECONDARY_BG);
            d.setStroke(dp(2), active ? ACCENT : SECONDARY_BORDER);
            b.setBackground(d);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, dp(44), 1f);
            lp.setMargins(i == 0 ? 0 : dp(6), 0, 0, 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { listener.onChoice(value); }
            });
            row.addView(b);
        }
        return row;
    }

    private void showAddRepoDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText nameInput = new EditText(this);
        nameInput.setHint("Nome da loja (opcional)");
        nameInput.setSingleLine(true);
        nameInput.setTextColor(TEXT);
        nameInput.setHintTextColor(MUTED);
        form.addView(nameInput);
        final EditText urlInput = new EditText(this);
        urlInput.setHint("https://exemplo.org/fdroid/repo");
        urlInput.setSingleLine(true);
        urlInput.setTextColor(TEXT);
        urlInput.setHintTextColor(MUTED);
        urlInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        form.addView(urlInput);
        TextView note = text("Só HTTPS. Ao adicionar, a loja baixa o índice "
                + "aos poucos para conferir e contar os apps.", 12, MUTED, false);
        note.setPadding(0, dp(8), 0, 0);
        form.addView(note);
        dialog()
                .setTitle("Adicionar loja personalizada")
                .setView(form)
                .setPositiveButton("Adicionar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            Store.Repo repo = store.addCustomRepo(
                                    nameInput.getText().toString(),
                                    urlInput.getText().toString());
                            toast(repo.name + " adicionada. Baixando o catálogo aos poucos…");
                            showSettings();
                            syncNow();
                        } catch (IllegalArgumentException ex) {
                            dialog()
                                    .setTitle("Não deu para adicionar")
                                    .setMessage(ex.getMessage())
                                    .setPositiveButton("Entendi", null)
                                    .show();
                        }
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showAddGithubDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText input = new EditText(this);
        input.setHint("dono/repo, ex.: localsend/localsend");
        input.setSingleLine(true);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        form.addView(input);
        TextView note = text("O projeto precisa publicar APK nas releases do "
                + "GitHub. A loja busca a release mais recente e integra ao catálogo.",
                12, MUTED, false);
        note.setPadding(0, dp(8), 0, 0);
        form.addView(note);
        dialog()
                .setTitle("Adicionar repositório do GitHub")
                .setView(form)
                .setPositiveButton("Adicionar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            String repo = store.addCustomGithubRepo(
                                    input.getText().toString());
                            store.setGithubEnabled(true);
                            toast(repo + " adicionado. Buscando a release…");
                            showSettings();
                            syncNow();
                        } catch (IllegalArgumentException ex) {
                            dialog()
                                    .setTitle("Não deu para adicionar")
                                    .setMessage(ex.getMessage())
                                    .setPositiveButton("Entendi", null)
                                    .show();
                        }
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }


    // ---------------- busca de repositorios no GitHub (0.8.0) ----------------
    private void showGithubSearch(String initialQuery) {
        githubScreenOpen = true;
        searchPanelOpen = false;
        detailEntry = null;
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(10), dp(16), dp(18));
        scroll.addView(page);

        Button back = secondaryButton("‹ Voltar");
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                githubScreenOpen = false;
                refreshCurrent();
            }
        });
        page.addView(back);
        page.addView(text("Repositórios no GitHub", 20, TEXT, true));
        page.addView(text("Ache o projeto, confira as estrelas e adicione à "
                + "loja. Só entra quem publica APK na release oficial.",
                13, MUTED, false));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(6));
        final EditText input = new EditText(this);
        input.setHint("Nome do projeto, ex.: localsend");
        input.setSingleLine(true);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setCornerRadius(dp(999));
        inputBg.setColor(SURFACE);
        inputBg.setStroke(dp(1), BORDER);
        input.setBackground(inputBg);
        input.setPadding(dp(16), dp(11), dp(16), dp(11));
        input.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!initialQuery.isEmpty()) {
            input.setText(initialQuery);
            input.setSelection(initialQuery.length());
        } else if (!githubQuery.isEmpty()) {
            input.setText(githubQuery);
        }
        row.addView(input);
        Button go = primaryButton("Buscar");
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(dp(104), dp(50));
        goLp.setMargins(dp(8), 0, 0, 0);
        go.setLayoutParams(goLp);
        row.addView(go);
        page.addView(row);

        final LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        page.addView(results);

        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                runGithubSearch(input.getText().toString(), results);
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId,
                                                    android.view.KeyEvent event) {
                runGithubSearch(input.getText().toString(), results);
                return true;
            }
        });

        if (!initialQuery.isEmpty()) {
            runGithubSearch(initialQuery, results);
        } else if (!githubResults.isEmpty()) {
            renderGithubResults(results, githubResults);
        } else {
            TextView hint = text("Exemplos: seal, mihon, localsend, "
                    + "obtainium, heliboard…", 13, MUTED, false);
            hint.setPadding(0, dp(14), 0, 0);
            results.addView(hint);
        }

        content.removeAllViews();
        content.addView(scroll);
        animateContentIn();
    }

    private void runGithubSearch(final String rawQuery, final LinearLayout results) {
        final String q = rawQuery == null ? "" : rawQuery.trim();
        if (q.length() < 2) { toast("Digite pelo menos 2 letras"); return; }
        githubQuery = q;
        results.removeAllViews();
        results.addView(skeletonCard(84));
        results.addView(skeletonCard(84));
        results.addView(skeletonCard(84));
        bg.execute(new Runnable() {
            @Override public void run() {
                List<GithubSource.RepoInfo> found = store.cachedGithubSearch(q);
                String error = null;
                if (found == null) {
                    try {
                        found = GithubSource.searchRepos(q);
                        store.cacheGithubSearch(q, found);
                    } catch (Exception e) {
                        error = e.getMessage();
                    }
                }
                final List<GithubSource.RepoInfo> result = found;
                final String failure = error;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (!githubScreenOpen) return;
                        results.removeAllViews();
                        if (failure != null) {
                            TextView err = text("Não deu para buscar agora: "
                                    + failure, 14, WARN, false);
                            err.setPadding(0, dp(16), 0, 0);
                            results.addView(err);
                            return;
                        }
                        githubResults = result;
                        renderGithubResults(results, result);
                    }
                });
            }
        });
    }

    private void renderGithubResults(LinearLayout results,
                                     List<GithubSource.RepoInfo> repos) {
        results.removeAllViews();
        if (repos == null || repos.isEmpty()) {
            TextView empty = text("Nenhum repositório encontrado. "
                    + "Tente outro nome.", 14, MUTED, false);
            empty.setPadding(0, dp(16), 0, 0);
            results.addView(empty);
            return;
        }
        int index = 0;
        for (final GithubSource.RepoInfo info : repos) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            GradientDrawable bgd = new GradientDrawable();
            bgd.setCornerRadius(dp(16));
            bgd.setColor(SURFACE);
            bgd.setStroke(1, BORDER);
            card.setBackground(bgd);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(5), 0, dp(5));
            card.setLayoutParams(lp);

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            ImageView avatar = new ImageView(this);
            avatar.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
            avatar.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (!info.avatarUrl.isEmpty()) icons.loadUrl(info.avatarUrl, avatar, 128);
            top.addView(avatar);
            LinearLayout names = new LinearLayout(this);
            names.setOrientation(LinearLayout.VERTICAL);
            names.setPadding(dp(12), 0, 0, 0);
            names.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            names.addView(text(info.repo, 15, TEXT, true));
            String meta = "★ " + formatStars(info.stars);
            if (!info.language.isEmpty()) meta += " • " + info.language;
            if (!info.license.isEmpty()) meta += " • " + info.license;
            names.addView(text(meta, 12, BLUE_DARK, true));
            top.addView(names);
            card.addView(top);
            if (!info.description.isEmpty()) {
                TextView desc = text(info.description, 13, MUTED, false);
                desc.setMaxLines(3);
                desc.setPadding(0, dp(8), 0, 0);
                card.addView(desc);
            }
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, dp(8), 0, 0);
            Button add = primaryButton("Adicionar à loja");
            LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            add.setLayoutParams(addLp);
            add.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { addGithubRepoFlow(info, (Button) v); }
            });
            actions.addView(add);
            Button open = secondaryButton("Ver no GitHub");
            LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(46));
            openLp.setMargins(dp(8), 0, 0, 0);
            open.setLayoutParams(openLp);
            open.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    openUrl("https://github.com/" + info.repo);
                }
            });
            actions.addView(open);
            card.addView(actions);
            results.addView(card);
            animateIn(card, Math.min(index, 6) * 60L);
            index++;
        }
    }

    private String formatStars(long stars) {
        if (stars < 0) return "?";
        if (stars >= 1000) {
            return String.format(Locale.US, "%.1f mil", stars / 1000.0)
                    .replace(".0 ", " ");
        }
        return String.valueOf(stars);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            toast("Não foi possível abrir o navegador");
        }
    }

    /** Valida APK na release antes de adicionar; aviso claro se nao houver. */
    private void addGithubRepoFlow(final GithubSource.RepoInfo info, final Button button) {
        button.setEnabled(false);
        button.setText("Conferindo release…");
        bg.execute(new Runnable() {
            @Override public void run() {
                String error = null;
                AppEntry app = null;
                try {
                    app = GithubSource.checkRepoHasApk(info);
                } catch (Exception e) {
                    error = e.getMessage();
                }
                final AppEntry found = app;
                final String failure = error;
                main.post(new Runnable() {
                    @Override public void run() {
                        button.setEnabled(true);
                        if (failure != null) {
                            button.setText("Adicionar à loja");
                            dialog().setTitle("Não deu para conferir")
                                    .setMessage(failure)
                                    .setPositiveButton("Entendi", null).show();
                            return;
                        }
                        if (found == null) {
                            button.setText("Sem APK na release");
                            dialog().setTitle("Sem APK para instalar")
                                    .setMessage("O repositório " + info.repo
                                            + " não publica APK na release mais "
                                            + "recente, então não dá para instalar "
                                            + "pela loja. Ele continua disponível "
                                            + "no GitHub pelo botão ao lado.")
                                    .setPositiveButton("Entendi", null).show();
                            return;
                        }
                        try {
                            store.addCustomGithubRepo(info.repo);
                            store.setGithubEnabled(true);
                            button.setText("Adicionado ✓");
                            toast(found.displayName() + " entrou na loja. Sincronizando…");
                            syncNow();
                        } catch (IllegalArgumentException ex) {
                            button.setText("Já está na loja ✓");
                            toast(ex.getMessage());
                        }
                    }
                });
            }
        });
    }

    // ---------------- detalhe ----------------
    /** Clique num app nunca fecha a loja: erro vira aviso + registro. */
    private void openDetailSafe(final AppEntry e) {
        try {
            showDetail(e);
        } catch (Throwable t) {
            LojaApp.writeError(this, t);
            detailEntry = null;
            toast("Não consegui abrir este app agora. "
                    + "O erro ficou guardado nos Ajustes.");
            try { refreshCurrent(); } catch (Throwable ignored) { }
        }
    }

    /** Dados nulos vindos de cache/rede nao podem derrubar a pagina. */
    private void sanitize(AppEntry e) {
        if (e.packageName == null) e.packageName = "";
        if (e.name == null) e.name = "";
        if (e.summary == null) e.summary = "";
        if (e.description == null) e.description = "";
        if (e.whatsNew == null) e.whatsNew = "";
        if (e.author == null) e.author = "";
        if (e.license == null) e.license = "";
        if (e.repoName == null) e.repoName = "";
        if (e.versionName == null) e.versionName = "";
        if (e.source == null) e.source = "fdroid";
        if (e.githubRepo == null) e.githubRepo = "";
        if (e.featureGraphic == null) e.featureGraphic = "";
        if (e.githubLanguage == null) e.githubLanguage = "";
        if (e.githubDescription == null) e.githubDescription = "";
        if (e.categories == null) e.categories = new ArrayList<>();
        if (e.permissions == null) e.permissions = new ArrayList<>();
        if (e.nativeCode == null) e.nativeCode = new ArrayList<>();
        if (e.screenshots == null) e.screenshots = new ArrayList<>();
        // remove URLs vazias/nulas das capturas
        List<String> shots = new ArrayList<>();
        for (String url : e.screenshots) {
            if (url != null && !url.trim().isEmpty()) shots.add(url);
            if (shots.size() >= 10) break;
        }
        e.screenshots = shots;
    }

    private void showDetail(final AppEntry e) {
        if (e == null) return;
        sanitize(e);
        detailEntry = e;
        if (store != null && store.recommendationsEnabled()) {
            recommender.record(e, 1.0);
            saveRecommenderAsync(); // gravar nao trava a abertura da pagina
        }
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(10), dp(18), dp(20));
        scroll.addView(page);

        Button back = secondaryButton("‹ Voltar");
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                detailEntry = null;
                refreshCurrent();
            }
        });
        page.addView(back);

        // cabecalho estilo loja
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dp(12), 0, dp(6));
        ImageView icon = new ImageView(this);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(84), dp(84)));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icons.load(e, icon, true);
        top.addView(icon);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(14), 0, 0, 0);
        names.addView(text(e.displayName(), 22, TEXT, true));
        if (!e.author.isEmpty()) names.addView(text(e.author, 13, BLUE_DARK, true));
        if (!e.summary.isEmpty()) names.addView(text(e.summary, 14, MUTED, false));
        top.addView(names);
        page.addView(top);

        Long installed = installedVersions.get(e.packageName);
        boolean compatible = e.compatibleWith(Build.VERSION.SDK_INT, Build.SUPPORTED_ABIS);

        final ProgressBar progress = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        page.addView(progress);
        final TextView progressLabel = text("", 12, MUTED, false);
        page.addView(progressLabel);
        detailCancelButton = secondaryButton("Cancelar download");
        detailCancelButton.setVisibility(View.GONE);
        detailCancelButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                downloadCancel.set(true);
                progressLabel.setText("Cancelando…");
            }
        });
        page.addView(detailCancelButton);

        if (installed != null && !e.isUpdateFor(installed)) {
            Button open = primaryButton("Abrir app");
            open.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openApp(e.packageName); }
            });
            page.addView(open);
            page.addView(text("Já instalado na versão mais recente do catálogo.", 13, MUTED, false));
        } else if (!e.hasApk()) {
            page.addView(text("Este app ainda está chegando no catálogo. "
                    + "Aguarde a sincronização terminar para instalar.", 14, MUTED, false));
        } else {
            final String method = store.installMethod();
            String verb = installed != null ? "Atualizar" : "Instalar";
            Button install = primaryButton(verb + " pelo "
                    + Installers.label(method));
            install.setEnabled(compatible && !installing);
            install.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    installWithMethod(e, method, progress, progressLabel);
                }
            });
            page.addView(install);
            Button other = secondaryButton("Outros instaladores…");
            other.setEnabled(compatible && !installing);
            other.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    showInstallerPicker(e, progress, progressLabel);
                }
            });
            page.addView(other);
            if (Installers.SYSTEM.equals(method)) {
                TextView warn = text("O instalador do celular é o caminho normal "
                        + "do Android e pode recusar em aparelho com trava de FRP. "
                        + "Se recusar, use o Shizuku.", 12, WARN, false);
                warn.setPadding(0, dp(4), 0, 0);
                page.addView(warn);
            }
        }
        if (e.hasApk()) {
            // baixar so o arquivo, sem instalar (0.9.0)
            Button downloadFile = secondaryButton("Baixar arquivo do app");
            downloadFile.setEnabled(!installing);
            downloadFile.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    downloadFileFlow(e, progress, progressLabel);
                }
            });
            page.addView(downloadFile);
            TextView dlNote = text("Salva o APK em Downloads/DroidLivre/, "
                    + "sem instalar nada.", 12, MUTED, false);
            page.addView(dlNote);
        }
        if (!compatible) {
            TextView warn = text("Este app não é compatível com este aparelho "
                    + "(Android ou arquitetura).", 14, WARN, true);
            warn.setPadding(0, dp(6), 0, 0);
            page.addView(warn);
        }

        if (store.recommendationsEnabled()) {
            Map<String, String> catNames = new HashMap<>();
            for (String[] c : CATEGORIES) catNames.put(c[0], c[1]);
            String reason = recommender.reason(e, catNames);
            if (!reason.isEmpty()) {
                TextView why = text("★ " + reason, 13, BLUE_DARK, true);
                why.setPadding(0, dp(10), 0, 0);
                page.addView(why);
            }
        }
        if ("github".equals(e.source)) {
            TextView src = text("Fonte: release oficial no GitHub (" + e.githubRepo
                    + "). Download direto do projeto"
                    + (e.hash != null && e.hash.length() >= 32
                            ? ", com checksum conferido." : ".")
                    , 12, MUTED, false);
            src.setPadding(0, dp(8), 0, 0);
            page.addView(src);
        }

        // capturas de tela (0.8.0): carrossel preguiçoso, toque amplia.
        // Para GitHub, as imagens do README entram depois, sem travar.
        final LinearLayout shotsSection = new LinearLayout(this);
        shotsSection.setOrientation(LinearLayout.VERTICAL);
        page.addView(shotsSection);
        if (!e.screenshots.isEmpty()) {
            try {
                renderScreenshots(shotsSection, e, e.screenshots);
            } catch (Throwable t) {
                LojaApp.writeError(this, t);
                shotsSection.removeAllViews();
            }
        }
        final LinearLayout githubSection = new LinearLayout(this);
        githubSection.setOrientation(LinearLayout.VERTICAL);
        page.addView(githubSection);
        if ("github".equals(e.source) && !e.githubRepo.isEmpty()) {
            try {
                renderGithubRepoCard(githubSection, e, null);
                loadGithubDetail(e, shotsSection, githubSection);
            } catch (Throwable t) {
                LojaApp.writeError(this, t);
            }
        }

        // informacoes
        page.addView(sectionTitle("Informações"));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable infoBg = new GradientDrawable();
        infoBg.setCornerRadius(dp(14));
        infoBg.setColor(SURFACE);
        infoBg.setStroke(1, BORDER);
        info.setBackground(infoBg);
        info.setPadding(dp(14), dp(10), dp(14), dp(10));
        info.addView(infoRow("Versão", e.versionName + " (" + e.versionCode + ")"));
        info.addView(infoRow("Tamanho", AppEntry.formatSize(e.size)));
        if (!e.license.isEmpty()) info.addView(infoRow("Licença", e.license));
        info.addView(infoRow("Repositório", "github".equals(e.source)
                ? "GitHub • " + e.githubRepo : e.repoName));
        if (e.minSdk > 0) info.addView(infoRow("Android mínimo", "API " + e.minSdk));
        if (e.lastUpdated > 0) info.addView(infoRow("Atualizado em", formatDate(e.lastUpdated)));
        if (installed != null) info.addView(infoRow("Instalado", "código " + installed));
        info.addView(infoRow("Pacote", e.packageName));
        page.addView(info);

        content.removeAllViews();
        content.addView(scroll);
        animateContentIn();
        if (animationsOn) {
            icon.setScaleX(0.7f); icon.setScaleY(0.7f);
            icon.animate().scaleX(1f).scaleY(1f).setDuration(340)
                    .setInterpolator(new OvershootInterpolator(1.1f)).start();
        }

        // Texto longo (notas/descricao/permissoes) e formatado em segundo
        // plano e entra logo depois: abrir a pagina e imediato (0.7.1).
        final LinearLayout detailPage = page;
        bg.execute(new Runnable() {
            @Override public void run() {
                final String whatsNew = e.whatsNew != null
                        && !e.whatsNew.trim().isEmpty()
                        ? AppEntry.stripHtml(e.whatsNew) : null;
                final String description = !e.description.isEmpty()
                        ? AppEntry.stripHtml(e.description) : null;
                String perms = null;
                if (!e.permissions.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    for (String perm : e.permissions) {
                        sb.append("• ").append(prettyPermission(perm)).append("\n");
                    }
                    perms = sb.toString().trim();
                }
                final String permissions = perms;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (detailEntry != e) return;
                        if (whatsNew != null) {
                            detailPage.addView(sectionTitle("O que há de novo"));
                            detailPage.addView(text(whatsNew, 14, TEXT, false));
                        }
                        if (description != null) {
                            detailPage.addView(sectionTitle("Descrição"));
                            detailPage.addView(text(description, 14, TEXT, false));
                        }
                        if (permissions != null) {
                            detailPage.addView(sectionTitle(
                                    "Permissões (" + e.permissions.size() + ")"));
                            detailPage.addView(text(permissions, 12, MUTED, false));
                        }
                    }
                });
            }
        });
    }


    private void renderScreenshots(LinearLayout section, final AppEntry e,
                                   final List<String> shots) {
        section.removeAllViews();
        if (shots == null || shots.isEmpty()) return; // sem captura, sem secao
        section.addView(sectionTitle("Capturas de tela"));
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int index = 0;
        for (String url : shots) {
            final int shotIndex = index++;
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable bgd = new GradientDrawable();
            bgd.setCornerRadius(dp(16));
            bgd.setColor(ACCENT_SOFT);
            bgd.setStroke(1, BORDER);
            img.setBackground(bgd);
            img.setClipToOutline(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(148), dp(264));
            lp.setMargins(0, 0, dp(10), 0);
            img.setLayoutParams(lp);
            icons.loadUrl(url, img, 480, 1);
            img.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    showScreenshotFullscreen(e, shots, shotIndex);
                }
            });
            addPressEffect(img);
            row.addView(img);
            animateIn(img, Math.min(shotIndex, 5) * 60L);
        }
        hsv.addView(row);
        section.addView(hsv);
        TextView hint = text("Toque numa captura para ampliar", 11, MUTED, false);
        hint.setPadding(0, dp(6), 0, 0);
        section.addView(hint);
    }

    /** Captura em tela cheia: deslizar/botoes trocam, fechar e facil. */
    private void showScreenshotFullscreen(final AppEntry e, final List<String> shots,
                                          final int startIndex) {
        final int[] index = {startIndex};
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xF2060F12);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        img.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.addView(img);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(12), dp(12), dp(12));
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.gravity = Gravity.TOP;
        bar.setLayoutParams(barLp);
        final TextView counter = text("", 14, Color.WHITE, true);
        counter.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(counter);
        Button close = new Button(this);
        close.setText("✕ Fechar");
        close.setAllCaps(false);
        close.setTextColor(Color.WHITE);
        close.setBackgroundColor(Color.TRANSPARENT);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeScreenshotOverlay(); }
        });
        bar.addView(close);
        overlay.addView(bar);

        final Runnable showCurrent = new Runnable() {
            @Override public void run() {
                counter.setText(e.displayName() + "  •  " + (index[0] + 1)
                        + " de " + shots.size());
                icons.loadUrl(shots.get(index[0]), img, 900, 0); // tela cheia: prioridade, decode dimensionado
                if (animationsOn) {
                    img.setAlpha(0.4f);
                    img.animate().alpha(1f).setDuration(200).start();
                }
            }
        };
        Button prev = navArrow("‹", Gravity.LEFT | Gravity.CENTER_VERTICAL);
        prev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                index[0] = (index[0] - 1 + shots.size()) % shots.size();
                showCurrent.run();
            }
        });
        overlay.addView(prev);
        Button next = navArrow("›", Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                index[0] = (index[0] + 1) % shots.size();
                showCurrent.run();
            }
        });
        overlay.addView(next);
        // deslizar troca de captura
        final float[] downX = {0};
        img.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    downX[0] = event.getX();
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_UP) {
                    float dx = event.getX() - downX[0];
                    if (Math.abs(dx) > dp(48)) {
                        index[0] = dx < 0
                                ? (index[0] + 1) % shots.size()
                                : (index[0] - 1 + shots.size()) % shots.size();
                        showCurrent.run();
                    }
                    return true;
                }
                return false;
            }
        });
        screenshotOverlay = overlay;
        content.addView(overlay);
        showCurrent.run();
        animateIn(overlay, 0);
    }

    private Button navArrow(String label, int gravity) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(30);
        b.setTextColor(Color.WHITE);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(0x6606373B);
        b.setBackground(d);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(52), dp(52));
        lp.gravity = gravity;
        lp.setMargins(dp(8), 0, dp(8), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void closeScreenshotOverlay() {
        if (screenshotOverlay != null && screenshotOverlay.getParent() != null) {
            ((ViewGroup) screenshotOverlay.getParent()).removeView(screenshotOverlay);
        }
        screenshotOverlay = null;
    }

    /** Cartao do repositorio GitHub na pagina do app. */
    private void renderGithubRepoCard(LinearLayout section, final AppEntry e,
                                      GithubSource.RepoInfo info) {
        section.removeAllViews();
        section.addView(sectionTitle("Repositório no GitHub"));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bgd = new GradientDrawable();
        bgd.setCornerRadius(dp(16));
        bgd.setColor(SURFACE);
        bgd.setStroke(1, BORDER);
        card.setBackground(bgd);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView avatar = new ImageView(this);
        avatar.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        avatar.setScaleType(ImageView.ScaleType.FIT_CENTER);
        String avatarUrl = info != null && !info.avatarUrl.isEmpty()
                ? info.avatarUrl
                : "https://github.com/" + e.author + ".png?size=128";
        icons.loadUrl(avatarUrl, avatar, 128);
        top.addView(avatar);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(12), 0, 0, 0);
        names.addView(text(e.githubRepo, 15, TEXT, true));
        long stars = info != null ? info.stars : e.githubStars;
        String language = info != null && !info.language.isEmpty()
                ? info.language : e.githubLanguage;
        String license = info != null && !info.license.isEmpty()
                ? info.license : e.license;
        String meta = stars >= 0 ? "★ " + formatStars(stars) + " estrelas" : "Release oficial";
        if (!language.isEmpty()) meta += " • " + language;
        if (!license.isEmpty()) meta += " • " + license;
        names.addView(text(meta, 12, BLUE_DARK, true));
        top.addView(names);
        card.addView(top);
        String description = info != null && !info.description.isEmpty()
                ? info.description : e.githubDescription;
        if (!description.isEmpty()) {
            TextView desc = text(description, 13, MUTED, false);
            desc.setPadding(0, dp(8), 0, 0);
            card.addView(desc);
        }
        Button open = secondaryButton("Abrir repositório no GitHub");
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openUrl("https://github.com/" + e.githubRepo);
            }
        });
        card.addView(open);
        section.addView(card);
        animateIn(card, 0);
    }

    /** Metadados + imagens do README, sob demanda e sem travar a pagina. */
    private void loadGithubDetail(final AppEntry e, final LinearLayout shotsSection,
                                  final LinearLayout githubSection) {
        bg.execute(new Runnable() {
            @Override public void run() {
                GithubSource.RepoInfo info = null;
                List<String> images = null;
                try { info = GithubSource.fetchRepoInfo(e.githubRepo); }
                catch (Exception ignored) { }
                if (e.screenshots.isEmpty()) {
                    try {
                        images = GithubSource.fetchReadmeImages(e.githubRepo,
                                info != null ? info.defaultBranch : "main");
                    } catch (Exception ignored) { }
                }
                final GithubSource.RepoInfo finalInfo = info;
                final List<String> finalImages = images;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (detailEntry != e) return;
                        if (finalInfo != null) {
                            e.githubStars = finalInfo.stars;
                            e.githubLanguage = finalInfo.language;
                            e.githubDescription = finalInfo.description;
                            if (!finalInfo.license.isEmpty()) e.license = finalInfo.license;
                            renderGithubRepoCard(githubSection, e, finalInfo);
                        }
                        if (finalImages != null && !finalImages.isEmpty()
                                && e.screenshots.isEmpty()) {
                            e.screenshots = new ArrayList<>(finalImages);
                            renderScreenshots(shotsSection, e, e.screenshots);
                        }
                    }
                });
            }
        });
    }

    /** Grava o aprendizado agrupado e fora da thread principal. */
    private void saveRecommenderAsync() {
        if (pendingRecoSave != null) main.removeCallbacks(pendingRecoSave);
        pendingRecoSave = new Runnable() {
            @Override public void run() {
                pendingRecoSave = null;
                bg.execute(new Runnable() {
                    @Override public void run() { store.saveRecommender(recommender); }
                });
            }
        };
        main.postDelayed(pendingRecoSave, 700);
    }

    private View infoRow(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(4), 0, dp(4));
        TextView l = text(label, 13, MUTED, false);
        l.setLayoutParams(new LinearLayout.LayoutParams(dp(130), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(l);
        TextView v = text(value, 13, TEXT, false);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(v);
        return row;
    }

    private String formatDate(long millis) {
        return new SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))
                .format(new Date(millis));
    }

    private String prettyPermission(String p) {
        String prefix = "android.permission.";
        return p.startsWith(prefix) ? p.substring(prefix.length()) : p;
    }

    private void openApp(String pkg) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) toast("Este app não tem tela inicial para abrir");
        else startActivity(intent);
    }

    // ---------------- sincronizar / instalar ----------------
    private void syncNow() {
        if (syncing) return;
        syncing = true;
        if (statusRetry != null) statusRetry.setVisibility(View.GONE);
        bg.execute(new Runnable() {
            @Override public void run() {
                try {
                    store.sync(new Store.Progress() {
                        @Override public void onStatus(String message, int percent) {
                            setStatus(message, percent);
                        }
                    }, new Store.PartialListener() {
                        @Override public void onPartial(final int count) {
                            // 0.7.1: sincronizar nao pode roubar a tela de
                            // quem esta buscando/navegando. So atualiza o
                            // Inicio parado no topo, no maximo a cada 2,5 s.
                            long now = System.currentTimeMillis();
                            if (now - lastPartialUi < 2500) return;
                            lastPartialUi = now;
                            main.post(new Runnable() {
                                @Override public void run() {
                                    boolean idleHome = "home".equals(currentTab)
                                            && query.trim().isEmpty()
                                            && listPageTitle == null
                                            && detailEntry == null
                                            && (homeScroll == null
                                                    || homeScroll.getScrollY() <= dp(80));
                                    if (idleHome) refreshCurrent();
                                }
                            });
                        }
                    });
                    final int updates = computeUpdates().size();
                    main.post(new Runnable() {
                        @Override public void run() {
                            syncing = false;
                            refreshInstalledAsync(true);
                            updatesCount = updates;
                            paintTabs();
                            // nao troca a tela de quem esta no meio de algo:
                            // busca/pagina aberta continuam com o que tem,
                            // a proxima busca ja usa o catalogo novo
                            if (detailEntry == null && query.trim().isEmpty()
                                    && listPageTitle == null) {
                                refreshCurrent();
                            }
                            setStatus(store.apps.size() + " apps no catálogo"
                                    + (updatesCount > 0 ? " \u2022 " + updatesCount + " atualização(ões)" : ""), -2);
                        }
                    });
                } catch (final Throwable ex) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            syncing = false;
                            String msg = ex.getMessage() != null
                                    ? ex.getMessage() : ex.getClass().getSimpleName();
                            setStatus("Falha ao sincronizar: " + msg, -2);
                            if (statusRetry != null) statusRetry.setVisibility(View.VISIBLE);
                            if (detailEntry == null && query.trim().isEmpty()) {
                                refreshCurrent();
                            }
                        }
                    });
                }
            }
        });
    }

    // ---------------- instaladores (0.9.0) ----------------
    private Runnable installFinishedCallback;
    private AppEntry pendingDownloadEntry;
    private ProgressBar pendingDownloadProgress;
    private TextView pendingDownloadLabel;
    private String bannerDismissedVersion = "";

    private void beginInstallUi(ProgressBar progress, TextView label, String message) {
        installing = true;
        downloadCancel = new java.util.concurrent.atomic.AtomicBoolean(false);
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        label.setText(message);
        if (detailCancelButton != null
                && detailCancelButton.getParent() != null) {
            detailCancelButton.setVisibility(View.VISIBLE);
        }
    }

    private void endInstallUi(ProgressBar progress, TextView label) {
        installing = false;
        progress.setVisibility(View.GONE);
        label.setText("");
        if (detailCancelButton != null) {
            detailCancelButton.setVisibility(View.GONE);
        }
        Runnable done = installFinishedCallback;
        installFinishedCallback = null;
        if (done != null) done.run();
    }

    private Store.Progress progressReporter(final ProgressBar progress,
                                            final TextView label) {
        return new Store.Progress() {
            @Override public void onStatus(final String message, final int percent) {
                main.post(new Runnable() {
                    @Override public void run() {
                        label.setText(message);
                        if (percent >= 0) {
                            progress.setIndeterminate(false);
                            progress.setProgress(percent);
                        }
                    }
                });
            }
        };
    }

    /** Estado honesto de cada instalador neste aparelho. */
    private Installers.State[] installerStates() {
        return Installers.states(
                ShizukuInstaller.isAvailable(),
                ShizukuInstaller.hasPermission(),
                installerxPackage() != null,
                store == null ? "desconhecido" : store.rootState());
    }

    private String installerxPackage() {
        for (String pkg : Installers.INSTALLERX_PACKAGES) {
            try {
                getPackageManager().getPackageInfo(pkg, 0);
                return pkg;
            } catch (Exception ignored) { }
        }
        return null;
    }

    /** Cartao de um instalador na central dos Ajustes. */
    private View installerCard(final Installers.State state, boolean inSettings) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bgd = new GradientDrawable();
        bgd.setCornerRadius(dp(14));
        bgd.setColor(SURFACE);
        bgd.setStroke(1, BORDER);
        card.setBackground(bgd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, dp(4));
        card.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(Installers.label(state.method), 15, TEXT, true);
        name.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(name);
        boolean isDefault = state.method.equals(store.installMethod());
        TextView badge = text(isDefault ? "Padrão"
                        : state.available ? "Disponível" : "Indisponível",
                10, isDefault || state.available ? 0xFF0A2429 : Color.WHITE, true);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        GradientDrawable bb = new GradientDrawable();
        bb.setCornerRadius(dp(999));
        bb.setColor(isDefault ? YELLOW : state.available ? GREEN : 0xFF8A4B4B);
        badge.setBackground(bb);
        top.addView(badge);
        card.addView(top);
        card.addView(text(Installers.description(state.method), 12, MUTED, false));
        card.addView(text(state.detail, 12,
                state.available ? GREEN_DARK : WARN, false));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        if (!isDefault) {
            Button use = secondaryButton("Usar como padrão");
            use.setEnabled(state.available);
            use.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    store.setInstallMethod(state.method);
                    toast(Installers.label(state.method) + " é o instalador padrão");
                    if (inSettings) showSettings();
                }
            });
            actions.addView(use);
        }
        if (Installers.INSTALLERX.equals(state.method) && !state.available) {
            Button find = secondaryButton("Procurar na loja");
            find.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    detailEntry = null;
                    listPageTitle = null;
                    currentTab = "home";
                    paintTabs();
                    if (searchField != null) {
                        searchField.setText("InstallerX");
                        searchField.setSelection(10);
                    }
                    query = "InstallerX";
                    runSearch(query);
                }
            });
            actions.addView(find);
        }
        if (Installers.ROOT.equals(state.method) && !state.available) {
            Button test = secondaryButton(rootChecking ? "Testando…" : "Testar root");
            test.setEnabled(!rootChecking);
            test.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    detectRootAsync(new Runnable() {
                        @Override public void run() {
                            toast("sim".equals(store.rootState())
                                    ? "Root disponível neste aparelho"
                                    : "Sem root funcionando neste aparelho");
                            if (inSettings) showSettings();
                        }
                    });
                }
            });
            actions.addView(test);
        }
        if (actions.getChildCount() > 0) card.addView(actions);
        return card;
    }

    /** Seletor "Outros instaladores" da pagina do app. */
    private void showInstallerPicker(final AppEntry e, final ProgressBar progress,
                                     final TextView progressLabel) {
        final Installers.State[] states = installerStates();
        String[] items = new String[states.length];
        for (int i = 0; i < states.length; i++) {
            items[i] = Installers.label(states[i].method)
                    + (states[i].method.equals(store.installMethod()) ? " (padrão)" : "")
                    + "\n" + states[i].detail;
        }
        dialog()
                .setTitle("Instalar " + e.displayName() + " com…")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        Installers.State state = states[which];
                        if (state.available) {
                            installWithMethod(e, state.method, progress, progressLabel);
                        } else if (Installers.ROOT.equals(state.method)
                                && "desconhecido".equals(store.rootState())) {
                            toast("Testando root neste aparelho…");
                            detectRootAsync(new Runnable() {
                                @Override public void run() {
                                    if ("sim".equals(store.rootState())) {
                                        installWithMethod(e, Installers.ROOT,
                                                progress, progressLabel);
                                    } else {
                                        showInstallerUnavailable(e, state,
                                                progress, progressLabel);
                                    }
                                }
                            });
                        } else {
                            showInstallerUnavailable(e, state, progress, progressLabel);
                        }
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showInstallerUnavailable(final AppEntry e, Installers.State state,
                                          final ProgressBar progress,
                                          final TextView progressLabel) {
        AlertDialog.Builder b = dialog()
                .setTitle(Installers.label(state.method) + " indisponível")
                .setMessage(state.detail + "\n\n"
                        + Installers.description(state.method))
                .setPositiveButton("Escolher outro instalador",
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                showInstallerPicker(e, progress, progressLabel);
                            }
                        })
                .setNegativeButton("Fechar", null);
        if (Installers.INSTALLERX.equals(state.method)) {
            b.setNeutralButton("Buscar no GitHub", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) {
                    showGithubSearch("InstallerX Revived");
                }
            });
        }
        b.show();
    }

    /** Falha de instalacao oferece outro metodo, sem beco sem saida. */
    private void showInstallFailure(final AppEntry e, String title, String message,
                                    final ProgressBar progress,
                                    final TextView progressLabel) {
        dialog()
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Escolher outro instalador",
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                showInstallerPicker(e, progress, progressLabel);
                            }
                        })
                .setNegativeButton("Fechar", null)
                .show();
    }

    /** Testa root (su) em segundo plano, com limite de tempo. */
    private void detectRootAsync(final Runnable done) {
        if (rootChecking) return;
        rootChecking = true;
        bg.execute(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                Process proc = null;
                try {
                    proc = new ProcessBuilder("su", "-c", "id")
                            .redirectErrorStream(true).start();
                    boolean finished = proc.waitFor(6,
                            java.util.concurrent.TimeUnit.SECONDS);
                    if (!finished) {
                        proc.destroy();
                    } else if (proc.exitValue() == 0) {
                        java.io.ByteArrayOutputStream bos =
                                new java.io.ByteArrayOutputStream();
                        java.io.InputStream in = proc.getInputStream();
                        byte[] buf = new byte[1024];
                        int n;
                        while ((n = in.read(buf)) >= 0) bos.write(buf, 0, n);
                        ok = bos.toString("UTF-8").contains("uid=0");
                    }
                } catch (Throwable ignored) {
                    ok = false;
                } finally {
                    if (proc != null) try { proc.destroy(); } catch (Throwable ignored) { }
                }
                final boolean result = ok;
                main.post(new Runnable() {
                    @Override public void run() {
                        rootChecking = false;
                        if (store != null) store.setRootState(result ? "sim" : "nao");
                        if (done != null) done.run();
                    }
                });
            }
        });
    }

    /** Instala pelo metodo escolhido (padrao ou desta vez). */
    private void installWithMethod(final AppEntry e, final String method,
                                   final ProgressBar progress,
                                   final TextView progressLabel) {
        if (installing) return;
        if (Installers.SYSTEM.equals(method)) {
            installFlowSystem(e, progress, progressLabel);
        } else if (Installers.SHIZUKU.equals(method)) {
            installFlowShizuku(e, progress, progressLabel);
        } else if (Installers.SHARE.equals(method)) {
            downloadFileFlow(e, progress, progressLabel, true);
        } else {
            installFlowExternal(e, method, progress, progressLabel);
        }
    }

    private void installFlowShizuku(final AppEntry e, final ProgressBar progress,
                                    final TextView progressLabel) {
        if (!ShizukuInstaller.isAvailable()) {
            dialog()
                    .setTitle("Shizuku não está ativo")
                    .setMessage("Abra o Shizuku, inicie o serviço e tente de novo. "
                            + "Ou instale desta vez com outro instalador.")
                    .setPositiveButton("Escolher outro instalador",
                            new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int w) {
                                    showInstallerPicker(e, progress, progressLabel);
                                }
                            })
                    .setNegativeButton("Entendi", null)
                    .show();
            return;
        }
        beginInstallUi(progress, progressLabel, "Pedindo autorização ao Shizuku…");
        ShizukuInstaller.requestPermission(new ShizukuInstaller.PermissionCallback() {
            @Override public void onResult(final boolean granted) {
                main.post(new Runnable() {
                    @Override public void run() {
                        if (!granted) {
                            endInstallUi(progress, progressLabel);
                            toast("Permissão negada no Shizuku");
                            return;
                        }
                        downloadAndInstall(e, progress, progressLabel);
                    }
                });
            }
        });
    }

    /** Instalador do celular (caminho normal do Android). */
    private void installFlowSystem(final AppEntry e, final ProgressBar progress,
                                   final TextView progressLabel) {
        if (!canInstallPackages()) {
            showInstallPermissionDialog(e, progress, progressLabel);
            return;
        }
        beginInstallUi(progress, progressLabel, "Preparando download…");
        final java.util.concurrent.atomic.AtomicBoolean cancel = downloadCancel;
        bg.execute(new Runnable() {
            @Override public void run() {
                try {
                    final File apk = store.downloadApk(e,
                            progressReporter(progress, progressLabel), cancel);
                    main.post(new Runnable() {
                        @Override public void run() {
                            endInstallUi(progress, progressLabel);
                            openSystemInstaller(e, apk, progress, progressLabel);
                        }
                    });
                } catch (final Exception ex) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            endInstallUi(progress, progressLabel);
                            if (!isCancel(ex)) {
                                showInstallFailure(e, "Falha no download",
                                        String.valueOf(ex.getMessage()),
                                        progress, progressLabel);
                            } else {
                                toast("Download cancelado");
                            }
                        }
                    });
                }
            }
        });
    }

    private boolean canInstallPackages() {
        return Build.VERSION.SDK_INT < 26
                || getPackageManager().canRequestPackageInstalls();
    }

    private void showInstallPermissionDialog(final AppEntry e,
                                             final ProgressBar progress,
                                             final TextView progressLabel) {
        dialog()
                .setTitle("Permissão para instalar")
                .setMessage("Para usar o instalador do celular ou a sessão do "
                        + "Android, o sistema pede que você autorize a "
                        + APP_NAME + " a instalar apps. Toque em “Abrir "
                        + "configurações”, ative a permissão e volte. "
                        + "Pelo Shizuku essa permissão não é necessária.")
                .setPositiveButton("Abrir configurações",
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                try {
                                    Intent intent = new Intent(
                                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:" + getPackageName()));
                                    startActivity(intent);
                                } catch (Exception ex) {
                                    toast("Não foi possível abrir as configurações");
                                }
                            }
                        })
                .setNeutralButton("Outro instalador",
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                showInstallerPicker(e, progress, progressLabel);
                            }
                        })
                .setNegativeButton("Agora não", null)
                .show();
    }

    private boolean isCancel(Exception ex) {
        return ex.getMessage() != null && ex.getMessage().contains("cancelado");
    }

    private void openSystemInstaller(final AppEntry e, File apk,
                                     final ProgressBar progress,
                                     final TextView progressLabel) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(ApkProvider.uriFor(apk.getName()),
                    "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
            toast("Abrindo o instalador do celular…");
        } catch (Exception ex) {
            showInstallFailure(e, "Instalador do celular não abriu",
                    "O Android não abriu o instalador: "
                            + ex.getClass().getSimpleName()
                            + (ex.getMessage() != null ? " — " + ex.getMessage() : "")
                            + "\n\nSe o aparelho tem trava de FRP ativa, esse "
                            + "caminho pode ser recusado pelo sistema. "
                            + "Tente pelo Shizuku.",
                    progress, progressLabel);
        }
    }

    /** InstallerX, root e sessao do Android: baixa e entrega/instala. */
    private void installFlowExternal(final AppEntry e, final String method,
                                     final ProgressBar progress,
                                     final TextView progressLabel) {
        if (Installers.INSTALLERX.equals(method) && installerxPackage() == null) {
            showInstallerUnavailable(e,
                    Installers.stateFor(installerStates(), method),
                    progress, progressLabel);
            return;
        }
        if (Installers.SESSION.equals(method) && !canInstallPackages()) {
            showInstallPermissionDialog(e, progress, progressLabel);
            return;
        }
        if (Installers.ROOT.equals(method)
                && !"sim".equals(store.rootState())) {
            if ("desconhecido".equals(store.rootState())) {
                toast("Testando root neste aparelho…");
                detectRootAsync(new Runnable() {
                    @Override public void run() {
                        if ("sim".equals(store.rootState())) {
                            installFlowExternal(e, method, progress, progressLabel);
                        } else {
                            showInstallerUnavailable(e,
                                    Installers.stateFor(installerStates(), method),
                                    progress, progressLabel);
                        }
                    }
                });
            } else {
                showInstallerUnavailable(e,
                        Installers.stateFor(installerStates(), method),
                        progress, progressLabel);
            }
            return;
        }
        beginInstallUi(progress, progressLabel, "Preparando download…");
        final java.util.concurrent.atomic.AtomicBoolean cancel = downloadCancel;
        bg.execute(new Runnable() {
            @Override public void run() {
                try {
                    final File apk = store.downloadApk(e,
                            progressReporter(progress, progressLabel), cancel);
                    if (Installers.ROOT.equals(method)) {
                        main.post(new Runnable() {
                            @Override public void run() {
                                progress.setIndeterminate(true);
                                progressLabel.setText("Instalando como root…");
                            }
                        });
                        final String error = installWithRoot(apk);
                        main.post(new Runnable() {
                            @Override public void run() {
                                endInstallUi(progress, progressLabel);
                                refreshInstalledAsync(true);
                                if (error == null) {
                                    recordInstalled(e);
                                    toast(e.displayName() + " instalado (root)");
                                    if (detailEntry == e) openDetailSafe(e);
                                } else {
                                    showInstallFailure(e, "Root não instalou",
                                            error, progress, progressLabel);
                                }
                            }
                        });
                        return;
                    }
                    main.post(new Runnable() {
                        @Override public void run() {
                            endInstallUi(progress, progressLabel);
                            if (Installers.INSTALLERX.equals(method)) {
                                openInstallerX(e, apk, progress, progressLabel);
                            } else if (Installers.SESSION.equals(method)) {
                                startSessionInstall(e, apk, progress, progressLabel);
                            }
                        }
                    });
                } catch (final Exception ex) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            endInstallUi(progress, progressLabel);
                            if (!isCancel(ex)) {
                                showInstallFailure(e, "Falha no download",
                                        String.valueOf(ex.getMessage()),
                                        progress, progressLabel);
                            } else {
                                toast("Download cancelado");
                            }
                        }
                    });
                }
            }
        });
    }

    private void recordInstalled(AppEntry e) {
        recommender.record(e, 5.0);
        saveRecommenderAsync();
    }

    private void openInstallerX(final AppEntry e, File apk,
                                final ProgressBar progress,
                                final TextView progressLabel) {
        try {
            String pkg = installerxPackage();
            if (pkg == null) throw new IllegalStateException(
                    "InstallerX Revived não está instalado");
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(ApkProvider.uriFor(apk.getName()),
                    "application/vnd.android.package-archive");
            intent.setPackage(pkg);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
            toast("Enviando para o InstallerX Revived…");
        } catch (Exception ex) {
            showInstallFailure(e, "InstallerX não abriu",
                    String.valueOf(ex.getMessage()), progress, progressLabel);
        }
    }

    /** Bloqueante (segundo plano): pm install como root. */
    private String installWithRoot(File apk) {
        Process proc = null;
        try {
            String path = apk.getAbsolutePath().replace("'", "'\\''");
            proc = new ProcessBuilder("su", "-c",
                    "pm install -r -t '" + path + "'")
                    .redirectErrorStream(true).start();
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            java.io.InputStream in = proc.getInputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) >= 0) bos.write(buf, 0, n);
            int exit = proc.waitFor();
            String out = bos.toString("UTF-8").trim();
            if (exit == 0 && out.contains("Success")) return null;
            return out.isEmpty() ? "pm install (root) falhou, código " + exit : out;
        } catch (Throwable t) {
            return "Erro no root: " + t.getClass().getSimpleName()
                    + (t.getMessage() != null ? " " + t.getMessage() : "");
        } finally {
            if (proc != null) try { proc.destroy(); } catch (Throwable ignored) { }
        }
    }

    /** Sessao do PackageInstaller, com confirmacao do Android. */
    private void startSessionInstall(final AppEntry e, final File apk,
                                     final ProgressBar progress,
                                     final TextView progressLabel) {
        bg.execute(new Runnable() {
            @Override public void run() {
                android.content.pm.PackageInstaller.Session session = null;
                try {
                    android.content.pm.PackageInstaller installer =
                            getPackageManager().getPackageInstaller();
                    android.content.pm.PackageInstaller.SessionParams params =
                            new android.content.pm.PackageInstaller.SessionParams(
                                    android.content.pm.PackageInstaller.SessionParams
                                            .MODE_FULL_INSTALL);
                    params.setAppPackageName(e.packageName);
                    int sessionId = installer.createSession(params);
                    session = installer.openSession(sessionId);
                    try (java.io.OutputStream out = session.openWrite(
                            "droidlivre", 0, apk.length());
                         java.io.InputStream in = new java.io.BufferedInputStream(
                                 new java.io.FileInputStream(apk))) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
                        session.fsync(out);
                    }
                    Intent intent = new Intent(MainActivity.this,
                            SessionInstallReceiver.class);
                    intent.setAction(SessionInstallReceiver.ACTION);
                    android.app.PendingIntent pending = android.app.PendingIntent
                            .getBroadcast(MainActivity.this, sessionId, intent,
                                    android.app.PendingIntent.FLAG_UPDATE_CURRENT
                                            | android.app.PendingIntent.FLAG_IMMUTABLE);
                    session.commit(pending.getIntentSender());
                    main.post(new Runnable() {
                        @Override public void run() {
                            toast("Sessão criada: confirme a instalação na tela do Android");
                        }
                    });
                } catch (final Exception ex) {
                    if (session != null) try { session.abandon(); }
                    catch (Throwable ignored) { }
                    main.post(new Runnable() {
                        @Override public void run() {
                            showInstallFailure(e, "Sessão do Android falhou",
                                    String.valueOf(ex.getMessage()),
                                    progress, progressLabel);
                        }
                    });
                } finally {
                    if (session != null) try { session.close(); }
                    catch (Throwable ignored) { }
                }
            }
        });
    }

    private void downloadAndInstall(final AppEntry e, final ProgressBar progress,
                                    final TextView progressLabel) {
        final java.util.concurrent.atomic.AtomicBoolean cancel = downloadCancel;
        bg.execute(new Runnable() {
            @Override public void run() {
                try {
                    File apk = store.downloadApk(e,
                            progressReporter(progress, progressLabel), cancel);
                    main.post(new Runnable() {
                        @Override public void run() {
                            progress.setIndeterminate(true);
                            progressLabel.setText("Instalando pelo Shizuku…");
                            if (detailCancelButton != null) {
                                detailCancelButton.setVisibility(View.GONE);
                            }
                        }
                    });
                    final String error = ShizukuInstaller.install(apk);
                    main.post(new Runnable() {
                        @Override public void run() {
                            endInstallUi(progress, progressLabel);
                            refreshInstalledAsync(true);
                            if (error == null) {
                                recordInstalled(e);
                                toast(e.displayName() + " instalado");
                                if (detailEntry == e) openDetailSafe(e);
                            } else {
                                showInstallFailure(e, "Não foi possível instalar",
                                        error, progress, progressLabel);
                            }
                        }
                    });
                } catch (final Exception ex) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            endInstallUi(progress, progressLabel);
                            if (!isCancel(ex)) {
                                showInstallFailure(e, "Falha no download",
                                        String.valueOf(ex.getMessage()),
                                        progress, progressLabel);
                            } else {
                                toast("Download cancelado");
                            }
                        }
                    });
                }
            }
        });
    }

    // ---------------- baixar arquivo do app (0.9.0) ----------------
    private void downloadFileFlow(final AppEntry e, final ProgressBar progress,
                                  final TextView progressLabel) {
        downloadFileFlow(e, progress, progressLabel, false);
    }

    private void downloadFileFlow(final AppEntry e, final ProgressBar progress,
                                  final TextView progressLabel,
                                  final boolean shareAfter) {
        if (installing) return;
        if (Build.VERSION.SDK_INT < 29
                && checkSelfPermission(android.Manifest.permission
                        .WRITE_EXTERNAL_STORAGE)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingDownloadEntry = e;
            pendingDownloadProgress = progress;
            pendingDownloadLabel = progressLabel;
            requestPermissions(new String[]{
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 42);
            toast("Autorize o armazenamento para salvar em Downloads");
            return;
        }
        beginInstallUi(progress, progressLabel,
                "Baixando o arquivo de " + e.displayName() + "…");
        final java.util.concurrent.atomic.AtomicBoolean cancel = downloadCancel;
        bg.execute(new Runnable() {
            @Override public void run() {
                try {
                    final Store.SavedApk saved = store.saveApkToDownloads(e,
                            progressReporter(progress, progressLabel), cancel);
                    main.post(new Runnable() {
                        @Override public void run() {
                            endInstallUi(progress, progressLabel);
                            if (shareAfter) {
                                shareSavedApk(saved);
                            } else {
                                showSavedApkDialog(e, saved);
                            }
                        }
                    });
                } catch (final Exception ex) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            endInstallUi(progress, progressLabel);
                            if (!isCancel(ex)) {
                                showInstallFailure(e, "Não deu para baixar o arquivo",
                                        String.valueOf(ex.getMessage()),
                                        progress, progressLabel);
                            } else {
                                toast("Download cancelado");
                            }
                        }
                    });
                }
            }
        });
    }

    @Override public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 42 && pendingDownloadEntry != null) {
            AppEntry e = pendingDownloadEntry;
            ProgressBar progress = pendingDownloadProgress;
            TextView label = pendingDownloadLabel;
            pendingDownloadEntry = null;
            if (grantResults.length > 0 && grantResults[0]
                    == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                downloadFileFlow(e, progress, label);
            } else {
                toast("Sem permissão de armazenamento, não dá para salvar em Downloads");
            }
        }
    }

    private void showSavedApkDialog(AppEntry e, final Store.SavedApk saved) {
        dialog()
                .setTitle("Arquivo baixado")
                .setMessage(e.displayName() + " salvo em " + saved.displayPath
                        + ".\nNada foi instalado.")
                .setPositiveButton("Abrir arquivo", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        openSavedApk(saved);
                    }
                })
                .setNeutralButton("Compartilhar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        shareSavedApk(saved);
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void openSavedApk(Store.SavedApk saved) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(saved.uri,
                    "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception ex) {
            toast("Não foi possível abrir o arquivo: " + ex.getMessage());
        }
    }

    private void shareSavedApk(Store.SavedApk saved) {
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/vnd.android.package-archive");
            intent.putExtra(Intent.EXTRA_STREAM, saved.uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent,
                    "Enviar " + saved.fileName + " para…"));
        } catch (Exception ex) {
            toast("Não foi possível compartilhar: " + ex.getMessage());
        }
    }

    // ---------------- auto-atualizacao da loja (0.9.0) ----------------
    private void paintSelfUpdateBanner() {
        if (updateBanner == null) return;
        updateBanner.removeAllViews();
        if (selfUpdateRelease == null
                || !SelfUpdate.isNewer(selfUpdateRelease.version, APP_VERSION)
                || !selfUpdateRelease.hasApk()
                || selfUpdateRelease.version.equals(bannerDismissedVersion)) {
            updateBanner.setVisibility(View.GONE);
            return;
        }
        TextView msg = text("DroidLivre " + selfUpdateRelease.version
                + " disponível no GitHub", 13, TEXT, true);
        msg.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        updateBanner.addView(msg);
        Button update = primaryButton("Atualizar");
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
        ulp.setMargins(dp(8), 0, 0, 0);
        update.setLayoutParams(ulp);
        update.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startSelfUpdate(); }
        });
        updateBanner.addView(update);
        Button later = secondaryButton("Depois");
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
        llp.setMargins(dp(6), 0, 0, 0);
        later.setLayoutParams(llp);
        later.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                bannerDismissedVersion = selfUpdateRelease.version;
                paintSelfUpdateBanner();
            }
        });
        updateBanner.addView(later);
        updateBanner.setVisibility(View.VISIBLE);
    }

    private void checkSelfUpdate(final boolean manual) {
        if (store == null || selfUpdateChecking) return;
        if (!manual) {
            if (!store.selfUpdateCheckEnabled()) return;
            long last = store.selfUpdateLastCheck();
            if (System.currentTimeMillis() - last < 24L * 60 * 60 * 1000) return;
        }
        selfUpdateChecking = true;
        if (manual) toast("Verificando atualização da DroidLivre no GitHub…");
        bg.execute(new Runnable() {
            @Override public void run() {
                SelfUpdate.Release found = null;
                String error = null;
                try {
                    found = GithubSource.fetchSelfUpdate();
                } catch (Exception ex) {
                    error = ex.getMessage();
                }
                final SelfUpdate.Release release = found;
                final String failure = error;
                main.post(new Runnable() {
                    @Override public void run() {
                        selfUpdateChecking = false;
                        store.setSelfUpdateLastCheck(System.currentTimeMillis());
                        if (failure != null) {
                            if (manual) {
                                dialog()
                                        .setTitle("Não deu para verificar")
                                        .setMessage(failure)
                                        .setPositiveButton("Fechar", null)
                                        .show();
                            }
                            if ("settings".equals(currentTab) && detailEntry == null) {
                                showSettings();
                            }
                            return;
                        }
                        selfUpdateRelease = release;
                        paintSelfUpdateBanner();
                        boolean newer = release != null
                                && SelfUpdate.isNewer(release.version, APP_VERSION)
                                && release.hasApk();
                        if ("settings".equals(currentTab) && detailEntry == null) {
                            showSettings();
                        }
                        if (newer) {
                            if (store.selfUpdateAutoEnabled() && !installing) {
                                toast("Nova versão " + release.version
                                        + ": atualizando automaticamente…");
                                startSelfUpdate();
                            } else if (manual) {
                                toast("DroidLivre " + release.version + " disponível");
                            }
                        } else if (manual) {
                            toast("Você já está na versão mais recente ("
                                    + APP_VERSION + ")");
                        }
                    }
                });
            }
        });
    }

    /** Baixa a release nova e instala pelo metodo escolhido. */
    private void startSelfUpdate() {
        if (installing) {
            toast("Aguarde o download/instalação atual terminar");
            return;
        }
        if (selfUpdateRelease == null || !selfUpdateRelease.hasApk()
                || !SelfUpdate.isNewer(selfUpdateRelease.version, APP_VERSION)) {
            checkSelfUpdate(true);
            return;
        }
        final AppEntry entry = SelfUpdate.toAppEntry(selfUpdateRelease);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(8));
        final TextView label = text("Baixando DroidLivre "
                + selfUpdateRelease.version + " do GitHub…", 13, TEXT, false);
        form.addView(label);
        final ProgressBar progress = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        form.addView(progress);
        String notes = AppEntry.stripHtml(selfUpdateRelease.notes);
        if (notes.length() > 500) notes = notes.substring(0, 500) + "…";
        if (!notes.trim().isEmpty()) {
            TextView notesView = text(notes, 12, MUTED, false);
            notesView.setPadding(0, dp(10), 0, 0);
            form.addView(notesView);
        }
        final AlertDialog dialog = dialog()
                .setTitle("Atualizando a DroidLivre")
                .setView(form)
                .setNegativeButton("Cancelar download",
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                downloadCancel.set(true);
                            }
                        })
                .create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        installFinishedCallback = new Runnable() {
            @Override public void run() {
                try { dialog.dismiss(); } catch (Throwable ignored) { }
            }
        };
        // compartilhar nao serve para se atualizar: cai para o Shizuku
        String method = store.installMethod();
        if (Installers.SHARE.equals(method)) method = Installers.SHIZUKU;
        installWithMethod(entry, method, progress, label);
        if (!installing) {
            // metodo indisponivel abriu outro dialogo: fecha o progresso
            installFinishedCallback = null;
            try { dialog.dismiss(); } catch (Throwable ignored) { }
        }
    }

    // ---------------- instalados ----------------
    private void refreshInstalledAsync(final boolean force) {
        long now = System.currentTimeMillis();
        if (refreshingInstalled) return;
        if (!force && now - lastInstalledRefresh < 5000) return;
        refreshingInstalled = true;
        bg.execute(new Runnable() {
            @Override public void run() {
                Map<String, Long> versions = new HashMap<>();
                try {
                    PackageManager pm = getPackageManager();
                    List<PackageInfo> pkgs = pm.getInstalledPackages(0);
                    for (PackageInfo pi : pkgs) {
                        long code = Build.VERSION.SDK_INT >= 28
                                ? pi.getLongVersionCode() : pi.versionCode;
                        versions.put(pi.packageName, code);
                    }
                } catch (Throwable ignored) { }
                final boolean changed = !versions.equals(installedVersions);
                installedVersions = versions;
                if (store != null && !store.apps.isEmpty()) {
                    recommender.seedInstalled(store.apps, versions.keySet());
                    store.saveRecommender(recommender); // ja estamos em segundo plano
                }
                final int updates = store == null ? 0 : computeUpdates().size();
                lastInstalledRefresh = System.currentTimeMillis();
                refreshingInstalled = false;
                main.post(new Runnable() {
                    @Override public void run() {
                        if (changed) installedStamp++;
                        updatesCount = updates;
                        paintTabs();
                        if (changed && detailEntry == null && adapter != null
                                && listPageTitle == null) {
                            adapter.notifyDataSetChanged();
                        }
                    }
                });
            }
        });
    }

    // ---------------- lista estilo catalogo ----------------
    private class AppAdapter extends BaseAdapter {
        @Override public int getCount() {
            return Math.min(displayedCount, filtered.size());
        }
        @Override public Object getItem(int pos) { return filtered.get(pos); }
        @Override public long getItemId(int pos) { return pos; }

        @Override public View getView(int pos, View convert, ViewGroup parent) {
            Row row;
            if (convert == null) {
                row = new Row();
                LinearLayout layout = new LinearLayout(MainActivity.this);
                layout.setOrientation(LinearLayout.HORIZONTAL);
                layout.setGravity(Gravity.CENTER_VERTICAL);
                layout.setPadding(dp(12), dp(10), dp(12), dp(10));
                GradientDrawable card = new GradientDrawable();
                card.setCornerRadius(dp(14));
                card.setColor(SURFACE);
                card.setStroke(1, BORDER);
                layout.setBackground(card);
                AbsListView.LayoutParams lp = new AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                layout.setLayoutParams(lp);

                row.icon = new ImageView(MainActivity.this);
                row.icon.setLayoutParams(new LinearLayout.LayoutParams(dp(54), dp(54)));
                row.icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                layout.addView(row.icon);

                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(12), 0, dp(8), 0);
                texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.name = text("", 15, TEXT, true);
                row.name.setSingleLine(true);
                row.summary = text("", 12, MUTED, false);
                row.summary.setMaxLines(2);
                row.meta = text("", 11, MUTED, false);
                texts.addView(row.name);
                texts.addView(row.summary);
                texts.addView(row.meta);
                layout.addView(texts);

                row.badge = text("", 11, Color.WHITE, true);
                row.badge.setPadding(dp(8), dp(4), dp(8), dp(4));
                layout.addView(row.badge);

                LinearLayout wrapper = new LinearLayout(MainActivity.this);
                wrapper.setOrientation(LinearLayout.VERTICAL);
                wrapper.setPadding(0, dp(4), 0, dp(4));
                wrapper.addView(layout);
                wrapper.setTag(row);
                convert = wrapper;
            } else {
                row = (Row) convert.getTag();
            }
            AppEntry e = filtered.get(pos);
            row.name.setText(e.displayName());
            row.summary.setText(e.summary.isEmpty() ? e.packageName : e.summary);
            row.meta.setText("v" + e.versionName + " • " + AppEntry.formatSize(e.size)
                    + " • " + e.repoName);
            icons.load(e, row.icon);
            Long installed = installedVersions.get(e.packageName);
            if (installed != null && e.isUpdateFor(installed)) {
                row.badge.setText("Atualizar");
                row.badge.setTextColor(0xFF0A2429);
                row.badge.setBackground(badgeBg(YELLOW));
                row.badge.setVisibility(View.VISIBLE);
            } else if (installed != null) {
                row.badge.setText("Instalado");
                row.badge.setTextColor(0xFF0A2429);
                row.badge.setBackground(badgeBg(GREEN));
                row.badge.setVisibility(View.VISIBLE);
            } else {
                row.badge.setVisibility(View.GONE);
            }
            return convert;
        }

        private GradientDrawable badgeYellow;
        private GradientDrawable badgeGreen;

        private GradientDrawable badgeBg(int color) {
            if (color == YELLOW) {
                if (badgeYellow == null) badgeYellow = makeBadge(YELLOW);
                return badgeYellow;
            }
            if (badgeGreen == null) badgeGreen = makeBadge(GREEN);
            return badgeGreen;
        }

        private GradientDrawable makeBadge(int color) {
            GradientDrawable d = new GradientDrawable();
            d.setCornerRadius(dp(999));
            d.setColor(color);
            return d;
        }

        private class Row {
            ImageView icon;
            TextView name, summary, meta, badge;
        }
    }

    // ---------------- utilidades de UI ----------------
    private TextView text(String value, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private TextView sectionTitle(String value) {
        TextView t = text(value, 16, TEXT, true);
        t.setPadding(0, dp(20), 0, dp(8));
        return t;
    }

    private Button primaryButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(Color.WHITE);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(12));
        d.setColor(ACCENT);
        if (darkTheme) d.setStroke(dp(1), SECONDARY_BORDER);
        b.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        lp.setMargins(0, dp(10), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    private Button secondaryButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(SECONDARY_TEXT);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(12));
        d.setColor(SECONDARY_BG);
        d.setStroke(dp(2), SECONDARY_BORDER);
        b.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        lp.setMargins(0, dp(6), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    /** Interruptor com estado visivel nos dois temas. */
    private void styleSwitch(Switch sw) {
        android.content.res.ColorStateList thumb = new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{Color.WHITE, darkTheme ? 0xFFD7E8EA : 0xFFFFFFFF});
        android.content.res.ColorStateList track = new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{SWITCH_ON, SWITCH_OFF});
        sw.setThumbTintList(thumb);
        sw.setTrackTintList(track);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
