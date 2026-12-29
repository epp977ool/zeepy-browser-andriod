// Zeepy Browser for Android, by Zeepy
package io.github.epp977ool.zeepy;

import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;

/** One tab. An empty address means the new tab page. */
final class Tab {
    final GeckoSession session;
    final boolean secret;
    String url = "", title = "";
    GeckoSession.SessionState state;
    boolean back, forward, desktop, secure, loading, full;
    /** Restored tabs only start when they are looked at. */
    boolean asleep;

    Tab(boolean secret) {
        this.secret = secret;
        session = new GeckoSession(new GeckoSessionSettings.Builder().usePrivateMode(secret).useTrackingProtection(true).suspendMediaWhenInactive(false).build());
    }

    boolean home() { return url.isEmpty(); }

    String name() {
        if (home()) return secret ? "Private tab" : "New tab";
        return title == null || title.isEmpty() ? Prefs.host(url) : title;
    }
}
