// Zeepy Browser for Android, by Zeepy
package io.github.epp977ool.zeepy;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoSession;

/** Boxes a page can ask for: messages, lists, dates, files and sign-ins. */
final class Prompts implements GeckoSession.PromptDelegate {
    private final Main main;
    Prompts(Main main) { this.main = main; }

    private interface Fill { void into(AlertDialog.Builder b, GeckoResult<PromptResponse> r); }

    /** Every way out of the box answers the page exactly once. */
    private GeckoResult<PromptResponse> box(BasePrompt p, String title, String body, Fill f) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        AlertDialog.Builder b = new AlertDialog.Builder(main).setTitle(title == null || title.isEmpty() ? null : title);
        if (body != null) b.setMessage(body);
        b.setOnDismissListener(d -> { if (!p.isComplete()) r.complete(p.dismiss()); });
        f.into(b, r);
        AlertDialog d = b.show();
        p.setDelegate(new PromptInstanceDelegate() {
            @Override public void onPromptDismiss(BasePrompt gone) { d.dismiss(); }
        });
        return r;
    }

    private LinearLayout pad(android.view.View... all) {
        LinearLayout l = Ui.column(main);
        int s = Ui.dp(main, 22);
        l.setPadding(s, s / 3, s, 0);
        for (android.view.View v : all) l.addView(v);
        return l;
    }

    @Override public GeckoResult<PromptResponse> onAlertPrompt(GeckoSession s, AlertPrompt p) {
        return box(p, p.title, p.message, (b, r) -> b.setPositiveButton("OK", null));
    }
    @Override public GeckoResult<PromptResponse> onButtonPrompt(GeckoSession s, ButtonPrompt p) {
        return box(p, p.title, p.message, (b, r) -> b.setPositiveButton("OK", (d, w) -> r.complete(p.confirm(ButtonPrompt.Type.POSITIVE))).setNegativeButton("Cancel", (d, w) -> r.complete(p.confirm(ButtonPrompt.Type.NEGATIVE))));
    }
    @Override public GeckoResult<PromptResponse> onTextPrompt(GeckoSession s, TextPrompt p) {
        EditText e = new EditText(main);
        e.setText(p.defaultValue);
        return box(p, p.title, p.message, (b, r) -> b.setView(pad(e)).setPositiveButton("OK", (d, w) -> r.complete(p.confirm(e.getText().toString()))).setNegativeButton("Cancel", null));
    }
    @Override public GeckoResult<PromptResponse> onAuthPrompt(GeckoSession s, AuthPrompt p) {
        boolean only = (p.authOptions.flags & AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0;
        EditText u = new EditText(main), k = new EditText(main);
        u.setHint("Username");
        u.setText(p.authOptions.username);
        k.setHint("Password");
        k.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return box(p, p.title == null ? "Sign in" : p.title, p.message, (b, r) -> b.setView(only ? pad(k) : pad(u, k))
            .setPositiveButton("Sign in", (d, w) -> r.complete(only ? p.confirm(k.getText().toString()) : p.confirm(u.getText().toString(), k.getText().toString()))).setNegativeButton("Cancel", null));
    }
    @Override public GeckoResult<PromptResponse> onBeforeUnloadPrompt(GeckoSession s, BeforeUnloadPrompt p) {
        return box(p, "Leave this page?", "What you typed may not be saved.", (b, r) -> b.setPositiveButton("Leave", (d, w) -> r.complete(p.confirm(AllowOrDeny.ALLOW))).setNegativeButton("Stay", (d, w) -> r.complete(p.confirm(AllowOrDeny.DENY))));
    }
    @Override public GeckoResult<PromptResponse> onRepostConfirmPrompt(GeckoSession s, RepostConfirmPrompt p) {
        return box(p, "Send it again?", "This page needs to send the form again. That could repeat an order.", (b, r) -> b.setPositiveButton("Send", (d, w) -> r.complete(p.confirm(AllowOrDeny.ALLOW))).setNegativeButton("Cancel", (d, w) -> r.complete(p.confirm(AllowOrDeny.DENY))));
    }
    @Override public GeckoResult<PromptResponse> onPopupPrompt(GeckoSession s, PopupPrompt p) {
        return box(p, "Pop-up blocked", "This page wants to open " + Prefs.host(p.targetUri), (b, r) -> b.setPositiveButton("Open", (d, w) -> r.complete(p.confirm(AllowOrDeny.ALLOW))).setNegativeButton("Keep blocked", (d, w) -> r.complete(p.confirm(AllowOrDeny.DENY))));
    }

    @Override public GeckoResult<PromptResponse> onChoicePrompt(GeckoSession s, ChoicePrompt p) {
        List<ChoicePrompt.Choice> all = new ArrayList<>();
        flat(p.choices, all);
        String[] names = new String[all.size()];
        boolean[] on = new boolean[all.size()];
        int at = -1;
        for (int i = 0; i < names.length; i++) {
            ChoicePrompt.Choice c = all.get(i);
            names[i] = c.items != null ? "\u2014 " + c.label : c.disabled ? c.label + " (not available)" : c.label;
            on[i] = c.selected;
            if (c.selected && at < 0) at = i;
        }
        int first = at;
        if (p.type == ChoicePrompt.Type.MULTIPLE) return box(p, p.title, null, (b, r) -> b
            .setMultiChoiceItems(names, on, (d, i, v) -> { if (all.get(i).items != null || all.get(i).disabled) { on[i] = false; ((AlertDialog) d).getListView().setItemChecked(i, false); } else on[i] = v; })
            .setPositiveButton("OK", (d, w) -> {
                List<String> ids = new ArrayList<>();
                for (int i = 0; i < on.length; i++) if (on[i] && all.get(i).items == null) ids.add(all.get(i).id);
                r.complete(p.confirm(ids.toArray(new String[0])));
            }).setNegativeButton("Cancel", null));
        return box(p, p.title, null, (b, r) -> b.setSingleChoiceItems(names, first, (d, i) -> {
            if (all.get(i).items != null || all.get(i).disabled) return;
            r.complete(p.confirm(all.get(i).id));
            d.dismiss();
        }));
    }
    private static void flat(ChoicePrompt.Choice[] in, List<ChoicePrompt.Choice> out) {
        for (ChoicePrompt.Choice c : in) {
            if (c.separator) continue;
            out.add(c);
            if (c.items != null) flat(c.items, out);
        }
    }

    @Override public GeckoResult<PromptResponse> onColorPrompt(GeckoSession s, ColorPrompt p) {
        EditText e = new EditText(main);
        e.setText(p.defaultValue);
        return box(p, "Pick a colour", "As a code, such as #ffb454", (b, r) -> b.setView(pad(e)).setPositiveButton("OK", (d, w) -> {
            String v = e.getText().toString().trim();
            r.complete(v.matches("#[0-9a-fA-F]{6}") ? p.confirm(v) : p.dismiss());
        }).setNegativeButton("Cancel", null));
    }

    @Override public GeckoResult<PromptResponse> onDateTimePrompt(GeckoSession s, DateTimePrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        Calendar c = Calendar.getInstance();
        String was = p.defaultValue == null ? "" : p.defaultValue;
        java.util.regex.Matcher day = java.util.regex.Pattern.compile("^(\\d{4})-(\\d{2})(?:-(\\d{2}))?").matcher(was), hour = java.util.regex.Pattern.compile("(\\d{2}):(\\d{2})").matcher(was);
        if (day.find()) c.set(Integer.parseInt(day.group(1)), Integer.parseInt(day.group(2)) - 1, day.group(3) == null ? 1 : Integer.parseInt(day.group(3)));
        if (hour.find()) { c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(hour.group(1))); c.set(Calendar.MINUTE, Integer.parseInt(hour.group(2))); }
        Runnable time = () -> {
            boolean[] set = {false};
            TimePickerDialog t = new TimePickerDialog(main, (v, h, m) -> {
                set[0] = true;
                String at = String.format(Locale.ROOT, "%02d:%02d", h, m);
                r.complete(p.confirm(p.type == DateTimePrompt.Type.TIME ? at : String.format(Locale.ROOT, "%tF", c) + "T" + at));
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true);
            t.setOnDismissListener(d -> { if (!set[0] && !p.isComplete()) r.complete(p.dismiss()); });
            t.show();
        };
        if (p.type == DateTimePrompt.Type.TIME) { time.run(); return r; }
        boolean[] set = {false};
        DatePickerDialog d = new DatePickerDialog(main, (v, y, m, x) -> {
            set[0] = true;
            c.set(y, m, x);
            if (p.type == DateTimePrompt.Type.DATETIME_LOCAL) { time.run(); return; }
            String out = String.format(Locale.ROOT, "%tF", c);
            if (p.type == DateTimePrompt.Type.MONTH) out = out.substring(0, 7);
            if (p.type == DateTimePrompt.Type.WEEK) {
                java.time.LocalDate l = java.time.LocalDate.of(y, m + 1, x);
                out = String.format(Locale.ROOT, "%04d-W%02d", l.get(java.time.temporal.IsoFields.WEEK_BASED_YEAR), l.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR));
            }
            r.complete(p.confirm(out));
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        d.setOnDismissListener(x -> { if (!set[0] && !p.isComplete()) r.complete(p.dismiss()); });
        d.show();
        return r;
    }

    @Override public GeckoResult<PromptResponse> onFilePrompt(GeckoSession s, FilePrompt p) {
        if (p.type == FilePrompt.Type.FOLDER) return GeckoResult.fromValue(p.dismiss());
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        List<String> kinds = new ArrayList<>();
        if (p.mimeTypes != null) for (String m : p.mimeTypes) {
            String k = m.trim().toLowerCase(Locale.ROOT);
            if (k.startsWith(".")) k = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(k.substring(1));
            if (k != null && k.contains("/")) kinds.add(k);
        }
        if (kinds.size() == 1) i.setType(kinds.get(0));
        else if (kinds.size() > 1) i.putExtra(Intent.EXTRA_MIME_TYPES, kinds.toArray(new String[0]));
        if (p.type == FilePrompt.Type.MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        main.ask(i, data -> {
            List<Uri> got = new ArrayList<>();
            if (data != null && data.getClipData() != null) for (int n = 0; n < data.getClipData().getItemCount(); n++) got.add(data.getClipData().getItemAt(n).getUri());
            else if (data != null && data.getData() != null) got.add(data.getData());
            if (got.isEmpty()) r.complete(p.dismiss());
            else if (p.type == FilePrompt.Type.MULTIPLE) r.complete(p.confirm(main, got.toArray(new Uri[0])));
            else r.complete(p.confirm(main, got.get(0)));
        });
        return r;
    }

    @Override public GeckoResult<PromptResponse> onSharePrompt(GeckoSession s, SharePrompt p) {
        String t = (p.text == null ? "" : p.text + " ") + (p.uri == null ? "" : p.uri);
        main.share(t.trim());
        return GeckoResult.fromValue(p.confirm(SharePrompt.Result.SUCCESS));
    }
}
