package com.adappremover;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Updates from this project's GitHub releases. Android only accepts the update if it is
 * signed with the same key as the installed app, so a swapped file is refused.
 */
final class Updater {
    private static final String RELEASES = "https://github.com/PyrobyteZE/PyroSweep/releases/";
    private static final long MAX_BYTES = 50L * 1024 * 1024;

    /** Returns the newer version, such as "1.4", or null if this one is current. */
    static String check(String current) throws IOException {
        HttpURLConnection c = open(RELEASES + "latest");
        try {
            c.setInstanceFollowRedirects(false); // the redirect itself names the newest version
            c.setRequestMethod("HEAD");
            c.getResponseCode();
            String latest = versionFrom(c.getHeaderField("Location"));
            return latest != null && isNewer(latest, current) ? latest : null;
        } finally {
            c.disconnect();
        }
    }

    static String versionFrom(String location) {
        if (location == null) return null;
        Matcher m = Pattern.compile("/releases/tag/v(\\d{1,6}(?:\\.\\d{1,6}){0,3})$").matcher(location);
        return m.find() ? m.group(1) : null;
    }

    static boolean isNewer(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? Integer.parseInt(x[i]) : 0;
            int q = i < y.length ? Integer.parseInt(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    /** Downloads the release and hands it to Android, which asks the user to confirm. */
    static void install(Context ctx, String version) throws IOException {
        PackageInstaller installer = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ctx.getPackageName()); // can only ever replace this app
        int id = installer.createSession(params);
        boolean done = false;
        try (PackageInstaller.Session session = installer.openSession(id)) {
            HttpURLConnection c = open(RELEASES + "download/v" + version + "/PyroSweep.apk");
            try {
                if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
                long expected = c.getContentLength(), total = 0;
                try (InputStream in = c.getInputStream();
                     OutputStream out = session.openWrite("update", 0, -1)) {
                    byte[] buf = new byte[65536];
                    for (int n; (n = in.read(buf)) != -1; ) {
                        if ((total += n) > MAX_BYTES) throw new IOException("File too large");
                        out.write(buf, 0, n);
                    }
                    session.fsync(out);
                }
                if (expected >= 0 && total != expected) throw new IOException("Download cut short");
            } finally {
                c.disconnect();
            }
            int flags = PendingIntent.FLAG_UPDATE_CURRENT
                    | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            session.commit(PendingIntent.getBroadcast(ctx, id,
                    new Intent(ctx, Result.class), flags).getIntentSender());
            done = true;
        } finally {
            if (!done) installer.abandonSession(id);
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        return c;
    }

    /** Android reports back here. Not exported, so other apps can't send it anything. */
    public static final class Result extends BroadcastReceiver {
        @SuppressWarnings("deprecation")
        @Override public void onReceive(Context ctx, Intent i) {
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else if (status != PackageInstaller.STATUS_SUCCESS
                    && status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                Toast.makeText(ctx, "Update failed: "
                        + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), Toast.LENGTH_LONG).show();
            }
        }
    }

    private Updater() {}
}
