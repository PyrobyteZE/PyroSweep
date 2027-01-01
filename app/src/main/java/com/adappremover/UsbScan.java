package com.adappremover;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Run by pyrosweep.py over USB with app_process, so nothing is installed. Only reads; prints JSON. */
public final class UsbScan {
    @SuppressLint({"PrivateApi", "DiscouragedPrivateApi"})
    public static void main(String[] args) {
        try {
            Looper.prepareMainLooper();
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("systemMain").invoke(null);
            Context ctx = (Context) at.getMethod("getSystemContext").invoke(thread);

            JSONArray out = new JSONArray();
            for (Scanner.App a : Scanner.scan(ctx.getPackageManager(),
                    admins(run("dumpsys", "device_policy")),
                    run("settings", "get", "secure", "enabled_accessibility_services"),
                    run("settings", "get", "secure", "enabled_notification_listeners"))) {
                out.put(new JSONObject().put("pkg", a.info.pkg).put("label", a.info.label)
                        .put("installed", a.installed).put("admin", a.info.admin)
                        .put("maker", a.maker)
                        .put("category", a.result.category).put("trusted", a.result.trusted)
                        .put("flagged", a.result.flagged()).put("tick", a.result.preselect())
                        .put("signs", new JSONArray(a.result.signs)));
            }
            System.out.println("PYROSWEEP" + out);
            System.out.flush();
            System.exit(0);
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(1);
        }
    }

    /** Admin components are listed as "  pkg/class:" in the enabled admins sections. */
    private static Set<String> admins(String dump) {
        Set<String> out = new HashSet<>();
        boolean in = false;
        Pattern comp = Pattern.compile("^\\s+([A-Za-z0-9_.]+)/[A-Za-z0-9_.$]+:\\s*$");
        for (String line : dump.split("\n")) {
            if (line.contains("Enabled Device Admins")) { in = true; continue; }
            Matcher m = comp.matcher(line);
            if (in && m.matches()) out.add(m.group(1));
        }
        return out;
    }

    private static String run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        p.getOutputStream().close();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        InputStream in = p.getInputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) != -1; ) b.write(buf, 0, n);
        p.waitFor();
        return b.toString("UTF-8");
    }

    private UsbScan() {}
}
