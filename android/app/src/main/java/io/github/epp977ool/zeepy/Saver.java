// Zeepy Browser for Android, by Zeepy
package io.github.epp977ool.zeepy;

import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;
import android.widget.Toast;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.mozilla.geckoview.WebResponse;

/** Saves downloads into the phone's Downloads folder. */
final class Saver {
    private static final Pattern STAR = Pattern.compile("(?i)filename\\*\\s*=\\s*UTF-8''([^;]+)");
    private final Main main;
    Saver(Main main) { this.main = main; }

    private static String header(WebResponse r, String k) {
        for (Map.Entry<String, String> e : r.headers.entrySet()) if (k.equalsIgnoreCase(e.getKey())) return e.getValue();
        return null;
    }

    static String name(String url, String how, String type) {
        String n = null;
        Matcher m = STAR.matcher(how == null ? "" : how);
        if (m.find()) n = Uri.decode(m.group(1).trim());
        if (n == null || n.isEmpty()) n = URLUtil.guessFileName(url, how, type);
        // No folders, no hidden files and no characters that flip the text to fake the ending.
        n = n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}\u200e\u200f\u202a-\u202e\u2066-\u2069]", "_").replaceFirst("^\\.+", "");
        return n.isEmpty() ? "download" : n.length() > 120 ? n.substring(n.length() - 120) : n;
    }

    void ask(WebResponse r) {
        if (r.body == null) return;
        String type = header(r, "content-type");
        if (type != null) type = type.split(";")[0].trim().toLowerCase(Locale.ROOT);
        String name = name(r.uri, header(r, "content-disposition"), type), kind = type;
        boolean app = name.toLowerCase(Locale.ROOT).matches(".*\\.(apk|apks|xapk|apkm)$");
        AlertDialog.Builder b = new AlertDialog.Builder(main).setTitle(app ? "This is an app" : "Download?")
            .setMessage(name + "\nfrom " + Prefs.host(r.uri) + (app ? "\n\nApps from websites can be harmful. Only keep it if you trust this site." : ""))
            .setPositiveButton(app ? "Keep anyway" : "Download", (d, w) -> save(r, name, kind)).setNegativeButton("Cancel", (d, w) -> shut(r.body)).setOnCancelListener(d -> shut(r.body));
        b.show();
    }

    private static void shut(InputStream in) { try { in.close(); } catch (IOException e) { /* already gone */ } }

    private void save(WebResponse r, String name, String type) {
        Toast.makeText(main, "Downloading " + name, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            String ext = MimeTypeMap.getFileExtensionFromUrl("x." + name.replaceAll(".*\\.", "")), known = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            String mime = known != null ? known : type != null && type.contains("/") ? type : "application/octet-stream";
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri to = null;
            boolean ok = false;
            try (InputStream in = r.body) {
                to = main.getContentResolver().insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
                if (to == null) throw new IOException("no folder");
                try (OutputStream out = main.getContentResolver().openOutputStream(to)) {
                    byte[] b = new byte[65536];
                    for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                }
                v.clear();
                v.put(MediaStore.MediaColumns.IS_PENDING, 0);
                main.getContentResolver().update(to, v, null, null);
                ok = true;
            } catch (IOException | RuntimeException e) {
                if (to != null) main.getContentResolver().delete(to, null, null);
            }
            boolean done = ok;
            Uri at = to;
            main.runOnUiThread(() -> {
                if (!done) { Toast.makeText(main, "Couldn't download " + name, Toast.LENGTH_LONG).show(); return; }
                if (main.isFinishing()) return;
                new AlertDialog.Builder(main).setTitle("Downloaded").setMessage(name + "\nIt's in your Downloads folder.").setPositiveButton("Open", (d, w) -> {
                    try { main.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(at, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); }
                    catch (RuntimeException e) { Toast.makeText(main, "No app here opens that file", Toast.LENGTH_LONG).show(); }
                }).setNegativeButton("Done", null).show();
            });
        }).start();
    }
}
