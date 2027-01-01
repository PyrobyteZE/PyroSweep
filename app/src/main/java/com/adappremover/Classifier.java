package com.adappremover;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Decides which apps to flag. No Android imports, so it can be unit tested. */
final class Classifier {
    private static final Pattern PDF =
            Pattern.compile("pdf|(document|docs?|docx) ?(reader|viewer|scanner)");
    private static final Pattern CLEANER = Pattern.compile(
            "virus|malware|cleaner|\\bclean(up|ing)?\\b|booster|\\bjunk\\b|phone master|"
            + "ram boost|battery saver|(mobile|phone) (security|guard|protect)");

    private static final String MEDIA =
            "(photo|picture|pic|image|video|gallery|album|media|file|data)s?";
    /** "restoration" is left out: those apps touch up old photos. */
    private static final String RECOVER =
            "(recover(y|er|ed|ing)?|retriev(e|er|al|ing)|undelete|restor(e|er|ing))";
    private static final Pattern PHOTO_RECOVERY = Pattern.compile(
            "\\b" + MEDIA + "( ?(&|and|,)? ?" + MEDIA + ")* ?" + RECOVER + "\\b"
            + "|\\b" + RECOVER + " ?(my |all |your )?((deleted|lost|old) ?)?" + MEDIA + "\\b"
            + "|\\bdeleted ?" + MEDIA + "\\b");
    /**
     * Everyday tools that ad apps often pose as. Most are harmless, so they are only listed
     * when there is also a strong warning sign, and never ticked automatically.
     */
    private static final Pattern DISGUISE = Pattern.compile(
            "\\b(qr ?code|qr|barcode|flash ?light|torch|wallpapers?|volume ?booster|"
            + "(charging|battery) ?animation|emoji|keyboard|fonts?|launcher|weather|alarm|"
            + "clock|calendar|notes?|notepad|file ?manager|caller ?id|call ?(screen|recorder)|"
            + "ringtones?|screen ?(mirror(ing)?|cast)|cast to tv|expenses?|compass|translator|"
            + "step ?counter|pedometer|(water|drink) ?(reminder|tracker)|health|blood ?pressure|"
            + "heart ?rate|horoscope|photo ?editor|beauty ?camera|(fast|super) ?messenger)\\b");
    private static final Pattern HASH_NAME =
            Pattern.compile("^[\\s\\p{Z}\\p{C}]*[#\uFF03]");

    /** Nothing but spaces, dots or characters that draw as blank. */
    private static final Pattern BLANK_NAME =
            Pattern.compile("^[\\s\\p{Z}\\p{C}.\u2800\u3164\u115F\u1160]*$");
    private static final Set<String> SYSTEM_NAMES = new HashSet<>(Arrays.asList(
            "settings", "system", "system update", "system service", "system services",
            "system ui", "android system", "software update", "google play store",
            "play store", "google play services", "google services"));

    /** Well-known apps, left alone only when an official store installed them. */
    private static final Set<String> KNOWN_GOOD = new HashSet<>(Arrays.asList(
            "com.adobe.reader", "com.adobe.scan.android", "com.foxit.mobile.pdf.lite",
            "com.microsoft.office.officehubrow", "com.microsoft.scmx",
            "com.google.android.apps.pdfviewer", "com.google.android.apps.nbu.files",
            "org.malwarebytes.antimalware", "com.bitdefender.security",
            "com.bitdefender.antivirus", "com.eset.ems2.gp", "com.kms.free",
            "com.symantec.mobilesecurity", "com.wsandroid.suite", "com.sophos.smsec",
            "com.avast.android.mobilesecurity", "com.antivirus", "com.lookout",
            "com.defianceds.diskdigger.photo"));
    private static final Set<String> STORES = new HashSet<>(Arrays.asList(
            "com.android.vending", "com.sec.android.app.samsungapps",
            "com.amazon.venezia", "com.huawei.appmarket", "com.xiaomi.mipicks"));

    private static final Pattern MAKER = Pattern.compile("^(com\\.(samsung|sec|google|android|"
            + "motorola|lge|huawei|hihonor|xiaomi|miui|mi|oneplus|oplus|coloros|heytap|oppo|realme|"
            + "vivo|bbk|sonymobile|sonyericsson|htc|asus|lenovo|tcl|tct|zte|nothing|hmdglobal|"
            + "transsion|amazon)|android|org\\.codeaurora|com\\.qualcomm|com\\.mediatek)(\\..*)?$");

    /** Named like a phone maker's app. Names can be faked, so Scanner checks the signature too. */
    static boolean hasMakerName(String pkg) { return MAKER.matcher(pkg).matches(); }

    static final class Info {
        String pkg = "", label = "", installer;
        boolean overlay, fullScreen, notifications, phoneState, maker, hidOwnIcon, hiddenIcon, admin, accessibility;
    }

    static final class Result {
        String category;                       // null = not a suspicious kind of app
        final List<String> signs = new ArrayList<>();
        boolean trusted;
        boolean flagged() { return !trusted && (category != null || hidden); }
        boolean preselect() { return !trusted && !weak && category != null && !signs.isEmpty(); }
        private boolean hidden, weak; // weak = worth a look, not enough to tick
    }

    static Result classify(Info i) {
        Result r = new Result();
        String text = (i.label + " " + i.pkg.replace('.', ' ').replace('_', ' '))
                .toLowerCase(Locale.ROOT);
        if (CLEANER.matcher(text).find()) r.category = "Virus scanner / cleaner";
        else if (PHOTO_RECOVERY.matcher(text).find()) r.category = "Photo / file recovery app";
        else if (PDF.matcher(text).find()) r.category = "PDF / document app";

        // Ad apps often use a leading # (or full-width #), sometimes after invisible characters.
        boolean hash = HASH_NAME.matcher(i.label).find();
        if (hash && r.category == null) r.category = "Name starts with #";

        boolean fromStore = i.installer != null && STORES.contains(i.installer);
        r.trusted = i.maker || fromStore && KNOWN_GOOD.contains(i.pkg);

        if (r.category == null && (i.overlay || i.hiddenIcon || i.admin || i.accessibility)
                && DISGUISE.matcher(text).find()) {
            r.category = "Everyday tool with warning signs";
            r.weak = true;
        }
        if (r.category == null && i.hidOwnIcon) {
            r.category = "Hides its icon";
            r.weak = true;
        }
        if (KnownBad.contains(i.pkg)) {
            r.category = "Known ad malware";
            r.weak = r.trusted = false;
            r.signs.add("on Bitdefender's list of ad-fraud apps");
        }

        boolean blank = BLANK_NAME.matcher(i.label).matches();
        if (blank) r.category = "Blank name";
        boolean fake = SYSTEM_NAMES.contains(i.label.trim().toLowerCase(Locale.ROOT))
                && !i.pkg.startsWith("com.google.") && !i.pkg.startsWith("com.android.");
        if (fake) r.category = "Pretends to be a system app";

        if (blank) r.signs.add("hides its name");
        if (fake) r.signs.add("uses a system app's name");
        if (hash) r.signs.add("name starts with #, common for ad apps");
        if (i.overlay) r.signs.add("asks to draw over other apps");
        if (i.fullScreen) r.signs.add("asks to show full-screen pop-ups");
        if (i.notifications) r.signs.add("can read your notifications");
        if (i.overlay && i.phoneState) r.signs.add("could show ads after phone calls");
        if (i.hidOwnIcon) r.signs.add("has turned off its own icon");
        else if (i.hiddenIcon) r.signs.add("has no icon in the app list");
        if (i.admin) r.signs.add("is a device admin (blocks uninstall)");
        if (i.accessibility) r.signs.add("can control the screen (accessibility)");
        if (!fromStore) r.signs.add("not installed from an app store");
        // Odd enough to show even when the name looks innocent.
        r.hidden = i.hiddenIcon && i.overlay && !fromStore;
        return r;
    }

    private Classifier() {}
}
