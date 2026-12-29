// Zeepy Browser for Android, by Zeepy
package io.github.epp977ool.zeepy;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Patterns;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** What the person chose. All of it stays on the phone. */
final class Prefs {
    static final Map<String, String[]> ENGINES = new LinkedHashMap<>();
    static final Map<String, String[]> AIS = new LinkedHashMap<>();
    static {
        ENGINES.put("duckduckgo", new String[] {"DuckDuckGo", "https://duckduckgo.com/?q="});
        ENGINES.put("google", new String[] {"Google", "https://www.google.com/search?q="});
        ENGINES.put("bing", new String[] {"Bing", "https://www.bing.com/search?q="});
        ENGINES.put("brave", new String[] {"Brave", "https://search.brave.com/search?q="});
        ENGINES.put("startpage", new String[] {"Startpage", "https://www.startpage.com/do/search?q="});
        ENGINES.put("ecosia", new String[] {"Ecosia", "https://www.ecosia.org/search?q="});
        AIS.put("duck", new String[] {"Duck.ai", "https://duck.ai/"});
        AIS.put("chatgpt", new String[] {"ChatGPT", "https://chatgpt.com/"});
        AIS.put("claude", new String[] {"Claude", "https://claude.ai/new"});
        AIS.put("perplexity", new String[] {"Perplexity", "https://www.perplexity.ai/"});
        AIS.put("gemini", new String[] {"Gemini", "https://gemini.google.com/app"});
        AIS.put("off", new String[] {"Off", ""});
    }

    final SharedPreferences p;
    final File dir;

    Prefs(Context c) {
        p = c.getSharedPreferences("zeepy", Context.MODE_PRIVATE);
        dir = c.getFilesDir();
    }

    String get(String k, String d) { return p.getString(k, d); }
    boolean on(String k, boolean d) { return p.getBoolean(k, d); }
    void set(String k, String v) { p.edit().putString(k, v).apply(); }
    void set(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    int accent() { return p.getInt("accent", Ui.COLOURS[0]); }
    void accent(int v) { p.edit().putInt("accent", v).apply(); }
    File wallpaper() { return new File(dir, "wallpaper"); }
    String engineName() { return ENGINES.getOrDefault(get("engine", "duckduckgo"), ENGINES.get("duckduckgo"))[0]; }
    String[] ai() { return AIS.getOrDefault(get("ai", "duck"), AIS.get("duck")); }

    String search(String q) { return ENGINES.getOrDefault(get("engine", "duckduckgo"), ENGINES.get("duckduckgo"))[1] + Uri.encode(q); }

    /** What was typed, as an address: a web address opens, anything else is searched. */
    String address(String typed) {
        String s = typed.trim();
        if (s.matches("(?i)^(https?|about|moz-extension|view-source):.*")) return s;
        String host = s.split("[/?#]", 2)[0];
        boolean local = host.matches("(?i)localhost(:\\d+)?|\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?");
        if (!s.contains(" ") && (local || (host.contains(".") && Patterns.WEB_URL.matcher("http://" + s).matches()))) return (local ? "http://" : "https://") + s;
        return search(s);
    }

    static final class Link {
        final String name, url;
        Link(String name, String url) { this.name = name; this.url = url; }
    }

    List<Link> links(String k) {
        List<Link> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(get(k, "[]"));
            for (int i = 0; i < a.length(); i++) out.add(new Link(a.getJSONObject(i).optString("name"), a.getJSONObject(i).optString("url")));
        } catch (JSONException e) { /* start again with none */ }
        return out;
    }

    void links(String k, List<Link> list) {
        JSONArray a = new JSONArray();
        try {
            for (Link l : list) a.put(new JSONObject().put("name", l.name).put("url", l.url));
        } catch (JSONException e) { return; }
        set(k, a.toString());
    }

    static String host(String url) {
        String h = url == null ? null : Uri.parse(url).getHost();
        return h == null ? "" : h.replaceFirst("^(www|m)\\.", "");
    }
}
