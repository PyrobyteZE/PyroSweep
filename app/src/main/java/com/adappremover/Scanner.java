package com.adappremover;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.os.Build;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Lists user-installed apps, newest first. Shared by the phone app and the USB tool. */
final class Scanner {
    static final class App {
        Classifier.Info info;
        Classifier.Result result;
        ApplicationInfo appInfo;
        long installed;
        boolean maker; // really from Samsung, Google or another phone maker
    }

    @SuppressLint("PackageManagerGetSignatures") // only compared with other apps on the phone
    @SuppressWarnings("deprecation")
    static List<App> scan(PackageManager pm, Set<String> admins, String accessibility,
            String notificationListeners) {
        Set<String> access = packages(accessibility), listeners = packages(notificationListeners);
        Set<String> launchable = launchable(pm, 0);
        // Also counts icons that are switched off, to spot apps that hid their own.
        Set<String> hasIcon = launchable(pm, PackageManager.GET_DISABLED_COMPONENTS);

        List<PackageInfo> installed = pm.getInstalledPackages(
                PackageManager.GET_PERMISSIONS | PackageManager.GET_SIGNATURES);
        // Keys that signed the maker's own built-in apps on this phone.
        Set<Signature> makerKeys = new HashSet<>();
        for (PackageInfo p : installed)
            if (p.applicationInfo != null && p.signatures != null
                    && (p.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    && Classifier.hasMakerName(p.packageName))
                makerKeys.addAll(Arrays.asList(p.signatures));

        List<App> out = new ArrayList<>();
        for (PackageInfo p : installed) {
            ApplicationInfo ai = p.applicationInfo;
            if (ai == null || (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    || p.packageName.equals("com.adappremover")) continue;
            List<String> perms = p.requestedPermissions == null
                    ? new ArrayList<>() : Arrays.asList(p.requestedPermissions);
            Classifier.Info i = new Classifier.Info();
            i.pkg = p.packageName;
            i.label = String.valueOf(pm.getApplicationLabel(ai));
            i.installer = installer(pm, p.packageName);
            i.overlay = perms.contains("android.permission.SYSTEM_ALERT_WINDOW");
            i.fullScreen = perms.contains("android.permission.USE_FULL_SCREEN_INTENT");
            i.notifications = listeners.contains(i.pkg);
            i.hiddenIcon = !launchable.contains(i.pkg);
            i.hidOwnIcon = i.hiddenIcon && hasIcon.contains(i.pkg) && ai.enabled;
            i.phoneState = perms.contains("android.permission.READ_PHONE_STATE");
            i.admin = admins.contains(i.pkg);
            i.accessibility = access.contains(i.pkg);
            App a = new App();
            a.info = i;
            a.appInfo = ai;
            a.installed = p.firstInstallTime;
            a.maker = Classifier.hasMakerName(i.pkg) && p.signatures != null
                    && p.signatures.length > 0
                    && makerKeys.containsAll(Arrays.asList(p.signatures));
            i.maker = a.maker;
            a.result = Classifier.classify(i);
            out.add(a);
        }
        // Newest first: the app that started the ads is usually a recent one.
        Collections.sort(out, (a, b) -> Long.compare(b.installed, a.installed));
        return out;
    }

    private static Set<String> launchable(PackageManager pm, int flags) {
        Set<String> out = new HashSet<>();
        for (ResolveInfo ri : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), flags))
            out.add(ri.activityInfo.packageName);
        return out;
    }

    /** Packages from a settings value such as "pkg/.Service:pkg2/.Other". */
    private static Set<String> packages(String setting) {
        Set<String> out = new HashSet<>();
        if (setting != null) for (String s : setting.split(":")) {
            ComponentName c = ComponentName.unflattenFromString(s.trim());
            if (c != null) out.add(c.getPackageName());
        }
        return out;
    }

    @SuppressWarnings("deprecation")
    private static String installer(PackageManager pm, String pkg) {
        try {
            return Build.VERSION.SDK_INT >= 30
                    ? pm.getInstallSourceInfo(pkg).getInstallingPackageName()
                    : pm.getInstallerPackageName(pkg);
        } catch (PackageManager.NameNotFoundException | IllegalArgumentException e) {
            return null;
        }
    }

    private Scanner() {}
}
