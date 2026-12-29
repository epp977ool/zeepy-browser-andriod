// Zeepy Browser for Android, by Zeepy
package io.github.epp977ool.zeepy;

import android.app.AlertDialog;
import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebExtensionController;

/** Firefox add-ons, and Chrome ones that were converted when Zeepy was built. */
final class Addons implements WebExtensionController.PromptDelegate, WebExtensionController.AddonManagerDelegate, WebExtension.ActionDelegate, WebExtension.TabDelegate, WebExtension.SessionTabDelegate {
    static final String STORE = "https://addons.mozilla.org/";
    private static final Pattern PAGE = Pattern.compile("^https://addons\\.mozilla\\.org/(?:[\\w-]+/)?(?:android|firefox)/addon/([^/?#]+)");
    private final Main main;
    private final WebExtensionController control;
    private final Map<String, WebExtension> have = new HashMap<>();
    private final Map<String, WebExtension.Action> actions = new HashMap<>();
    private Dialog popup;

    Addons(Main main, WebExtensionController control) {
        this.main = main;
        this.control = control;
        control.setPromptDelegate(this);
        control.setAddonManagerDelegate(this);
        reload();
        builtIn();
    }

    /** Add-ons made part of the app. The list is written while Zeepy is being built. */
    private void builtIn() {
        try (InputStream in = main.getAssets().open("addons/list.json")) {
            JSONArray a = new JSONArray(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String name = o.getString("folder");
                control.ensureBuiltIn("resource://android/assets/addons/" + name + "/", o.getString("id")).accept(this::add, e -> say("Couldn't start " + name + ": " + e.getMessage()));
            }
        } catch (Exception e) { say("Couldn't read the built-in add-ons"); }
    }

    void reload() {
        control.list().accept(all -> {
            have.clear();
            if (all != null) for (WebExtension x : all) add(x);
            main.home.refresh(main.tab());
        }, e -> {});
    }

    private void add(WebExtension x) {
        if (x == null) return;
        have.put(x.id, x);
        x.setActionDelegate(this);
        x.setTabDelegate(this);
        for (Tab t : main.tabs) attach(t, x);
    }

    void attach(Tab t) { for (WebExtension x : have.values()) attach(t, x); }
    private void attach(Tab t, WebExtension x) {
        t.session.getWebExtensionController().setActionDelegate(x, this);
        t.session.getWebExtensionController().setTabDelegate(x, this);
    }

    boolean blocks() {
        for (WebExtension x : have.values()) if (x.id.equals("uBlock0@raymondhill.net") || x.id.equals("uBOLite@raymondhill.net")) return true;
        return false;
    }

    /** The add-on whose page this is, if it is one. */
    static String slug(String url) {
        Matcher m = PAGE.matcher(url == null ? "" : url);
        return m.find() ? m.group(1) : null;
    }

    void install(String slug) {
        say("Getting it from Mozilla");
        control.install(STORE + "firefox/downloads/latest/" + slug + "/latest.xpi", null).accept(x -> { add(x); main.home.refresh(main.tab()); }, e -> say(why(e)));
    }

    private static String why(Throwable e) {
        int c = e instanceof WebExtension.InstallException ? ((WebExtension.InstallException) e).code : 0;
        if (c == WebExtension.InstallException.ErrorCodes.ERROR_USER_CANCELED) return "Not added";
        if (c == WebExtension.InstallException.ErrorCodes.ERROR_NETWORK_FAILURE) return "Couldn't download it. Check your internet.";
        if (c == WebExtension.InstallException.ErrorCodes.ERROR_INCOMPATIBLE) return "It doesn't work on Android";
        if (c == WebExtension.InstallException.ErrorCodes.ERROR_SIGNEDSTATE_REQUIRED) return "Not added: Mozilla hasn't signed it";
        if (c == WebExtension.InstallException.ErrorCodes.ERROR_BLOCKLISTED) return "Not added: Mozilla has blocked it as unsafe";
        return "Couldn't add it" + (c == 0 ? "" : " (" + c + ")");
    }

    private void say(String s) { main.runOnUiThread(() -> Toast.makeText(main, s, Toast.LENGTH_LONG).show()); }

    // ---- What the engine asks ----

    private static String wants(String[] perms, String[] sites) {
        List<String> out = new ArrayList<>();
        for (String s : sites) out.add(s.equals("<all_urls>") || s.startsWith("*://*/") ? "read and change every site you visit" : "read and change " + s);
        for (String s : perms) if (!s.isEmpty()) out.add(s);
        StringBuilder b = new StringBuilder();
        for (String s : new java.util.LinkedHashSet<>(out)) b.append("\u2022 ").append(s).append('\n');
        return b.length() == 0 ? "It asks for nothing special." : "It will be able to:\n\n" + b;
    }

    private GeckoResult<AllowOrDeny> agree(String title, String body, String yes) {
        GeckoResult<AllowOrDeny> r = new GeckoResult<>();
        new AlertDialog.Builder(main).setTitle(title).setMessage(body).setPositiveButton(yes, (d, w) -> r.complete(AllowOrDeny.ALLOW)).setNegativeButton("Cancel", (d, w) -> r.complete(AllowOrDeny.DENY)).setOnCancelListener(d -> r.complete(AllowOrDeny.DENY)).show();
        return r;
    }

    private static String name(WebExtension x) { return x.metaData.name == null ? x.id : x.metaData.name; }

    @Override public GeckoResult<WebExtension.PermissionPromptResponse> onInstallPromptRequest(WebExtension x, String[] perms, String[] sites, String[] data) {
        String body = wants(perms, sites) + (data.length == 0 || (data.length == 1 && data[0].equals("none")) ? "" : "\nIt says it collects: " + String.join(", ", data));
        return agree("Add " + name(x) + "?", body, "Add").map(a -> new WebExtension.PermissionPromptResponse(a == AllowOrDeny.ALLOW, false, false));
    }
    @Override public GeckoResult<AllowOrDeny> onUpdatePrompt(WebExtension x, String[] perms, String[] sites, String[] data) { return agree(name(x) + " wants more", wants(perms, sites), "Allow"); }
    @Override public GeckoResult<AllowOrDeny> onOptionalPrompt(WebExtension x, String[] perms, String[] sites, String[] data) { return agree(name(x) + " asks for more", wants(perms, sites), "Allow"); }

    @Override public void onInstalled(WebExtension x) { add(x); main.home.refresh(main.tab()); say(name(x) + " added"); }
    @Override public void onUninstalled(WebExtension x) { have.remove(x.id); actions.remove(x.id); main.home.refresh(main.tab()); }
    @Override public void onEnabled(WebExtension x) { add(x); }
    @Override public void onDisabled(WebExtension x) { add(x); actions.remove(x.id); }
    @Override public void onReady(WebExtension x) { add(x); }

    // ---- Buttons and popups ----

    @Override public void onBrowserAction(WebExtension x, GeckoSession s, WebExtension.Action a) { keep(x, s, a); }
    @Override public void onPageAction(WebExtension x, GeckoSession s, WebExtension.Action a) { keep(x, s, a); }
    private void keep(WebExtension x, GeckoSession s, WebExtension.Action a) {
        String k = s == null ? x.id : x.id + "|" + System.identityHashCode(s);
        actions.put(k, a);
    }

    private WebExtension.Action action(WebExtension x) {
        WebExtension.Action all = actions.get(x.id), here = main.tab() == null ? null : actions.get(x.id + "|" + System.identityHashCode(main.tab().session));
        return here == null ? all : all == null ? here : here.withDefault(all);
    }

    void forget(Tab t) { actions.keySet().removeIf(k -> k.endsWith("|" + System.identityHashCode(t.session))); }

    @Override public GeckoResult<GeckoSession> onTogglePopup(WebExtension x, WebExtension.Action a) { return GeckoResult.fromValue(popup()); }
    @Override public GeckoResult<GeckoSession> onOpenPopup(WebExtension x, WebExtension.Action a) { return GeckoResult.fromValue(popup()); }

    private GeckoSession popup() {
        if (popup != null) popup.dismiss();
        GeckoSession s = new GeckoSession();
        s.setPromptDelegate(main.prompts);
        s.open(main.runtime());
        GeckoView v = new GeckoView(main);
        v.setSession(s);
        Dialog d = new Dialog(main);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(v);
        s.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onCloseRequest(GeckoSession q) { d.dismiss(); }
        });
        s.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession q, String uri) { d.dismiss(); return GeckoResult.fromValue(main.open(false, true).session); }
        });
        d.setOnDismissListener(x -> { v.releaseSession(); s.close(); if (popup == d) popup = null; });
        d.show();
        d.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(main.getResources().getDisplayMetrics().heightPixels * .62f));
        popup = d;
        return s;
    }

    // ---- Tabs that add-ons open, change and close ----

    @Override public GeckoResult<GeckoSession> onNewTab(WebExtension x, WebExtension.CreateTabDetails q) {
        Tab t = main.open(false, !Boolean.FALSE.equals(q.active));
        t.url = q.url == null ? "about:blank" : q.url;
        main.show();
        return GeckoResult.fromValue(t.session);
    }
    @Override public void onOpenOptionsPage(WebExtension x) { options(x); }
    @Override public GeckoResult<AllowOrDeny> onCloseTab(WebExtension x, GeckoSession s) { Tab t = main.of(s); if (t != null) main.close(t); return GeckoResult.allow(); }
    @Override public GeckoResult<AllowOrDeny> onUpdateTab(WebExtension x, GeckoSession s, WebExtension.UpdateTabDetails q) {
        Tab t = main.of(s);
        if (t != null && Boolean.TRUE.equals(q.active)) main.select(t);
        return GeckoResult.allow();
    }

    private void options(WebExtension x) {
        if (x.metaData.optionsPageUrl == null) return;
        Tab t = main.open(false, true);
        main.load(t, x.metaData.optionsPageUrl);
    }

    // ---- The list ----

    void list() {
        LinearLayout col = Ui.column(main);
        int pad = Ui.dp(main, 16);
        col.setPadding(pad, 0, pad, pad);
        ScrollView scroll = new ScrollView(main);
        scroll.addView(col);
        AlertDialog box = new AlertDialog.Builder(main).setTitle("Extensions").setView(scroll).setPositiveButton("Done", null).create();
        if (have.isEmpty()) col.addView(Ui.text(main, "None yet. These work well on phones:", 15, Ui.DIM), Ui.wide(main, 8));
        for (WebExtension x : new ArrayList<>(have.values())) {
            boolean on = x.metaData.enabled;
            LinearLayout row = Ui.row(main);
            TextView n = Ui.text(main, name(x) + (on ? "" : " (off)"), 16, on ? Ui.TEXT : Ui.DIM);
            n.setPadding(pad, pad, pad, pad);
            Ui.press(n, Ui.CARD, 12);
            n.setOnClickListener(v -> {
                WebExtension.Action a = on ? action(x) : null;
                box.dismiss();
                if (a != null && !Boolean.FALSE.equals(a.enabled)) a.click(); else more(x);
            });
            row.addView(n, Ui.size(0, -2, 1));
            row.addView(Ui.icon(main, "\u22ee", "Options for " + name(x), () -> { box.dismiss(); more(x); }));
            col.addView(row, Ui.wide(main, 8));
        }
        String[][] good = {{"ublock-origin", "uBlock Origin", "Blocks ads", "uBlock0@raymondhill.net"}, {"darkreader", "Dark Reader", "Makes every site dark", "addon@darkreader.org"}, {"bitwarden-password-manager", "Bitwarden", "Passwords", "{446900e4-71c2-419f-a6a7-df9c091e268b}"}};
        for (String[] g : good) if (!have.containsKey(g[3])) col.addView(Ui.button(main, "Add " + g[1] + ": " + g[2].toLowerCase(java.util.Locale.ROOT), Ui.CARD, Ui.TEXT, () -> { box.dismiss(); install(g[0]); }), Ui.wide(main, 8));
        col.addView(Ui.button(main, "Find more add-ons", main.prefs.accent(), 0xff1b1e25, () -> { box.dismiss(); main.load(main.open(false, true), STORE + "android/"); }), Ui.wide(main, 16));
        box.show();
    }

    private void more(WebExtension x) {
        List<String> what = new ArrayList<>();
        List<Runnable> go = new ArrayList<>();
        boolean on = x.metaData.enabled;
        if (on && x.metaData.optionsPageUrl != null) { what.add("Settings"); go.add(() -> options(x)); }
        what.add(on ? "Turn off" : "Turn on");
        go.add(() -> (on ? control.disable(x, WebExtensionController.EnableSource.USER) : control.enable(x, WebExtensionController.EnableSource.USER)).accept(this::add, e -> say("Couldn't change it")));
        what.add(x.metaData.allowedInPrivateBrowsing ? "Don't use in private tabs" : "Use in private tabs");
        go.add(() -> control.setAllowedInPrivateBrowsing(x, !x.metaData.allowedInPrivateBrowsing).accept(this::add, e -> say("Couldn't change it")));
        if (!x.isBuiltIn) {
            what.add("Check for an update");
            go.add(() -> control.update(x).accept(n -> { if (n == null) say("Already the newest"); else { add(n); say("Updated"); } }, e -> say("Couldn't check")));
            what.add("Remove");
            go.add(() -> Ui.ask(main, "Remove " + name(x) + "?", "Its settings are deleted too.", "Remove", () -> control.uninstall(x).accept(v -> { have.remove(x.id); main.home.refresh(main.tab()); }, e -> say("Couldn't remove it"))));
        }
        new AlertDialog.Builder(main).setTitle(name(x) + " " + x.metaData.version).setItems(what.toArray(new String[0]), (d, i) -> go.get(i).run()).show();
    }
}
