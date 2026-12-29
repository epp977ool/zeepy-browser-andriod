// Zeepy Browser for Android, by Zeepy
package io.github.epp977ool.zeepy;

import android.app.AlertDialog;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The new tab page: wallpaper, clock, search box and shortcuts. */
final class Home extends FrameLayout {
    static final long BIGGEST = 40L * 1024 * 1024;
    private final Main main;
    private final ImageView wall;
    private final View shade;
    private final TextView clock, date, search, note;
    private final GridLayout grid;
    private final Handler tick = new Handler(Looper.getMainLooper());
    private final Runnable beat = new Runnable() {
        @Override public void run() { time(); tick.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000); }
    };

    Home(Main main) {
        super(main);
        this.main = main;
        setBackgroundColor(Ui.BACK);
        wall = new ImageView(main);
        wall.setScaleType(ImageView.ScaleType.CENTER_CROP);
        addView(wall, new LayoutParams(-1, -1));
        shade = new View(main);
        shade.setBackgroundColor(0x40000000);
        addView(shade, new LayoutParams(-1, -1));

        LinearLayout col = Ui.column(main);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(main, 24);
        col.setPadding(pad, pad * 3, pad, pad);
        clock = Ui.text(main, "", 68, 0xffffffff);
        clock.setShadowLayer(12, 0, 2, 0x80000000);
        clock.setOnClickListener(v -> { main.prefs.set("hour12", !main.prefs.on("hour12", false)); time(); });
        date = Ui.text(main, "", 17, 0xffe6e4de);
        date.setShadowLayer(8, 0, 1, 0x80000000);
        col.addView(clock);
        col.addView(date);
        search = Ui.line(Ui.text(main, "", 16, Ui.DIM));
        search.setPadding(Ui.dp(main, 20), Ui.dp(main, 16), Ui.dp(main, 20), Ui.dp(main, 16));
        Ui.press(search, 0xee20232a, 16);
        search.setOnClickListener(v -> main.type());
        LinearLayout.LayoutParams sp = Ui.wide(main, 32);
        col.addView(search, sp);
        grid = new GridLayout(main);
        grid.setColumnCount(4);
        col.addView(grid, Ui.wide(main, 28));
        note = Ui.button(main, "", 0xee20232a, Ui.TEXT, () -> {});
        col.addView(note, Ui.wide(main, 20));

        ScrollView scroll = new ScrollView(main);
        scroll.setFillViewport(true);
        scroll.addView(col, new ViewGroup.LayoutParams(-1, -2));
        addView(scroll, new LayoutParams(-1, -1));
        TextView look = Ui.button(main, "Customise", 0xee20232a, Ui.TEXT, this::customise);
        LayoutParams lp = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        lp.setMargins(0, 0, Ui.dp(main, 16), Ui.dp(main, 16));
        addView(look, lp);
        picture();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); beat.run(); }
    @Override protected void onDetachedFromWindow() { tick.removeCallbacks(beat); super.onDetachedFromWindow(); }

    private void time() {
        Date now = new Date();
        clock.setText(new SimpleDateFormat(main.prefs.on("hour12", false) ? "h:mm a" : "HH:mm", Locale.getDefault()).format(now));
        clock.setTextSize(main.prefs.on("hour12", false) ? 52 : 68);
        date.setText(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now));
    }

    void refresh(Tab t) {
        boolean secret = t != null && t.secret;
        search.setText("Search " + main.prefs.engineName() + " or type an address");
        clock.setVisibility(main.prefs.on("clock", true) ? VISIBLE : GONE);
        date.setVisibility(main.prefs.on("date", true) ? VISIBLE : GONE);
        note.setVisibility(secret || (!main.addons.blocks() && !main.prefs.on("noblock", false)) ? VISIBLE : GONE);
        if (secret) {
            note.setText("Private tab. Zeepy won't keep its history or cookies after you close it.");
            note.setOnClickListener(null);
        } else {
            note.setText("Block ads: add uBlock Origin");
            note.setOnClickListener(v -> main.addons.install("ublock-origin"));
            note.setOnLongClickListener(v -> { main.prefs.set("noblock", true); refresh(t); return true; });
        }
        grid.removeAllViews();
        List<Prefs.Link> links = main.prefs.links("links");
        for (Prefs.Link l : links) tile(l.name.isEmpty() ? "?" : l.name.substring(0, 1).toUpperCase(Locale.ROOT), l.name, main.prefs.accent(), 0xff1b1e25, () -> main.go(l.url), () -> edit(l));
        tile("+", "Add", 0xcc20232a, Ui.TEXT, () -> edit(null), null);
    }

    private void tile(String letter, String name, int back, int fore, Runnable go, Runnable hold) {
        LinearLayout box = Ui.column(main);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, Ui.dp(main, 8), 0, Ui.dp(main, 8));
        TextView i = Ui.text(main, letter, 20, fore);
        i.setGravity(Gravity.CENTER);
        i.setBackground(Ui.round(main, back, 16));
        box.addView(i, Ui.size(Ui.dp(main, 54), Ui.dp(main, 54), 0));
        TextView n = Ui.line(Ui.text(main, name, 13, 0xffffffff));
        n.setGravity(Gravity.CENTER);
        n.setShadowLayer(6, 0, 1, 0xa0000000);
        box.addView(n, Ui.wide(main, 6));
        box.setContentDescription(name);
        box.setOnClickListener(v -> go.run());
        if (hold != null) box.setOnLongClickListener(v -> { hold.run(); return true; });
        GridLayout.LayoutParams p = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        p.width = 0;
        grid.addView(box, p);
    }

    void edit(Prefs.Link old) { edit(old, old == null ? "" : old.name, old == null ? "" : old.url); }

    void edit(Prefs.Link old, String name, String url) {
        LinearLayout col = Ui.column(main);
        int pad = Ui.dp(main, 22);
        col.setPadding(pad, pad / 2, pad, 0);
        EditText n = new EditText(main), u = new EditText(main);
        n.setHint("Name");
        n.setText(name);
        u.setHint("Address");
        u.setText(url);
        u.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        col.addView(n);
        col.addView(u);
        AlertDialog.Builder b = new AlertDialog.Builder(main).setTitle(old == null ? "Add shortcut" : "Change shortcut").setView(col).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                String at = u.getText().toString().trim();
                if (at.isEmpty()) return;
                at = main.prefs.address(at);
                String called = n.getText().toString().trim();
                List<Prefs.Link> all = main.prefs.links("links");
                Prefs.Link made = new Prefs.Link(called.isEmpty() ? Prefs.host(at) : called, at);
                int i = find(all, old);
                if (i >= 0) all.set(i, made); else all.add(made);
                main.prefs.links("links", all);
                refresh(main.tab());
            });
        if (old != null) b.setNeutralButton("Remove", (d, w) -> {
            List<Prefs.Link> all = main.prefs.links("links");
            int i = find(all, old);
            if (i >= 0) all.remove(i);
            main.prefs.links("links", all);
            refresh(main.tab());
        });
        b.show();
    }

    private static int find(List<Prefs.Link> all, Prefs.Link l) {
        for (int i = 0; l != null && i < all.size(); i++) if (all.get(i).url.equals(l.url) && all.get(i).name.equals(l.name)) return i;
        return -1;
    }

    void customise() {
        String[] what = {"Pick a wallpaper (picture or GIF)", "Remove wallpaper", "Colour", main.prefs.on("clock", true) ? "Hide the clock" : "Show the clock", main.prefs.on("date", true) ? "Hide the date" : "Show the date"};
        new AlertDialog.Builder(main).setTitle("Customise").setItems(what, (d, i) -> {
            if (i == 0) main.pickWallpaper();
            if (i == 1) { main.prefs.wallpaper().delete(); picture(); }
            if (i == 2) colour();
            if (i == 3) main.prefs.set("clock", !main.prefs.on("clock", true));
            if (i == 4) main.prefs.set("date", !main.prefs.on("date", true));
            refresh(main.tab());
        }).show();
    }

    private void colour() {
        LinearLayout row = Ui.row(main);
        row.setGravity(Gravity.CENTER);
        int s = Ui.dp(main, 44), m = Ui.dp(main, 5);
        row.setPadding(0, s / 2, 0, s / 2);
        AlertDialog box = new AlertDialog.Builder(main).setTitle("Colour").setView(row).create();
        for (int c : Ui.COLOURS) {
            View v = new View(main);
            v.setBackground(Ui.round(main, c, 22));
            v.setOnClickListener(x -> { main.prefs.accent(c); main.paint(); refresh(main.tab()); box.dismiss(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(s, s);
            p.setMargins(m, 0, m, 0);
            row.addView(v, p);
        }
        box.show();
    }

    /** Copies the picture in, and only keeps it if Android can really open it as a picture. */
    void use(Uri from) {
        new Thread(() -> {
            File next = new File(main.prefs.dir, "wallpaper.new");
            String wrong = null;
            try (InputStream in = main.getContentResolver().openInputStream(from); OutputStream out = new FileOutputStream(next)) {
                if (in == null) throw new IOException("empty");
                byte[] b = new byte[65536];
                long all = 0;
                for (int n; (n = in.read(b)) > 0; ) {
                    if ((all += n) > BIGGEST) throw new IOException("big");
                    out.write(b, 0, n);
                }
            } catch (IOException | SecurityException e) {
                wrong = "big".equals(e.getMessage()) ? "That picture is over 40 MB. Pick a smaller one." : "Couldn't read that picture.";
            }
            if (wrong == null) {
                try { open(next); } catch (IOException e) { wrong = "That isn't a picture Zeepy can use."; }
            }
            if (wrong == null && !next.renameTo(main.prefs.wallpaper())) wrong = "Couldn't save that picture.";
            if (wrong != null) next.delete();
            String say = wrong;
            main.runOnUiThread(() -> { if (say != null) Toast.makeText(main, say, Toast.LENGTH_LONG).show(); else picture(); });
        }).start();
    }

    private Drawable open(File f) throws IOException {
        int most = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        return ImageDecoder.decodeDrawable(ImageDecoder.createSource(f), (d, info, s) -> {
            int side = Math.min(info.getSize().getWidth(), info.getSize().getHeight());
            if (side > most) d.setTargetSampleSize(Math.max(1, side / most));
        });
    }

    private void picture() {
        File f = main.prefs.wallpaper();
        if (!f.exists()) { wall.setImageDrawable(null); shade.setVisibility(GONE); return; }
        new Thread(() -> {
            Drawable d = null;
            try { d = open(f); } catch (IOException | OutOfMemoryError e) { /* shown without one */ }
            Drawable got = d;
            main.runOnUiThread(() -> {
                wall.setImageDrawable(got);
                shade.setVisibility(got == null ? GONE : VISIBLE);
                move(getVisibility() == VISIBLE);
            });
        }).start();
    }

    /** A moving wallpaper only runs while it can be seen. */
    void move(boolean on) {
        if (wall.getDrawable() instanceof AnimatedImageDrawable) {
            AnimatedImageDrawable a = (AnimatedImageDrawable) wall.getDrawable();
            if (on) a.start(); else a.stop();
        }
    }
}
