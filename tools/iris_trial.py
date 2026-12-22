"""Windows host for the Iris Device test. No role, permission or settings changes."""
from __future__ import annotations

import argparse
import hashlib
from datetime import datetime, timezone
import os
from pathlib import Path
import re
import secrets
import shutil
import subprocess
import sys
import time
import zipfile

PACKAGE = "app.iris.device"
COMPONENT = PACKAGE + "/app.iris.UsbTrial"
ROUTES = {"earpiece": "1", "bluetooth": "2", "wired": "3"}
APK = Path(__file__).resolve().parent / "Iris-Device.apk"
if not APK.is_file():
    APK = APK.parent.parent / "build" / "Iris-Device.apk"


class Blocked(Exception):
    """Only fixed, nonpersonal messages are ever displayed."""


def check_apk(path):
    try:
        with zipfile.ZipFile(path) as apk:
            dex = apk.read("classes.dex")
            if b"Lapp/iris/UsbTrial;" not in dex or b"Lapp/iris/ActiveMail;" not in dex:
                raise Blocked("Wrong APK. Build the device target with -Device.")
            if apk.testzip() is not None:
                raise Blocked("APK archive failed verification.")
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        expected = path.with_name(path.name + ".sha256").read_text(encoding="ascii").strip()
        if digest.lower() != expected.lower():
            raise Blocked("APK checksum mismatch. Keep the existing installation.")
    except (OSError, KeyError, UnicodeError, zipfile.BadZipFile):
        raise Blocked("Device APK or checksum unavailable. Extract the complete test kit.") from None
    print("Local device APK verified. SHA-256 " + digest)
    return digest


def find_adb(explicit):
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    paths = [explicit] if explicit else [
        shutil.which("adb.exe") or shutil.which("adb"),
        Path(sdk) / "platform-tools" / "adb.exe" if sdk else None,
        Path.home() / "Downloads/platform-tools-latest-windows/platform-tools/adb.exe",
        Path("D:/Downloads/platform-tools-latest-windows/platform-tools/adb.exe"),
    ]
    for candidate in paths:
        if candidate and Path(candidate).is_file():
            return str(Path(candidate).resolve())
    raise Blocked("Platform Tools unavailable. Pass --adb with the full path to adb.exe.")


class Phone:
    def __init__(self, adb):
        self.adb = adb
        self.serial = None

    def run(self, *args, timeout=12):
        try:
            done = subprocess.run([self.adb, *args], shell=False, stdin=subprocess.DEVNULL,
                                  capture_output=True, timeout=timeout)
        except (OSError, subprocess.TimeoutExpired):
            raise Blocked("ADB timed out or could not start. Check USB and the phone screen.") from None
        if done.returncode:
            reason = done.stdout + done.stderr
            if b"INSTALL_FAILED_UPDATE_INCOMPATIBLE" in reason:
                raise Blocked("Signing identity differs. Keep the old app and data. Do not uninstall.")
            if b"INSTALL_FAILED_VERSION_DOWNGRADE" in reason:
                raise Blocked("A newer version is installed. Do not downgrade.")
            if b"unauthorized" in reason:
                raise Blocked("USB debugging is not authorized for this computer.")
            raise Blocked("ADB rejected this operation. Check the phone and cable.")
        return done.stdout.decode("utf-8", "replace").strip()

    def verify_usb(self):
        rows = self.run("devices").splitlines()
        devices = [line.split() for line in rows if "\t" in line]
        if len(devices) != 1 or len(devices[0]) < 2:
            raise Blocked("Connect exactly one authorized USB phone. Disconnect other ADB devices.")
        current, state = devices[0][:2]
        if state == "unauthorized":
            raise Blocked("USB debugging has not been authorized on the phone.")
        if state != "device" or self.run("-d", "get-serialno") != current:
            raise Blocked("A connected, authorized USB transport is required.")
        if self.serial is not None and self.serial != current:
            raise Blocked("USB phone changed. Start over while idle.")
        self.serial = current

    def shell(self, *args):
        if self.serial is None:
            raise Blocked("Verify the USB phone first.")
        return self.run("-s", self.serial, "shell", *args)

    def status(self):
        # Device-only receiver is guarded by android.permission.DUMP and cannot start any action.
        try:
            report = self.shell("am broadcast --receiver-foreground -a app.iris.device.CHECK "
                                "-n app.iris.device/app.iris.TrialStatus")
        except Blocked:
            return "unconfirmed"
        codes = re.findall(r"(?im)^\s*Broadcast completed:\s*result=(28[0-9]{2})(?:\s|,|$)", report)
        return {"2800": "idle", "2801": "starting", "2802": "preparing", "2803": "armed",
                "2804": "call", "2805": "ended", "2806": "phone busy", "2807": "idle check denied"
                }.get(codes[0], "unconfirmed") if len(codes) == 1 else "unconfirmed"

    def test_active(self):
        # Secondary signal, including for upgrades from 0.27. Never export process details.
        try:
            report = self.shell("dumpsys activity processes | sed -n "
                                "'/ACTIVITY MANAGER.*PROCESSES/s/.*/checked/p;"
                                "/[Aa]ctive instrumentation:/s/.*/active/p;"
                                "/ActiveInstrumentation{/s/.*/active/p'")
        except Blocked:
            return None
        rows = {row.strip() for row in report.splitlines() if row.strip()}
        if "active" in rows:
            return True
        return False if rows == {"checked"} else None

    def check_idle(self, installing=False):
        states = self.shell(r"dumpsys telephony.registry | sed -n 's/^[[:space:]]*mCallState=[[:space:]]*\([0-9][0-9]*\).*$/\1/p'")
        if not states or any(x.strip() != "0" for x in states.splitlines()):
            raise Blocked("SIM state busy or unavailable. No install or test launch while calls are uncertain.")
        active = self.test_active()
        if active:
            raise Blocked("Android instrumentation is already running. End the previous test and wait for idle.")
        state = self.status()
        if state == "idle":
            return
        if state == "unconfirmed" and installing:
            if active is False:
                return
            # The old build has no status receiver. Absence of its process is an independent check.
            stopped = self.shell("pidof app.iris.device >/dev/null 2>&1; echo $?")
            if stopped == "1":
                return
        if state == "unconfirmed":
            raise Blocked("No Iris 0.32 status reply. Check installation and open Iris Device while idle.")
        raise Blocked("Cannot restart Iris Device. Current handset state is " + state + ".")

    def installed(self):
        listing = self.shell("pm", "list", "instrumentation", PACKAGE)
        return any(line.startswith("instrumentation:" + COMPONENT + " ")
                   and "(target=" + PACKAGE + ")" in line for line in listing.splitlines())

    def installed_digest(self):
        # Only return the hash. Never print installation paths or APK bytes.
        try:
            raw = self.shell('base=$(pm path app.iris.device | sed -n "s/^package://p" | head -n 1); '
                             'if [ -n "$base" ]; then sha256sum "$base" 2>/dev/null | cut -d " " -f 1; fi')
            return raw.lower() if re.fullmatch(r"[0-9a-fA-F]{64}", raw) else None
        except Blocked:
            return None

    def doctor(self, expected=None):
        self.verify_usb()
        sdk = self.shell("getprop", "ro.build.version.sdk")
        if not re.fullmatch(r"\d{2,3}", sdk) or int(sdk) < 34:
            raise Blocked("Iris Device requires Android API 34 or higher.")
        print("One authorized USB phone. Android API " + sdk)
        entry = self.installed()
        print("Iris instrumentation registered:", "yes" if entry else "no")
        if entry:
            installed = self.installed_digest()
            if expected is None and APK.is_file():
                expected = hashlib.sha256(APK.read_bytes()).hexdigest()
            match = None if not installed or not expected else installed == expected
            print("Installed APK matches kit:", {True: "yes", False: "no", None: "unverified"}[match])
            if match is False:
                raise Blocked("Installed APK differs from this kit. Check the build before running a trial.")
        holder = self.shell("telecom get-default-dialer 2>/dev/null || true")
        role = "yes" if holder == PACKAGE else "no" if re.fullmatch(r"[\w.]+\.[\w.]+", holder) else "unconfirmed"
        print("Iris Device is default dialer:", role)
        # Avoid dumping device data, package names, personal settings or shell output to the console.
        package = self.shell("dumpsys package " + PACKAGE + " | grep -E 'versionCode=|android.permission.(MODIFY_PHONE_STATE|CAPTURE_AUDIO_OUTPUT|RECORD_AUDIO|READ_PHONE_STATE|READ_PHONE_NUMBERS|POST_NOTIFICATIONS): granted=' || true")
        version = re.search(r"versionCode=(\d+)", package)
        print("Installed version code:", version[1] if version else "unconfirmed")
        for name in ("MODIFY_PHONE_STATE", "CAPTURE_AUDIO_OUTPUT", "RECORD_AUDIO",
                     "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "POST_NOTIFICATIONS"):
            state = re.search(r"android\.permission\." + name + r": granted=(true|false)", package)
            print("Package " + name + ":", state[1] if state else "unreported")
        print("Package checks do not establish temporary access. Use Device test access on the phone.")
        observed = self.test_active()
        print("Android instrumentation report:", {True: "active", False: "idle", None: "unconfirmed"}[observed])
        print("Iris Device session:", self.status() if entry else "unregistered")
        print("Only the matching handset screen can verify unplugged test access.")
        if not entry:
            raise Blocked("The one-call test is not registered. Check the installed Iris Device build.")
        if role == "no":
            raise Blocked("Iris Device is not the default dialer. Setup stopped.")
        if not version or version[1] != "32":
            raise Blocked("Version mismatch. Use the matching 0.32 kit.")

    def install(self, path):
        check_apk(path)
        self.verify_usb()
        self.check_idle(installing=True)
        if input("Update Iris Device on this idle phone? Type INSTALL > ").strip() != "INSTALL":
            raise Blocked("Cancelled. No installation requested.")
        self.verify_usb()
        self.check_idle(installing=True)
        result = self.run("-s", self.serial, "install", "-r", str(path), timeout=180)
        if "Success" not in result or not self.installed():
            raise Blocked("Install or instrumentation registration not confirmed. Keep existing data.")
        print("Installed Iris Device. Verify permissions and the default dialer on the phone.")

    def start(self, route, greeting, diagnostic=False):
        self.doctor(check_apk(APK))
        self.check_idle()
        mode = ROUTES[route] + ("G" if greeting else "R")
        print("Requested:", route, "greeting only" if greeting else "greeting and reply access")
        print("Instrumentation restarts the dialer. Keep all calls idle.")
        if diagnostic:
            print("No-call preflight. It cannot answer, transmit or record. It ends after the probes.")
        else:
            print("Only continue with both participants' consent to this trial and any recording.")
        phrase = "CHECK" if diagnostic else "ONE TRIAL"
        if input("Type " + phrase + " to continue > ").strip() != phrase:
            raise Blocked("Cancelled. No trial requested.")
        self.verify_usb()
        self.check_idle()
        ticket = str(100000 + secrets.randbelow(900000))
        print("Match code " + ticket + " in Iris Device. Keep USB connected until the phone says to unplug.", flush=True)
        # Android's -w instrumentation watcher must remain on the phone when USB is disconnected.
        # Fixed command and enumerated options only. No host input is passed through to a shell.
        approval = "CHECK_ONLY" if diagnostic else "ONE_TRIAL"
        command = ("(am instrument -w -e approval " + approval + " -e mode " + mode +
                   " -e ticket " + ticket + " " + COMPONENT + ") </dev/null >/dev/null 2>&1 &")
        try:
            self.run("-s", self.serial, "shell", "-n", "-T", command)
            for _ in range(6):
                time.sleep(0.45)
                if self.status() in ("starting", "preparing"):
                    print("Iris reports setup in progress. Verify the code on the phone and approve once.")
                    print("Unplug only at the handset prompt. USB observation ends there.")
                    print("Do not call. Read the no-call result on the phone." if diagnostic else
                          "Wait for the matching armed screen before one consented call. Do not reconnect USB.")
                    return
        except Blocked:
            pass
        raise Blocked("Launch unconfirmed or USB unavailable. Do not call. Check the phone and end any pending test.")


def main():
    parser = argparse.ArgumentParser(description="Iris Device 0.32 USB diagnostics and one supervised call")
    parser.add_argument("command", nargs="?", default="doctor", choices=["check", "doctor", "install", "preflight", "start"])
    parser.add_argument("--adb", help="Path to Android SDK adb.exe")
    parser.add_argument("--route", choices=list(ROUTES), default="bluetooth")
    parser.add_argument("--greeting-only", action="store_true", help="No recording requested")
    args = parser.parse_args()
    print(datetime.now(timezone.utc).isoformat(timespec="seconds"), "Iris 0.32", args.command)
    try:
        if args.command == "check":
            check_apk(APK)
            return 0
        phone = Phone(find_adb(args.adb))
        if args.command == "install":
            phone.install(APK)
        elif args.command in ("preflight", "start"):
            phone.start(args.route, args.greeting_only, diagnostic=args.command == "preflight")
        else:
            phone.doctor()
        return 0
    except Blocked as problem:
        print(datetime.now(timezone.utc).isoformat(timespec="seconds"), args.command, "stopped:", problem)
        return 1
    except (EOFError, KeyboardInterrupt):
        print("Host input stopped. Check the on-device session and use End test if necessary.")
        return 1


if __name__ == "__main__":
    sys.exit(main())
