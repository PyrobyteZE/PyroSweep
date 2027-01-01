package com.adappremover;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int REQ_UNINSTALL = 1;

    private static final class Row {
        final Scanner.App app;
        final String pkg, label;
        final Drawable icon;
        boolean kept;
        Row(Scanner.App a, Drawable icon, boolean kept) {
            app = a; pkg = a.info.pkg; label = a.info.label;
            this.icon = icon; this.kept = kept;
        }
        boolean flagged() { return !kept && app.result.flagged(); }
        boolean preselect() { return !kept && app.result.preselect(); }
    }

    private final List<Row> all = new ArrayList<>();
    private final List<Row> shown = new ArrayList<>();
    private final Set<String> selected = new HashSet<>();
    private final ArrayDeque<Row> queue = new ArrayDeque<>();
    private Row current;
    private int removed;
    private String query = "";
    private SharedPreferences prefs;
    private boolean showAll, firstScan = true;
    private int scanId;
    private TextView status;
    private Button remove, tick, update;
    private final Adapter adapter = new Adapter();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("prefs", MODE_PRIVATE);
        if (state != null && state.getStringArrayList("selected") != null) {
            selected.addAll(state.getStringArrayList("selected"));
            firstScan = false; // don't re-tick what the user already unticked
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);

        TextView title = new TextView(this);
        title.setText("PyroSweep");
        title.setTextSize(24);
        title.setTextColor(textColor());
        title.setPadding(dp(16), dp(16), dp(16), 0);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(15);
        status.setPadding(dp(16), dp(4), dp(16), dp(4));
        root.addView(status);

        update = new Button(this);
        update.setVisibility(View.GONE);
        LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(-1, dp(52));
        up.setMargins(dp(12), dp(4), dp(12), dp(4));
        root.addView(update, up);

        CheckBox toggle = new CheckBox(this);
        toggle.setText("List all non-system apps");
        toggle.setOnCheckedChangeListener((b, on) -> { showAll = on; refresh(); });
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, dp(48));
        tp.leftMargin = dp(12);
        root.addView(toggle, tp);

        EditText search = new EditText(this);
        search.setHint("Search all apps");
        search.setSingleLine(true);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                refresh();
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(48));
        sp.setMargins(dp(12), 0, dp(12), 0);
        root.addView(search, sp);

        LinearLayout bar = new LinearLayout(this);
        tick = new Button(this, null, android.R.attr.borderlessButtonStyle);
        tick.setOnClickListener(v -> tickAll());
        bar.addView(tick, new LinearLayout.LayoutParams(0, dp(48), 1));
        root.addView(bar);

        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            String pkg = shown.get(pos).pkg;
            if (!selected.remove(pkg)) selected.add(pkg);
            refresh();
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            rowMenu(shown.get(pos));
            return true;
        });
        root.setFocusableInTouchMode(true); // keep the keyboard closed until search is tapped
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        remove = new Button(this);
        remove.setTextSize(18);
        remove.setOnClickListener(v -> startRemoving());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(60));
        bp.setMargins(dp(12), dp(8), dp(12), dp(8));
        root.addView(remove, bp);
        setContentView(root);
        checkForUpdate();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (!firstScan) out.putStringArrayList("selected", new ArrayList<>(selected));
    }

    @Override protected void onResume() {
        super.onResume();
        if (current == null) scan();
    }

    private void scan() {
        final int id = ++scanId;
        if (all.isEmpty()) status.setText("Scanning…");
        remove.setEnabled(false);
        new Thread(() -> {
            List<Row> found = loadApps();
            runOnUiThread(() -> {
                if (id != scanId || isDestroyed()) return;
                all.clear();
                all.addAll(found);
                Set<String> present = new HashSet<>();
                for (Row r : all) {
                    present.add(r.pkg);
                    if (firstScan && r.preselect()) selected.add(r.pkg);
                }
                selected.retainAll(present);
                firstScan = false;
                refresh();
            });
        }).start();
    }

    private List<Row> loadApps() {
        Set<String> admins = new HashSet<>();
        List<ComponentName> active =
                ((DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE)).getActiveAdmins();
        if (active != null) for (ComponentName c : active) admins.add(c.getPackageName());
        Set<String> kept = prefs.getStringSet("keep", new HashSet<>());
        List<Row> out = new ArrayList<>();
        PackageManager pm = getPackageManager();
        for (Scanner.App a : Scanner.scan(pm, admins,
                Settings.Secure.getString(getContentResolver(), "enabled_accessibility_services"),
                Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners")))
            out.add(new Row(a, pm.getApplicationIcon(a.appInfo), kept.contains(a.info.pkg)));
        return out;
    }

    private void refresh() {
        if (remove == null) return;
        shown.clear();
        int flagged = 0, others = 0, makers = 0;
        for (Row r : all) {
            if (r.flagged()) flagged++;
            if (r.app.maker) makers++; else others++;
            // Without a search, selected apps always stay visible. Every removal is also
            // confirmed by name, so nothing goes unseen.
            if (query.isEmpty() ? showAll && !r.app.maker || r.flagged() || selected.contains(r.pkg)
                    : r.label.toLowerCase(Locale.ROOT).contains(query) || r.pkg.contains(query))
                shown.add(r);
        }
        if (showAll) status.setText(others + " non-system apps, " + flagged + " flagged."
                + (makers == 0 ? "" : " " + makers
                + " from Samsung, Google or another phone maker hidden; search to find them."));
        else if (!all.isEmpty() || !firstScan) status.setText(flagged == 0
                ? "No suspicious apps found."
                : flagged + " to check. Untick anything you want to keep.");
        remove.setText(selected.isEmpty() ? "Nothing selected" : "Uninstall " + selected.size());
        remove.setEnabled(!selected.isEmpty());
        tick.setText(selected.isEmpty() ? "Tick all flagged" : "Untick all");
        tick.setEnabled(flagged > 0 || !selected.isEmpty());
        adapter.notifyDataSetChanged();
    }

    /** Ticks flagged apps only, so one tap can never select everything on the phone. */
    private void tickAll() {
        if (selected.isEmpty()) {
            for (Row r : all) if (r.flagged()) selected.add(r.pkg);
        } else selected.clear();
        refresh();
    }

    private void rowMenu(Row r) {
        new AlertDialog.Builder(this).setTitle(r.label)
                .setItems(new String[]{r.kept ? "Stop keeping this app" : "Keep: don't flag this app",
                        "Open app settings"}, (d, which) -> {
                    if (which == 1) {
                        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + r.pkg)));
                        return;
                    }
                    r.kept = !r.kept;
                    Set<String> keep = new HashSet<>(prefs.getStringSet("keep", new HashSet<>()));
                    if (r.kept) { keep.add(r.pkg); selected.remove(r.pkg); } else keep.remove(r.pkg);
                    prefs.edit().putStringSet("keep", keep).apply();
                    refresh();
                }).show();
    }

    private void checkForUpdate() {
        new Thread(() -> {
            try {
                String current = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                String newer = Updater.check(current);
                if (newer != null) runOnUiThread(() -> offerUpdate(newer));
            } catch (IOException | RuntimeException | PackageManager.NameNotFoundException e) {
                // Offline or GitHub unreachable: everything else works without it.
            }
        }).start();
    }

    private void offerUpdate(String version) {
        update.setText("Update to " + version);
        update.setEnabled(true);
        update.setVisibility(View.VISIBLE);
        update.setOnClickListener(v -> {
            update.setEnabled(false);
            update.setText("Downloading " + version + "…");
            new Thread(() -> {
                String error = null;
                try {
                    Updater.install(getApplicationContext(), version);
                } catch (IOException | RuntimeException e) {
                    error = "Update failed: " + e.getMessage();
                }
                String message = error;
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                    offerUpdate(version); // can be tapped again if cancelled
                });
            }).start();
        });
    }

    private void startRemoving() {
        if (current != null) return;
        queue.clear();
        removed = 0;
        for (Row r : all) if (selected.contains(r.pkg)) queue.add(r);
        next();
    }

    private void next() {
        current = queue.poll();
        if (current == null) {
            Toast.makeText(this, "Removed " + removed + " app(s)", Toast.LENGTH_LONG).show();
            scan();
            return;
        }
        if (current.app.info.admin) askDisableAdmin(current);
        else uninstall(current);
    }

    private void askDisableAdmin(Row r) {
        new AlertDialog.Builder(this)
                .setTitle(r.label + " is blocking removal")
                .setMessage("It is a device admin app. Open Security settings, find "
                        + "\"Device admin apps\", turn it off, then come back and uninstall it.")
                .setPositiveButton("Open settings", (d, w) -> {
                    queue.clear();
                    current = null;
                    open(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                })
                .setNegativeButton("Skip", (d, w) -> next())
                .setCancelable(false)
                .show();
    }

    @SuppressWarnings("deprecation")
    private void uninstall(Row r) {
        Intent i = new Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:" + r.pkg))
                .putExtra(Intent.EXTRA_RETURN_RESULT, true);
        try {
            startActivityForResult(i, REQ_UNINSTALL);
        } catch (ActivityNotFoundException e) {
            queue.clear();
            current = null;
            open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + r.pkg)));
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_UNINSTALL || current == null) return;
        // Check the phone itself instead of trusting the result code.
        if (!isInstalled(current.pkg)) {
            removed++;
            selected.remove(current.pkg);
        }
        next();
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Open Settings by hand", Toast.LENGTH_LONG).show();
            scan();
        }
    }

    private int textColor() {
        TypedValue v = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.textColorPrimary, v, true);
        return getColor(v.resourceId);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int pos, View v, ViewGroup parent) {
            LinearLayout row = (LinearLayout) v;
            if (row == null) {
                row = new LinearLayout(MainActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(10), dp(16), dp(10));
                CheckBox box = new CheckBox(MainActivity.this);
                box.setClickable(false);
                box.setFocusable(false);
                row.addView(box);
                row.addView(new ImageView(MainActivity.this),
                        new LinearLayout.LayoutParams(dp(40), dp(40)));
                TextView t = new TextView(MainActivity.this);
                t.setPadding(dp(12), 0, 0, 0);
                t.setTextColor(textColor());
                row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            }
            Row r = shown.get(pos);
            ((CheckBox) row.getChildAt(0)).setChecked(selected.contains(r.pkg));
            ((ImageView) row.getChildAt(1)).setImageDrawable(r.icon);
            StringBuilder s = new StringBuilder(r.label).append("\nInstalled ")
                    .append(DateFormat.getDateInstance().format(new Date(r.app.installed)));
            if (r.kept) s.append("\nYou chose to keep this app");
            else if (r.app.result.trusted) s.append("\nWell-known app");
            else if (r.app.result.category != null) s.append("\n").append(r.app.result.category);
            for (String sign : r.app.result.signs) s.append("\n• ").append(sign);
            ((TextView) row.getChildAt(2)).setText(s);
            return row;
        }
    }
}
