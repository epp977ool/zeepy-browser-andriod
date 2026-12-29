// Zeepy Browser for Android, by Zeepy
package io.github.epp977ool.zeepy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.ContentBlocking;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebRequestError;
import org.mozilla.geckoview.WebResponse;

/** The browser window. */
public final class Main extends Activity implements GeckoSession.NavigationDelegate, GeckoSession.ProgressDelegate, GeckoSession.ContentDelegate, GeckoSession.PermissionDelegate {
    private static final int WALL = 1;
    /** There can only be one engine per app, so it outlives this window. */
    private static GeckoRuntime engine;

    final List<Tab> tabs = new ArrayList<>();
    Prefs prefs;
    Prompts prompts;
    Addons addons;
    Home home;
    private Saver saver;
    private Tab now;
    private LinearLayout root, bar, find, hints;
    private FrameLayout body;
    private GeckoView view;
    private EditText box, findBox;
    private TextView count, lock, findSays;
    private ScrollView hintBox, sheet;
    private ProgressBar progress;
    private boolean shown;
    private int nextAsk = 100;
    private final Map<Integer, Consumer<Intent>> asks = new HashMap<>();
    private final Map<Integer, Callback> perms = new HashMap<>();

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = new Prefs(this);
        if (engine == null) {
            engine = GeckoRuntime.create(getApplicationContext(), new GeckoRuntimeSettings.Builder()
                .extensionsWebAPIEnabled(true)
                .preferredColorScheme(scheme())
                .aboutConfigEnabled(false)
                .remoteDebuggingEnabled(false)
                .contentBlocking(new ContentBlocking.Settings.Builder()
                    .antiTracking(ContentBlocking.AntiTracking.DEFAULT)
                    .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
                    .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
                    .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT).build())
                .build());
        }
        prompts = new Prompts(this);
        saver = new Saver(this);
        layout();
        addons = new Addons(this, engine.getWebExtensionController());
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        restore();
        if (tabs.isEmpty()) open(false, true);
        paint();
        take(getIntent());
        if (now == null) select(tabs.get(tabs.size() - 1));
    }

    GeckoRuntime runtime() { return engine; }
    Tab tab() { return now; }
    Tab of(GeckoSession s) { for (Tab t : tabs) if (t.session == s) return t; return null; }

    // ---- The window ----

    private void layout() {
        root = Ui.column(this);
        root.setBackgroundColor(Ui.BAR);
        root.setFocusableInTouchMode(true); // so the address box does not open the keyboard by itself
        body = new FrameLayout(this);
        view = new GeckoView(this);
        view.setAutofillEnabled(true);
        body.addView(view, new FrameLayout.LayoutParams(-1, -1));
        home = new Home(this);
        body.addView(home, new FrameLayout.LayoutParams(-1, -1));
        hintBox = new ScrollView(this);
        hintBox.setBackgroundColor(Ui.BACK);
        hintBox.setFillViewport(true);
        hints = Ui.column(this);
        hints.setGravity(Gravity.BOTTOM);
        hints.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), Ui.dp(this, 8));
        hintBox.addView(hints);
        hintBox.setVisibility(View.GONE);
        body.addView(hintBox, new FrameLayout.LayoutParams(-1, -1));
        root.addView(body, Ui.size(-1, 0, 1));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setVisibility(View.INVISIBLE);
        root.addView(progress, Ui.size(-1, Ui.dp(this, 3), 0));
        findBar();

        bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 5), Ui.dp(this, 4), Ui.dp(this, 5));
        LinearLayout pill = Ui.row(this);
        pill.setBackground(Ui.round(this, Ui.CARD, 14));
        lock = Ui.text(this, "", 13, 0xffff8a7a);
        lock.setPadding(Ui.dp(this, 12), 0, 0, 0);
        pill.addView(lock);
        box = new EditText(this);
        box.setBackground(null);
        box.setSingleLine(true);
        box.setTextSize(16);
        box.setTextColor(Ui.TEXT);
        box.setHintTextColor(Ui.DIM);
        box.setHint("Search or type an address");
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        box.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        box.setSelectAllOnFocus(true);
        box.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
        box.setOnFocusChangeListener((v, on) -> {
            box.setText(on && now != null ? now.url : label());
            if (on) box.selectAll();
            hintBox.setVisibility(on ? View.VISIBLE : View.GONE);
            if (on) hint(""); else keys(false);
        });
        box.setOnEditorActionListener((v, id, e) -> {
            if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
            String s = box.getText().toString().trim();
            box.clearFocus();
            if (!s.isEmpty()) go(prefs.address(s));
            return true;
        });
        box.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { if (box.hasFocus()) hint(now != null && s.toString().equals(now.url) ? "" : s.toString()); }
        });
        pill.addView(box, Ui.size(0, Ui.dp(this, 46), 1));
        bar.addView(pill, Ui.size(0, -2, 1));
        bar.addView(Ui.icon(this, "+", "New tab", () -> { open(false, true); type(); }));
        count = Ui.icon(this, "1", "Open tabs", this::sheet);
        count.setTextSize(15);
        bar.addView(count);
        bar.addView(Ui.icon(this, "\u22ee", "Menu", this::menu));
        root.addView(bar, Ui.size(-1, -2, 0));

        root.setOnApplyWindowInsetsListener((v, in) -> {
            int l, t, r, b;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = now != null && now.full ? in.getInsets(WindowInsets.Type.ime()) : in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                l = i.left; t = i.top; r = i.right; b = i.bottom;
            } else {
                l = in.getSystemWindowInsetLeft(); t = in.getSystemWindowInsetTop(); r = in.getSystemWindowInsetRight(); b = in.getSystemWindowInsetBottom();
            }
            v.setPadding(l, t, r, b);
            return in.consumeSystemWindowInsets();
        });
        setContentView(root);
        getWindow().setStatusBarColor(Ui.BAR);
        getWindow().setNavigationBarColor(Ui.BAR);
    }

    void paint() {
        progress.setProgressTintList(ColorStateList.valueOf(prefs.accent()));
        count.setTextColor(prefs.accent());
    }

    private void keys(boolean on) {
        InputMethodManager m = getSystemService(InputMethodManager.class);
        if (on) m.showSoftInput(box, 0); else m.hideSoftInputFromWindow(box.getWindowToken(), 0);
    }

    void type() {
        box.requestFocus();
        box.postDelayed(() -> keys(true), 120);
    }

    private String label() { return now == null || now.home() ? "" : Prefs.host(now.url).isEmpty() ? now.url : Prefs.host(now.url); }

    /** Past pages that match, newest at the bottom beside the keyboard. */
    private void hint(String typed) {
        hints.removeAllViews();
        String q = typed.trim().toLowerCase(Locale.ROOT);
        if (now != null && now.secret && q.isEmpty()) return;
        List<Prefs.Link> hits = new ArrayList<>();
        for (Prefs.Link l : prefs.links("history")) {
            if (hits.size() == 6) break;
            if (q.isEmpty() || l.url.toLowerCase(Locale.ROOT).contains(q) || l.name.toLowerCase(Locale.ROOT).contains(q)) hits.add(l);
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Prefs.Link l = hits.get(i);
            row(hints, l.name, Prefs.host(l.url), () -> { box.clearFocus(); go(l.url); }, null);
        }
        String[] ai = prefs.ai();
        if (!q.isEmpty() && !ai[1].isEmpty()) row(hints, "Ask " + ai[0], typed, () -> { box.clearFocus(); askAi(typed.trim()); }, null);
        hintBox.post(() -> hintBox.fullScroll(View.FOCUS_DOWN));
    }

    private void row(LinearLayout into, String top, String under, Runnable go, Runnable shut) {
        LinearLayout l = Ui.row(this), words = Ui.column(this);
        int p = Ui.dp(this, 12);
        words.setPadding(p, p, p, p);
        words.addView(Ui.line(Ui.text(this, top == null || top.isEmpty() ? under : top, 16, Ui.TEXT)));
        if (under != null && !under.isEmpty()) words.addView(Ui.line(Ui.text(this, under, 13, Ui.DIM)));
        Ui.press(words, 0, 12);
        words.setOnClickListener(v -> go.run());
        l.addView(words, Ui.size(0, -2, 1));
        if (shut != null) l.addView(Ui.icon(this, "\u00d7", "Close " + top, shut));
        into.addView(l);
    }

    // ---- Tabs ----

    private Tab make(boolean secret) {
        Tab t = new Tab(secret);
        t.session.setNavigationDelegate(this);
        t.session.setProgressDelegate(this);
        t.session.setContentDelegate(this);
        t.session.setPermissionDelegate(this);
        t.session.setPromptDelegate(prompts);
        addons.attach(t);
        return t;
    }

    Tab open(boolean secret, boolean front) {
        Tab t = make(secret);
        tabs.add(now == null ? tabs.size() : tabs.indexOf(now) + 1, t);
        if (front) select(t); else show();
        return t;
    }

    void select(Tab t) {
        if (sheet != null) hideSheet();
        if (now != null && now != t) {
            if (now.full) now.session.exitFullScreen();
            engine.getWebExtensionController().setTabActive(now.session, false);
            if (now.session.isOpen()) now.session.setActive(false);
        }
        endFind();
        now = t;
        if (!t.home() && t.asleep) wake(t);
        show();
    }

    private void wake(Tab t) {
        t.asleep = false;
        t.loading = true;
        if (!t.session.isOpen()) t.session.open(engine);
        if (t.state != null) t.session.restoreState(t.state); else t.session.loadUri(t.url);
    }

    /** Puts what belongs to the current tab on screen. */
    void show() {
        if (now == null) return;
        boolean h = now.home();
        if (h) {
            if (view.getSession() != null) view.releaseSession();
            home.refresh(now);
        } else {
            if (view.getSession() != now.session) {
                if (view.getSession() != null) view.releaseSession();
                view.coverUntilFirstPaint(Ui.BACK);
                view.setSession(now.session);
            }
            if (now.session.isOpen()) {
                now.session.setActive(shown);
                engine.getWebExtensionController().setTabActive(now.session, true);
            }
        }
        view.setVisibility(h ? View.INVISIBLE : View.VISIBLE);
        home.setVisibility(h ? View.VISIBLE : View.GONE);
        home.move(h && shown);
        count.setText(String.valueOf(tabs.size()));
        if (!box.hasFocus()) box.setText(label());
        lock.setText(!h && !now.loading && !now.secure && now.url.startsWith("http:") ? "Not secure" : now.secret ? "Private" : "");
        lock.setTextColor(now.url.startsWith("http:") ? 0xffff8a7a : Ui.DIM);
        progress.setVisibility(!h && now.loading ? View.VISIBLE : View.INVISIBLE);
        if (now.secret) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    void load(Tab t, String url) {
        t.url = url;
        t.title = "";
        t.asleep = false;
        t.loading = true;
        if (!t.session.isOpen()) t.session.open(engine);
        if (t == now) show();
        t.session.loadUri(url);
    }

    void go(String url) {
        if (sheet != null) hideSheet();
        load(now, url);
    }

    void close(Tab t) {
        int i = tabs.indexOf(t);
        if (i < 0) return;
        tabs.remove(t);
        addons.forget(t);
        if (t == now) {
            if (view.getSession() == t.session) view.releaseSession();
            now = null;
            if (tabs.isEmpty()) open(false, true); else select(tabs.get(Math.max(0, i - 1)));
        }
        t.session.close();
        show();
    }

    private void sheet() {
        box.clearFocus();
        if (sheet != null) { hideSheet(); return; }
        sheet = new ScrollView(this);
        sheet.setBackgroundColor(Ui.BACK);
        fillSheet();
        body.addView(sheet, new FrameLayout.LayoutParams(-1, -1));
    }

    private void fillSheet() {
        LinearLayout col = Ui.column(this);
        int p = Ui.dp(this, 12);
        col.setPadding(p, p, p, p);
        LinearLayout top = Ui.row(this);
        top.addView(Ui.button(this, "New tab", prefs.accent(), 0xff1b1e25, () -> open(false, true)), Ui.size(0, -2, 1));
        View gap = new View(this);
        top.addView(gap, Ui.size(p, 1, 0));
        top.addView(Ui.button(this, "Private tab", Ui.CARD, Ui.TEXT, () -> open(true, true)), Ui.size(0, -2, 1));
        col.addView(top, Ui.wide(this, 0));
        for (Tab t : new ArrayList<>(tabs)) {
            LinearLayout card = Ui.column(this);
            card.setBackground(Ui.round(this, t == now ? 0xff343a47 : Ui.CARD, 12));
            row(card, t.name(), t.home() ? null : (t.secret ? "Private, " : "") + Prefs.host(t.url), () -> select(t), () -> { boolean last = tabs.size() == 1; close(t); if (!last && sheet == null) sheet(); else if (sheet != null) { sheet.removeAllViews(); fillSheet(); } });
            col.addView(card, Ui.wide(this, 8));
        }
        if (tabs.size() > 1) col.addView(Ui.button(this, "Close all", 0, Ui.DIM, () -> Ui.ask(this, "Close all " + tabs.size() + " tabs?", "Your history stays.", "Close all", () -> { for (Tab t : new ArrayList<>(tabs)) close(t); })), Ui.wide(this, 12));
        sheet.addView(col);
    }

    private void hideSheet() {
        body.removeView(sheet);
        sheet = null;
    }

    // ---- Menu ----

    private void menu() {
        box.clearFocus();
        List<String> what = new ArrayList<>();
        List<Runnable> run = new ArrayList<>();
        boolean page = now != null && !now.home();
        String slug = page ? Addons.slug(now.url) : null;
        if (slug != null) { what.add("Add this extension to Zeepy"); run.add(() -> addons.install(slug)); }
        if (page) {
            if (now.forward) { what.add("Forward"); run.add(() -> now.session.goForward()); }
            what.add(now.loading ? "Stop" : "Reload"); run.add(() -> { if (now.loading) now.session.stop(); else now.session.reload(); });
            what.add("Share"); run.add(() -> share(now.url));
            what.add("Find on page"); run.add(this::startFind);
            what.add("Add to shortcuts"); run.add(() -> home.edit(null, now.name(), now.url));
            what.add(now.desktop ? "Mobile site" : "Desktop site"); run.add(this::desktop);
        }
        what.add("Private tab"); run.add(() -> { open(true, true); type(); });
        if (!prefs.ai()[1].isEmpty()) { what.add("Ask " + prefs.ai()[0]); run.add(() -> askAi("")); }
        what.add("Extensions"); run.add(addons::list);
        what.add("History"); run.add(this::history);
        what.add("Downloads"); run.add(() -> { try { startActivity(new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)); } catch (RuntimeException e) { say("Open your Files app, then Downloads"); } });
        what.add("Settings"); run.add(this::settings);
        new AlertDialog.Builder(this).setItems(what.toArray(new String[0]), (d, i) -> run.get(i).run()).show();
    }

    private void desktop() {
        now.desktop = !now.desktop;
        now.session.getSettings().setUserAgentMode(now.desktop ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP : GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
        now.session.getSettings().setViewportMode(now.desktop ? GeckoSessionSettings.VIEWPORT_MODE_DESKTOP : GeckoSessionSettings.VIEWPORT_MODE_MOBILE);
        now.session.reload();
    }

    private void askAi(String q) {
        String[] ai = prefs.ai();
        if (!q.isEmpty()) {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Question", q));
            say("Your question is copied. Paste it there.");
        }
        load(now.home() ? now : open(now.secret, true), ai[1]);
    }

    void share(String s) { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), null)); }
    private void say(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private void history() {
        List<Prefs.Link> all = prefs.links("history");
        if (all.isEmpty()) { say("No history yet"); return; }
        LinearLayout col = Ui.column(this);
        ScrollView s = new ScrollView(this);
        s.addView(col);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("History").setView(s).setPositiveButton("Done", null).setNeutralButton("Clear", (x, w) -> Ui.ask(this, "Clear history?", "This removes the list of pages you visited. Sites stay signed in.", "Clear", () -> prefs.links("history", new ArrayList<>()))).create();
        for (Prefs.Link l : all) row(col, l.name, Prefs.host(l.url), () -> { d.dismiss(); go(l.url); }, null);
        d.show();
    }

    private int scheme() {
        String s = prefs.get("sites", "dark");
        return s.equals("dark") ? GeckoRuntimeSettings.COLOR_SCHEME_DARK : s.equals("light") ? GeckoRuntimeSettings.COLOR_SCHEME_LIGHT : GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM;
    }

    private void settings() {
        String sites = prefs.get("sites", "dark");
        String[] what = {"Search engine: " + prefs.engineName(), "AI: " + prefs.ai()[0], "Websites: " + (sites.equals("system") ? "same as phone" : sites), "Make Zeepy my browser", "Clear cookies and site data", "About Zeepy"};
        new AlertDialog.Builder(this).setTitle("Settings").setItems(what, (d, i) -> {
            if (i == 0) pick("Search engine", Prefs.ENGINES, "engine", "duckduckgo", () -> home.refresh(now));
            if (i == 1) pick("AI", Prefs.AIS, "ai", "duck", () -> {});
            if (i == 2) {
                Map<String, String[]> m = new java.util.LinkedHashMap<>();
                m.put("dark", new String[] {"Dark, when the site has it"});
                m.put("light", new String[] {"Light"});
                m.put("system", new String[] {"Same as my phone"});
                pick("Websites", m, "sites", "dark", () -> { engine.getSettings().setPreferredColorScheme(scheme()); });
            }
            if (i == 3) try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); } catch (RuntimeException e) { say("Look for Default apps in your phone's settings"); }
            if (i == 4) Ui.ask(this, "Clear site data?", "You'll be signed out of every site. Your history and shortcuts stay.", "Clear", () -> engine.getStorageController().clearData(StorageController.ClearFlags.ALL).accept(v -> say("Cleared"), e -> say("Couldn't clear it")));
            if (i == 5) new AlertDialog.Builder(this).setTitle("Zeepy for Android").setMessage("Version " + version() + ", an early beta.\n\nBuilt on GeckoView, the engine inside Firefox. Zeepy is not made by or connected to Mozilla.").setPositiveButton("Report a bug", (x, w) -> load(open(false, true), "https://github.com/epp977ool/zeepy-browser/issues")).setNegativeButton("Close", null).show();
        }).show();
    }

    private String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return "?"; } }

    private void pick(String title, Map<String, String[]> all, String key, String first, Runnable then) {
        List<String> ids = new ArrayList<>(all.keySet());
        String[] names = new String[ids.size()];
        for (int i = 0; i < names.length; i++) names[i] = all.get(ids.get(i))[0];
        new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(names, ids.indexOf(prefs.get(key, first)), (d, i) -> { prefs.set(key, ids.get(i)); then.run(); d.dismiss(); }).show();
    }

    // ---- Find on page ----

    private void findBar() {
        find = Ui.row(this);
        find.setPadding(Ui.dp(this, 12), 0, 0, 0);
        findBox = new EditText(this);
        findBox.setSingleLine(true);
        findBox.setHint("Find on page");
        findBox.setTextColor(Ui.TEXT);
        findBox.setHintTextColor(Ui.DIM);
        findBox.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        findBox.setOnEditorActionListener((v, id, e) -> { look(false); return true; });
        find.addView(findBox, Ui.size(0, -2, 1));
        findSays = Ui.text(this, "", 14, Ui.DIM);
        find.addView(findSays);
        find.addView(Ui.icon(this, "\u2191", "Previous", () -> look(true)));
        find.addView(Ui.icon(this, "\u2193", "Next", () -> look(false)));
        find.addView(Ui.icon(this, "\u00d7", "Close find", this::endFind));
        find.setVisibility(View.GONE);
        root.addView(find, Ui.size(-1, -2, 0));
    }
    private void startFind() {
        find.setVisibility(View.VISIBLE);
        findBox.requestFocus();
        findBox.postDelayed(() -> getSystemService(InputMethodManager.class).showSoftInput(findBox, 0), 120);
    }
    private void look(boolean up) {
        String s = findBox.getText().toString();
        if (s.isEmpty() || now == null || !now.session.isOpen()) return;
        now.session.getFinder().setDisplayFlags(GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL);
        now.session.getFinder().find(s, up ? GeckoSession.FINDER_FIND_BACKWARDS : GeckoSession.FINDER_FIND_FORWARD).accept(r -> findSays.setText(r == null || !r.found ? "None" : r.total < 1 ? "" : r.current + "/" + r.total), e -> {});
    }
    private void endFind() {
        if (find.getVisibility() == View.GONE) return;
        find.setVisibility(View.GONE);
        findSays.setText("");
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(findBox.getWindowToken(), 0);
        if (now != null && now.session.isOpen()) now.session.getFinder().clear();
    }

    // ---- What the engine tells us ----

    @Override public void onLocationChange(GeckoSession s, String url, List<ContentPermission> p, Boolean gesture) {
        Tab t = of(s);
        if (t == null || url == null || (url.equals("about:blank") && !t.home() && t.loading)) return;
        t.url = url;
        if (t == now) show();
    }
    @Override public void onCanGoBack(GeckoSession s, boolean can) { Tab t = of(s); if (t != null) t.back = can; }
    @Override public void onCanGoForward(GeckoSession s, boolean can) { Tab t = of(s); if (t != null) t.forward = can; }

    @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s, LoadRequest q) {
        String scheme = Uri.parse(q.uri).getScheme();
        if (scheme == null) return GeckoResult.allow();
        scheme = scheme.toLowerCase(Locale.ROOT);
        if (List.of("http", "https", "about", "blob", "data", "moz-extension", "javascript", "resource", "view-source").contains(scheme)) return GeckoResult.allow();
        if (!scheme.equals("file") && !scheme.equals("content") && (q.hasUserGesture || q.isDirectNavigation) && of(s) == now) outside(q.uri);
        return GeckoResult.deny();
    }

    /** Links for other apps. Always asks, and never starts a hidden part of another app. */
    private void outside(String uri) {
        Intent i;
        try { i = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME); } catch (URISyntaxException e) { return; }
        String fall = i.getStringExtra("browser_fallback_url");
        Intent clean = new Intent(Intent.ACTION_VIEW, i.getData()).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (uri.startsWith("tel:")) clean = new Intent(Intent.ACTION_DIAL, Uri.parse(uri));
        if (uri.startsWith("mailto:")) clean = new Intent(Intent.ACTION_SENDTO, Uri.parse(uri));
        if (i.getPackage() != null) clean.setPackage(i.getPackage());
        Intent send = clean;
        Ui.ask(this, "Leave Zeepy?", "This page wants to open another app.", "Open", () -> {
            try { startActivity(send); }
            catch (RuntimeException e) { if (fall != null && fall.matches("(?i)^https?://.*")) go(fall); else say("No app here opens that link"); }
        });
    }

    @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s, String url) {
        Tab from = of(s), t = open(from != null && from.secret, true);
        t.url = url;
        t.loading = true;
        show();
        return GeckoResult.fromValue(t.session);
    }

    @Override public GeckoResult<String> onLoadError(GeckoSession s, String url, WebRequestError e) {
        String why = e.category == WebRequestError.ERROR_CATEGORY_SECURITY ? "This site's security certificate is wrong, so someone could be pretending to be it. Zeepy didn't open it."
            : e.category == WebRequestError.ERROR_CATEGORY_SAFEBROWSING ? "This site is on a list of dangerous sites. Zeepy didn't open it."
            : e.code == WebRequestError.ERROR_OFFLINE ? "You're offline." : e.code == WebRequestError.ERROR_UNKNOWN_HOST ? "There's no site at this address. Check the spelling." : e.code == WebRequestError.ERROR_NET_TIMEOUT ? "The site took too long to answer." : "The site couldn't be opened.";
        String page = "<!doctype html><meta name=viewport content='width=device-width'><style>body{background:#15171c;color:#eceae4;font:17px/1.6 sans-serif;padding:20vh 28px}h1{font-size:24px}small{color:#9a9ca3}</style><h1>Couldn't open this page</h1><p>" + why + "</p><small>" + android.text.TextUtils.htmlEncode(url == null ? "" : url) + "</small>";
        return GeckoResult.fromValue("data:text/html;charset=utf-8;base64," + android.util.Base64.encodeToString(page.getBytes(StandardCharsets.UTF_8), android.util.Base64.NO_WRAP));
    }

    @Override public void onPageStart(GeckoSession s, String url) { Tab t = of(s); if (t == null) return; t.loading = true; t.secure = false; if (t == now) { progress.setProgress(5); show(); } }
    @Override public void onPageStop(GeckoSession s, boolean ok) {
        Tab t = of(s);
        if (t == null) return;
        t.loading = false;
        if (ok) remember(t);
        if (t == now) show();
    }
    @Override public void onProgressChange(GeckoSession s, int n) { if (of(s) == now) progress.setProgress(n); }
    @Override public void onSecurityChange(GeckoSession s, SecurityInformation i) { Tab t = of(s); if (t != null) { t.secure = i.isSecure; if (t == now) show(); } }
    @Override public void onSessionStateChange(GeckoSession s, GeckoSession.SessionState st) { Tab t = of(s); if (t != null) t.state = st; }
    @Override public void onTitleChange(GeckoSession s, String title) { Tab t = of(s); if (t != null) t.title = title; }

    private void remember(Tab t) {
        if (t.secret || !t.url.startsWith("http")) return;
        List<Prefs.Link> all = prefs.links("history");
        all.removeIf(l -> l.url.equals(t.url));
        all.add(0, new Prefs.Link(t.name(), t.url));
        prefs.links("history", all.size() > 300 ? all.subList(0, 300) : all);
    }

    @Override public void onCloseRequest(GeckoSession s) { Tab t = of(s); if (t != null) close(t); }
    @Override public void onExternalResponse(GeckoSession s, WebResponse r) { saver.ask(r); }
    @Override public void onCrash(GeckoSession s) {
        Tab t = of(s);
        if (t == null) return;
        t.asleep = true;
        t.loading = false;
        if (t == now && shown) new AlertDialog.Builder(this).setTitle("This tab crashed").setMessage(Prefs.host(t.url)).setPositiveButton("Reload", (d, w) -> { if (t == now) select(t); }).setNegativeButton("Close tab", (d, w) -> close(t)).show();
    }
    @Override public void onKill(GeckoSession s) {
        Tab t = of(s);
        if (t == null) return;
        t.asleep = true;
        t.loading = false;
        if (t == now && shown) select(t);
    }

    @Override public void onFullScreen(GeckoSession s, boolean on) {
        Tab t = of(s);
        if (t == null) return;
        t.full = on;
        bar.setVisibility(on ? View.GONE : View.VISIBLE);
        progress.setVisibility(on ? View.GONE : View.INVISIBLE);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (on) c.hide(WindowInsets.Type.systemBars()); else c.show(WindowInsets.Type.systemBars());
            }
        } else getWindow().getDecorView().setSystemUiVisibility(on ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : 0);
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root.requestApplyInsets();
    }

    @Override public void onContextMenu(GeckoSession s, int x, int y, ContextElement e) {
        Tab from = of(s);
        if (from == null) return;
        List<String> what = new ArrayList<>();
        List<Runnable> run = new ArrayList<>();
        if (e.linkUri != null) {
            what.add("Open in new tab"); run.add(() -> load(open(from.secret, false), e.linkUri));
            what.add("Open in private tab"); run.add(() -> load(open(true, true), e.linkUri));
            what.add("Copy link"); run.add(() -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Link", e.linkUri)));
            what.add("Share link"); run.add(() -> share(e.linkUri));
        }
        if (e.type == ContextElement.TYPE_IMAGE && e.srcUri != null) { what.add("Open picture"); run.add(() -> load(open(from.secret, true), e.srcUri)); }
        if (what.isEmpty()) return;
        String title = e.linkUri != null ? e.linkUri : e.srcUri;
        new AlertDialog.Builder(this).setTitle(title.length() > 90 ? title.substring(0, 90) + "\u2026" : title).setItems(what.toArray(new String[0]), (d, i) -> run.get(i).run()).show();
    }

    // ---- Permissions ----

    @Override public void onAndroidPermissionsRequest(GeckoSession s, String[] names, Callback back) {
        int id = nextAsk++;
        perms.put(id, back);
        requestPermissions(names == null ? new String[0] : names, id);
    }
    @Override public void onRequestPermissionsResult(int id, String[] names, int[] got) {
        Callback back = perms.remove(id);
        if (back == null) return;
        boolean ok = got.length > 0;
        for (int i = 0; i < got.length; i++) if (got[i] != PackageManager.PERMISSION_GRANTED && !(names[i].equals(android.Manifest.permission.ACCESS_FINE_LOCATION) && checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED)) ok = false;
        if (ok) back.grant(); else back.reject();
    }

    @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession s, ContentPermission p) {
        String what;
        switch (p.permission) {
            case PERMISSION_AUTOPLAY_INAUDIBLE: case PERMISSION_MEDIA_KEY_SYSTEM_ACCESS: return GeckoResult.fromValue(ContentPermission.VALUE_ALLOW);
            case PERMISSION_GEOLOCATION: what = "know where you are"; break;
            case PERMISSION_STORAGE_ACCESS: what = "let " + Prefs.host(p.thirdPartyOrigin) + " use its cookies here"; break;
            case PERMISSION_LOCAL_DEVICE_ACCESS: case PERMISSION_LOCAL_NETWORK_ACCESS: what = "reach devices on your network"; break;
            default: return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
        }
        GeckoResult<Integer> r = new GeckoResult<>();
        new AlertDialog.Builder(this).setTitle(Prefs.host(p.uri)).setMessage("This site wants to " + what + ".").setPositiveButton("Allow", (d, w) -> r.complete(ContentPermission.VALUE_ALLOW)).setNegativeButton("Block", (d, w) -> r.complete(ContentPermission.VALUE_DENY)).setOnCancelListener(d -> r.complete(ContentPermission.VALUE_DENY)).show();
        return r;
    }

    @Override public void onMediaPermissionRequest(GeckoSession s, String url, MediaSource[] video, MediaSource[] audio, MediaCallback back) {
        MediaSource v = first(video, MediaSource.SOURCE_CAMERA), a = first(audio, MediaSource.SOURCE_MICROPHONE);
        boolean no = (v != null && checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) || (a != null && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED);
        if (no || (v == null && a == null)) { back.reject(); return; }
        String what = v != null && a != null ? "camera and microphone" : v != null ? "camera" : "microphone";
        new AlertDialog.Builder(this).setTitle(Prefs.host(url)).setMessage("This site wants to use your " + what + ".").setPositiveButton("Allow", (d, w) -> back.grant(v, a)).setNegativeButton("Block", (d, w) -> back.reject()).setOnCancelListener(d -> back.reject()).show();
    }
    private static MediaSource first(MediaSource[] all, int kind) {
        if (all != null) for (MediaSource m : all) if (m.source == kind) return m;
        return null;
    }

    // ---- Android ----

    void ask(Intent i, Consumer<Intent> then) {
        int id = nextAsk++;
        asks.put(id, then);
        try { startActivityForResult(i, id); } catch (RuntimeException e) { asks.remove(id); then.accept(null); say("No app here can pick a file"); }
    }
    void pickWallpaper() {
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), WALL); } catch (RuntimeException e) { say("No app here can pick a picture"); }
    }
    @Override protected void onActivityResult(int id, int result, Intent data) {
        if (id == WALL) { if (result == RESULT_OK && data != null && data.getData() != null) home.use(data.getData()); return; }
        Consumer<Intent> then = asks.remove(id);
        if (then != null) then.accept(result == RESULT_OK ? data : null);
    }

    private void take(Intent i) {
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        String url = null;
        if (Intent.ACTION_VIEW.equals(i.getAction()) && i.getDataString() != null && i.getDataString().matches("(?i)^https?://.*")) url = i.getDataString();
        if (Intent.ACTION_SEND.equals(i.getAction()) && i.getStringExtra(Intent.EXTRA_TEXT) != null) {
            Matcher m = Pattern.compile("(?i)https?://\\S+").matcher(i.getStringExtra(Intent.EXTRA_TEXT));
            url = m.find() ? m.group() : prefs.search(i.getStringExtra(Intent.EXTRA_TEXT));
        }
        if (url == null) return;
        load(now != null && now.home() && !now.secret ? now : open(false, true), url);
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); take(i); }

    @Override protected void onStart() {
        super.onStart();
        shown = true;
        if (now != null && now.asleep && !now.home()) wake(now);
        show();
    }
    @Override protected void onStop() {
        shown = false;
        home.move(false);
        if (now != null && now.session.isOpen()) now.session.setActive(false);
        save();
        super.onStop();
    }
    @Override protected void onDestroy() {
        if (view.getSession() != null) view.releaseSession();
        for (Tab t : tabs) t.session.close();
        super.onDestroy();
    }
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        engine.orientationChanged(c.orientation);
        engine.configurationChanged(c);
    }

    @SuppressWarnings("deprecation") @Override public void onBackPressed() { back(); }
    private void back() {
        if (box.hasFocus()) { box.clearFocus(); return; }
        if (sheet != null) { hideSheet(); return; }
        if (find.getVisibility() == View.VISIBLE) { endFind(); return; }
        if (now != null && now.full) { now.session.exitFullScreen(); return; }
        if (now != null && !now.home() && now.back) { now.session.goBack(); return; }
        if (now != null && !now.home()) { close(now); return; }
        moveTaskToBack(true);
    }

    // ---- Tabs stay after Zeepy closes. Private ones never do. ----

    private File file() { return new File(getFilesDir(), "tabs.json"); }
    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Tab t : tabs) if (!t.secret && !t.home()) a.put(new JSONObject().put("url", t.url).put("title", t.title).put("now", t == now).put("state", t.state == null ? null : t.state.toString()));
            File next = new File(getFilesDir(), "tabs.new");
            Files.write(next.toPath(), a.toString().getBytes(StandardCharsets.UTF_8));
            if (!next.renameTo(file())) next.delete();
        } catch (JSONException | IOException e) { /* the last good list stays */ }
    }
    private void restore() {
        if (!file().exists()) return;
        try {
            JSONArray a = new JSONArray(new String(Files.readAllBytes(file().toPath()), StandardCharsets.UTF_8));
            Tab front = null;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Tab t = make(false);
                t.url = o.optString("url");
                t.title = o.optString("title");
                t.asleep = true;
                if (o.has("state")) t.state = GeckoSession.SessionState.fromString(o.getString("state"));
                if (t.home()) continue;
                tabs.add(t);
                if (o.optBoolean("now")) front = t;
            }
            if (front != null) select(front);
        } catch (JSONException | IOException | RuntimeException e) { file().delete(); }
    }
}
