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
    @Test public void ordinaryAppsIgnored() {
        assertFalse(check("WhatsApp", "com.whatsapp", PLAY, true).flagged());
        assertFalse(check("Chess", "org.chess", null, false).flagged());
    }
}
