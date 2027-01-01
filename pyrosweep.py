#!/usr/bin/env python3
"""PyroSweep USB: find and remove ad-spamming apps from a plugged-in Android phone.

No root, and nothing is installed on the phone. Needs adb, and USB debugging on the phone.
"""
import argparse, datetime, json, os, re, shutil, subprocess, sys

REMOTE = "/data/local/tmp/pyrosweep.apk"
PKG = re.compile(r"[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)*")


def find_apk():
    here = os.path.dirname(os.path.abspath(__file__))
    for p in ("PyroSweep.apk", "app/build/outputs/apk/release/app-release.apk"):
        if os.path.exists(os.path.join(here, p)):
            return os.path.join(here, p)
    sys.exit("PyroSweep.apk must be in the same folder as this script.")


def adb(serial, *args, timeout=60):
    try:
        r = subprocess.run(["adb", "-s", serial, *args], stdin=subprocess.DEVNULL,
                           stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=timeout)
    except subprocess.TimeoutExpired:
        sys.exit("The phone stopped responding. Unplug it, plug it back in and try again.")
    return r.returncode, r.stdout.decode("utf-8", "replace").strip()


def pick_phone(wanted):
    out = subprocess.run(["adb", "devices"], capture_output=True, text=True).stdout
    phones = [l.split("\t") for l in out.splitlines() if "\t" in l]
    if wanted:
        phones = [p for p in phones if p[0] == wanted]
    if not phones:
        sys.exit("No phone found. Plug it in and turn on USB debugging:\n"
                 "  Settings > About phone > tap Build number 7 times\n"
                 "  Settings > Developer options > USB debugging")
    if len(phones) > 1:
        sys.exit("More than one phone is plugged in. Unplug the others, or choose one:\n"
                 + "\n".join("  pyrosweep.py -s " + p[0] for p in phones))
    serial, state = phones[0]
    if state == "unauthorized":
        sys.exit("Unlock the phone, tap Allow on the USB debugging message, then run this again.")
    if state != "device":
        sys.exit(f"The phone is not ready ({state}). Unplug it and plug it back in.")
    return serial


def scan(serial):
    _, out = adb(serial, "shell", f"CLASSPATH={REMOTE} app_process / com.adappremover.UsbScan")
    for line in out.splitlines():
        if line.startswith("PYROSWEEP"):
            return [a for a in json.loads(line[9:]) if PKG.fullmatch(a["pkg"])]
    sys.exit("Could not scan this phone:\n" + clean(out[-800:]))


def clean(s):
    """App names come from untrusted apps: drop characters that could mess with the terminal."""
    return "".join(c if c.isprintable() else " " for c in s).strip() or "(blank name)"


def show(apps, ticked):
    for n, a in enumerate(apps, 1):
        day = datetime.date.fromtimestamp(a["installed"] / 1000)
        print(f"\n [{'x' if a['pkg'] in ticked else ' '}] {n:>2}. {clean(a['label'])}  ({a['pkg']})")
        kind = "Well-known app" if a["trusted"] else a.get("category")
        print("         " + "; ".join(filter(None, [f"installed {day}", kind, *a["signs"]])))


def choose(every):
    """Returns the apps to remove, or an empty list."""
    ticked = {a["pkg"] for a in every if a["tick"]}
    everything = makers = False
    hidden = sum(a["maker"] and not a["flagged"] for a in every)
    while True:
        apps = [a for a in every if everything and (makers or not a["maker"])
                or a["flagged"] or a["pkg"] in ticked]
        show(apps, ticked)
        if not apps:
            print("\nNo suspicious apps found.")
        if everything and hidden and not makers:
            print(f"\n{hidden} from Samsung, Google or another phone maker hidden. m = show them")
        print(f"\n{len(ticked)} ticked. Numbers = tick/untick, a = all non-system apps on/off, "
              "r = remove ticked, q = quit")
        cmd = input("> ").strip().lower()
        if cmd == "q":
            return []
        if cmd == "a":
            everything, makers = not everything, False
        elif cmd == "m":
            everything = makers = True
        elif cmd == "r":
            picked = [a for a in every if a["pkg"] in ticked]
            if not picked:
                print("Nothing is ticked.")
                continue
            print("\nThese apps and their data will be deleted. This can't be undone:")
            for a in picked:
                print(f"  - {clean(a['label'])}  ({a['pkg']})")
            if input("Type yes to remove them: ").strip().lower() == "yes":
                return picked
        else:
            for n in re.findall(r"\d+", cmd):
                if 1 <= int(n) <= len(apps):
                    ticked ^= {apps[int(n) - 1]["pkg"]}


def main():
    ap = argparse.ArgumentParser(description="Remove ad-spamming apps from a phone over USB.")
    ap.add_argument("-s", metavar="SERIAL", help="which phone, if several are plugged in")
    ap.add_argument("--list", action="store_true", help="only show what was found")
    ap.add_argument("--apps", action="store_true", help="only list all non-system apps")
    args = ap.parse_args()
    if not shutil.which("adb"):
        sys.exit("adb is missing. Install Android platform-tools first.")
    serial = pick_phone(args.s)
    print("Phone:", clean(adb(serial, "shell", "getprop ro.product.model")[1]), "- scanning...")
    code, out = adb(serial, "push", find_apk(), REMOTE)
    if code:
        sys.exit("Could not copy the scanner to the phone: " + clean(out))
    try:
        every = scan(serial)
        if args.list or args.apps:
            show([a for a in every if a["flagged"] or args.apps and not a["maker"]], {a["pkg"] for a in every if a["tick"]})
            return
        picked = choose(every)
        if not picked:
            return
        user = adb(serial, "shell", "am get-current-user")[1]
        user = user if user.isdigit() else "0"
        print()
        for a in picked:
            _, a["out"] = adb(serial, "shell", f"pm uninstall --user {user} {a['pkg']}")
        # Ask the phone again instead of trusting the replies.
        left = {a["pkg"]: a for a in scan(serial)}
        failed = [a for a in picked if a["pkg"] in left]
        for a in picked:
            print("  FAILED " if a in failed else "  removed", clean(a["label"]))
        print(f"\nRemoved {len(picked) - len(failed)} of {len(picked)}.")
        for a in failed:
            print(f"\n{clean(a['label'])}: {clean(a['out'])}")
        if any(left[a["pkg"]]["admin"] for a in failed):
            adb(serial, "shell", "am start -a android.settings.SECURITY_SETTINGS")
            print("\nDevice admin apps block removal. I opened Security settings on the phone:\n"
                  "find \"Device admin apps\", turn the app off, then run this again.")
    finally:
        adb(serial, "shell", "rm -f " + REMOTE)


if __name__ == "__main__":
    try:
        main()
    except (KeyboardInterrupt, EOFError):
        print("\nStopped.")
