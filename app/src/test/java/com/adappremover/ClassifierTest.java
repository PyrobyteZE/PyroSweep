package com.adappremover;

import static org.junit.Assert.*;
import org.junit.Test;

public class ClassifierTest {
    private static Classifier.Result check(String label, String pkg, String installer, boolean overlay) {
        Classifier.Info i = new Classifier.Info();
        i.label = label; i.pkg = pkg; i.installer = installer; i.overlay = overlay;
        return Classifier.classify(i);
    }
    private static final String PLAY = "com.android.vending";

    @Test public void junkIsPreselected() {
        assertTrue(check("PDF Reader Pro", "com.x.y", PLAY, true).preselect());
        assertTrue(check("Virus Cleaner", "com.x.y", PLAY, true).preselect());
        assertTrue(check("All Document Viewer", "com.x.y", null, false).preselect());
    }
    @Test public void quietPdfAppIsListedButNotTicked() {
        Classifier.Result r = check("My PDF", "com.x.y", PLAY, false);
        assertTrue(r.flagged());
        assertFalse(r.preselect());
    }
    @Test public void knownAppsTrustedOnlyFromStore() {
        assertFalse(check("Adobe Acrobat", "com.adobe.reader", PLAY, true).flagged());
        assertTrue(check("Adobe PDF", "com.adobe.reader", null, true).flagged());
    }
    @Test public void hashNamesArePreselected() {
        assertTrue(check("#Photos", "com.x.y", PLAY, false).preselect());
        assertTrue(check("\u200B #Photos", "com.x.y", PLAY, false).preselect());
        assertFalse(check("Learn C#", "com.x.y", PLAY, false).flagged());
    }
    @Test public void blankAndFakeSystemNamesArePreselected() {
        assertTrue(check(" \u200B", "com.x.y", PLAY, false).preselect());
        assertTrue(check("\u3164", "com.x.y", PLAY, false).preselect());
        assertTrue(check("Settings", "com.x.y", PLAY, false).preselect());
        assertFalse(check("Google Play services", "com.google.android.gms", PLAY, false).flagged());
        assertFalse(check("X", "com.x.y", PLAY, false).flagged());
    }
    @Test public void makerNames() {
        for (String p : new String[]{"com.samsung.android.app.notes", "com.sec.android.app.sbrowser",
                "com.google.android.apps.maps", "com.miui.gallery"})
            assertTrue(p, Classifier.hasMakerName(p));
        for (String p : new String[]{"com.whatsapp", "com.samsungfake.cleaner", "com.secure.vpn",
                "com.mint.game", "org.chess"})
            assertFalse(p, Classifier.hasMakerName(p));
    }
    @Test public void updateVersions() {
        assertTrue(Updater.isNewer("1.10", "1.9"));
        assertTrue(Updater.isNewer("2", "1.9.9"));
        assertFalse(Updater.isNewer("1.3", "1.3.0"));
        assertFalse(Updater.isNewer("1.2", "1.3"));
        assertEquals("1.4", Updater.versionFrom("https://github.com/a/b/releases/tag/v1.4"));
        assertNull(Updater.versionFrom("https://github.com/a/b/releases/tag/v1.4/../x"));
        assertNull(Updater.versionFrom("https://github.com/login"));
        assertNull(Updater.versionFrom(null));
    }
    @Test public void photoRecoveryApps() {
        for (String n : new String[]{"Photo Recovery", "Recover Deleted Photos", "Picture Retriever",
                "Photo & Video Recovery", "Deleted Photo Recovery 2026", "File Recovery",
                "Restore Pictures", "Retrieve my photos", "Undelete Photos"})
            assertEquals(n, "Photo / file recovery app", check(n, "com.x.y", PLAY, true).category);
        assertTrue(check("Photo Recovery", "com.x.y", PLAY, true).preselect());
        assertTrue(check("Gallery Pro", "com.x.photorecovery", PLAY, false).flagged());
        for (String n : new String[]{"Google Photos", "Photo Album", "Addiction Recovery",
                "Recovery Tracker", "Photo Restoration", "Gallery", "Restore"})
            assertFalse(n, check(n, "com.x.y", PLAY, true).flagged());
        assertFalse(check("DiskDigger photo recovery", "com.defianceds.diskdigger.photo", PLAY, true).flagged());
    }
    @Test public void knownAdMalware() {
        assertEquals(331, KnownBad.size());
        assertTrue(check("Nice Name", "com.apples.qrcreator", PLAY, false).preselect());
        assertFalse(check("Nice Name", "com.apples.qrcreator2", PLAY, false).flagged());
    }
    @Test public void everydayToolsListedOnlyWithSignsAndNeverTicked() {
        for (String n : new String[]{"QR Scanner", "Flashlight", "Alarm Clock", "4K Wallpapers", "File Manager"}) {
            assertFalse(n, check(n, "com.x.y", PLAY, false).flagged());
            assertTrue(n, check(n, "com.x.y", PLAY, true).flagged());
            assertFalse(n, check(n, "com.x.y", PLAY, true).preselect());
        }
    }
    @Test public void appThatHidItsIconIsListedNotTicked() {
        Classifier.Info i = new Classifier.Info();
        i.label = "Chess"; i.pkg = "com.x.y"; i.installer = PLAY; i.hiddenIcon = i.hidOwnIcon = true;
        assertTrue(Classifier.classify(i).flagged());
        assertFalse(Classifier.classify(i).preselect());
        i.label = "PDF Reader";
        assertTrue(Classifier.classify(i).preselect());
        i.maker = true;
        assertFalse(Classifier.classify(i).flagged());
    }
    @Test public void ordinaryAppsIgnored() {
        assertFalse(check("WhatsApp", "com.whatsapp", PLAY, true).flagged());
        assertFalse(check("Chess", "org.chess", null, false).flagged());
    }
}
