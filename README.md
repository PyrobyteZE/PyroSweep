# PyroSweep

Removes ad-spamming junk apps from Android phones: fake PDF readers, "virus cleaners",
photo recovery apps, apps whose names start with `#`, blank names, and apps posing as system apps.
No root. MIT licensed.

Everyday tools that ad apps often pose as (QR scanners, flashlights, wallpapers, alarm clocks
and so on) are listed only if they also show a strong warning sign, and are never pre-ticked.
Known "Vapor" ad-fraud apps are matched by ID, using hashes made from
[Bitdefender's published list](https://github.com/bitdefender/malware-ioc).

Detection goes by app names and warning signs, so check the list before uninstalling.

## USB tool: clean a phone from a computer

Removes everything you tick after one confirmation. Nothing is installed on the phone.

You need Python 3.7+, `adb` (Android platform-tools), and `PyroSweep.apk` from the
releases page in the same folder as `pyrosweep.py`.

1. On the phone: Settings > About phone > tap **Build number** 7 times, then
   Settings > Developer options > turn on **USB debugging**
2. Plug it in and tap **Allow** on the phone
3. Run `./pyrosweep.py` (`--list` only shows flagged apps, `--apps` only
   lists all non-system apps)
4. When finished, turn USB debugging off again

Device admin apps must be turned off in Settings first; the tool tells you when.

## Phone app: without a computer

Install `PyroSweep.apk` (Android 6.0 and newer). It finds the same apps, but Android asks
about each uninstall. It has search, tick/untick all, dark mode, a keep list
(long-press an app), and a list of all non-system apps, which leaves out apps really
made by Samsung, Google or another phone maker (checked by signature, not just name). No ads, no third-party libraries.

It checks this repo's releases when opened and offers an **Update** button if there is a
newer one. That is its only use of the internet; nothing about the phone is sent.

## Build

Needs JDK 17+ and the Android SDK (set `sdk.dir` in `local.properties`).

    ./gradlew testDebugUnitTest assembleRelease

The APK lands in `app/build/outputs/apk/release/`. It is signed with the local
debug key, which is fine for sideloading but not for the Play Store.

Detection rules: `app/src/main/java/com/adappremover/Classifier.java`
