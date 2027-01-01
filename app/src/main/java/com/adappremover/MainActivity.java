package com.adappremover;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int REQ_UNINSTALL = 1;

    private static final class Row {
        String pkg, label;
        Drawable icon;
        long installed;
        boolean admin;
        Classifier.Result result;
    }

    private final List<Row> all = new ArrayList<>();
    private final List<Row> shown = new ArrayList<>();
    private final Set<String> selected = new HashSet<>();
    private final ArrayDeque<Row> queue = new ArrayDeque<>();
    private Row current;
    private int removed;
    private boolean showAll, firstScan = true;
    private int scanId;
    private TextView status;
    private Button remove;
    private final Adapter adapter = new Adapter();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);

        TextView title = new TextView(this);
        title.setText("PyroSweep");
        title.setTextSize(24);
        title.setTextColor(Color.BLACK);
        title.setPadding(dp(16), dp(16), dp(16), 0);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(15);
        status.setPadding(dp(16), dp(4), dp(16), dp(4));
        root.addView(status);

        CheckBox toggle = new CheckBox(this);
        toggle.setText("Show every app I installed");
        toggle.setOnCheckedChangeListener((b, on) -> { showAll = on; refresh(); });
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, dp(48));
        tp.leftMargin = dp(12);
        root.addView(toggle, tp);

        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            String pkg = shown.get(pos).pkg;
            if (!selected.remove(pkg)) selected.add(pkg);
            refresh();
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        remove = new Button(this);
        remove.setTextSize(18);
        remove.setOnClickListener(v -> startRemoving());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(60));
        bp.setMargins(dp(12), dp(8), dp(12), dp(8));
        root.addView(remove, bp);
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        if (current == null) scan();
    }

    private void scan() {
        final int id = ++scanId;
        if (firstScan) status.setText("Scanning…");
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
                    if (firstScan && r.result.preselect()) selected.add(r.pkg);
                }
                selected.retainAll(present);
                firstScan = false;
                refresh();
            });
        }).start();
    }

    private List<Row> loadApps() {
        PackageManager pm = getPackageManager();
        Set<String> admins = new HashSet<>();
        List<ComponentName> active =
                ((DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE)).getActiveAdmins();
        if (active != null) for (ComponentName c : active) admins.add(c.getPackageName());

        Set<String> access = new HashSet<>();
        for (AccessibilityServiceInfo s :
                ((AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE))
                        .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK))
            access.add(s.getResolveInfo().serviceInfo.packageName);

        Set<String> launchable = new HashSet<>();
        for (ResolveInfo ri : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
            launchable.add(ri.activityInfo.packageName);

        List<Row> out = new ArrayList<>();
        for (PackageInfo p : pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)) {
            ApplicationInfo ai = p.applicationInfo;
            if (ai == null || (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    || p.packageName.equals(getPackageName())) continue;
            Classifier.Info i = new Classifier.Info();
            i.pkg = p.packageName;
            i.label = String.valueOf(pm.getApplicationLabel(ai));
            i.installer = installer(pm, p.packageName);
            i.overlay = p.requestedPermissions != null && Arrays.asList(p.requestedPermissions)
                    .contains("android.permission.SYSTEM_ALERT_WINDOW");
            i.hiddenIcon = !launchable.contains(p.packageName);
            i.admin = admins.contains(p.packageName);
            i.accessibility = access.contains(p.packageName);

            Row r = new Row();
            r.pkg = i.pkg;
            r.label = i.label;
            r.icon = pm.getApplicationIcon(ai);
            r.installed = p.firstInstallTime;
            r.admin = i.admin;
            r.result = Classifier.classify(i);
            out.add(r);
        }
        // Newest first: the app that started the ads is usually a recent one.
        Collections.sort(out, (a, b) -> Long.compare(b.installed, a.installed));
        return out;
    }

    private static String installer(PackageManager pm, String pkg) {
        try {
            return Build.VERSION.SDK_INT >= 30
                    ? pm.getInstallSourceInfo(pkg).getInstallingPackageName()
                    : pm.getInstallerPackageName(pkg);
        } catch (PackageManager.NameNotFoundException | IllegalArgumentException e) {
            return null;
        }
    }

    private void refresh() {
        shown.clear();
        int flagged = 0;
        for (Row r : all) {
            if (r.result.flagged()) flagged++;
            // Selected apps always stay visible, so nothing is removed unseen.
            if (showAll || r.result.flagged() || selected.contains(r.pkg)) shown.add(r);
        }
        if (!firstScan) status.setText(flagged == 0
                ? "No suspicious apps found."
                : flagged + " to check. Untick anything you want to keep.");
        remove.setText(selected.isEmpty() ? "Nothing selected" : "Uninstall " + selected.size());
        remove.setEnabled(!selected.isEmpty());
        adapter.notifyDataSetChanged();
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
        if (current.admin) askDisableAdmin(current);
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
                t.setTextColor(Color.BLACK);
                row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            }
            Row r = shown.get(pos);
            ((CheckBox) row.getChildAt(0)).setChecked(selected.contains(r.pkg));
            ((ImageView) row.getChildAt(1)).setImageDrawable(r.icon);
            StringBuilder s = new StringBuilder(r.label).append("\nInstalled ")
                    .append(DateFormat.getDateInstance().format(new Date(r.installed)));
            if (r.result.trusted) s.append("\nWell-known app");
            else if (r.result.category != null) s.append("\n").append(r.result.category);
            for (String sign : r.result.signs) s.append("\n• ").append(sign);
            ((TextView) row.getChildAt(2)).setText(s);
            return row;
        }
    }
}
