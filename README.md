# PyroSweep

Android app that finds and uninstalls ad-spamming junk apps: fake PDF readers,
"virus cleaners", and apps whose names start with `#`.

- Lists suspicious apps, newest first, with the reasons each was flagged
- Pre-ticks the likely junk; you choose what goes
- Android asks you to confirm every uninstall
- No internet permission, no ads, no third-party libraries
- Android 6.0 and newer

Detection goes by app names and warning signs, so check the list before uninstalling.

## Build

Needs JDK 17+ and the Android SDK (set `sdk.dir` in `local.properties`).

    ./gradlew testDebugUnitTest assembleRelease

The APK lands in `app/build/outputs/apk/release/`. It is signed with the local
debug key, which is fine for sideloading but not for the Play Store.

Detection rules: `app/src/main/java/com/adappremover/Classifier.java`
