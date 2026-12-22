"""Offline protocol tests. No adb process, phone or network is used."""
from contextlib import redirect_stdout
import io
import subprocess
import tempfile
from pathlib import Path
import unittest
from unittest.mock import patch

import iris_trial as kit


class Phone(kit.Phone):
    def __init__(self):
        super().__init__("dummy")
        self.identity = "anonymous-fixture"
        self.devices = None
        self.holder = kit.PACKAGE
        self.instrumentation = "instrumentation:" + kit.COMPONENT + " (target=" + kit.PACKAGE + ")"
        self.version = "31"
        self.reply = None
        self.states = "0\n0"
        self.active = "0"
        self.writes = []

    def run(self, *args, timeout=0):
        if args == ("devices",):
            return self.devices or "List of devices attached\n" + self.identity + "\tdevice"
        if args == ("-d", "get-serialno"):
            return self.identity
        if tuple(args[:2]) != ("-s", self.identity):
            raise AssertionError(args)
        if args[2] == "install":
            self.writes.append(args[2:])
            return "Success"
        if args[2] != "shell":
            raise AssertionError(args)
        cmd = " ".join(args[5:] if args[3:5] == ("-n", "-T") else args[3:])
        if cmd == "getprop ro.build.version.sdk":
            return "35"
        if cmd.startswith("base=$(pm path "):
            return ""
        if cmd.startswith("pm list instrumentation"):
            return self.instrumentation
        if cmd.startswith("telecom get-default-dialer"):
            return self.holder
        if cmd.startswith("dumpsys package "):
            return "versionCode=" + self.version + "\nandroid.permission.RECORD_AUDIO: granted=true\nprivate-fixture"
        if cmd.startswith("dumpsys telephony.registry | sed"):
            return self.states
        if cmd.startswith("dumpsys activity processes"):
            return {"0": "checked", "1": "checked\nactive"}.get(self.active, "")
        if cmd.startswith("am broadcast"):
            return self.reply if self.reply is not None else "Broadcast completed: result=" + {"0":"2800","1":"2801"}.get(self.active,"0")
        if cmd.startswith("(am instrument"):
            self.active = "1"
            self.writes.append(cmd)
            return ""
        raise AssertionError(cmd)


class Protocol(unittest.TestCase):
    def setUp(self):
        check = patch.object(kit, "check_apk")
        if self._testMethodName != "test_reject_mismatched_checksum":
            check.start()
            self.addCleanup(check.stop)
        self.phone = Phone()
        self.output = io.StringIO()
        self.capture = redirect_stdout(self.output)
        self.capture.__enter__()
        self.addCleanup(self.capture.__exit__, None, None, None)

    def test_redaction_and_diagnostics(self):
        self.phone.doctor()
        text = self.output.getvalue()
        self.assertIn("registered: yes", text)
        self.assertIn("default dialer: yes", text)
        self.assertIn("RECORD_AUDIO: true", text)
        self.assertNotIn("fixture", text)
        self.assertFalse(self.phone.writes)

    def test_installed_hash_mismatch(self):
        with patch.object(self.phone, "installed_digest", return_value="a" * 64):
            with self.assertRaisesRegex(kit.Blocked, "differs"):
                self.phone.doctor("b" * 64)
            self.phone.doctor("a" * 64)
        self.assertFalse(self.phone.writes)

    def test_usb_must_be_authorized_and_unique(self):
        for devices in ("A\tunauthorized", "A\toffline", "A\tdevice\nB\tdevice", "A\tdevice"):
            self.phone.devices = devices
            with self.assertRaises(kit.Blocked):
                self.phone.doctor()

    @patch("builtins.input", return_value="ONE TRIAL")
    def test_fail_closed(self, prompt):
        for name, value in (("states", ""), ("states", "0\n1"), ("active", "1"), ("active", ""),
                            ("holder", "other.dialer"), ("instrumentation", "other"),
                            ("version", "26"), ("version", "")):
            phone = Phone()
            setattr(phone, name, value)
            with self.assertRaises(kit.Blocked, msg=name):
                phone.start("bluetooth", False)
            self.assertFalse(phone.writes)
        prompt.assert_not_called()

    def test_unknown_report_is_read_only(self):
        self.phone.active = ""
        self.phone.doctor()
        self.assertIn("unconfirmed", self.output.getvalue())
        self.assertFalse(self.phone.writes)

    @patch("builtins.input", return_value="CHECK")
    @patch.object(kit.time, "sleep")
    def test_no_call_without_aosp_heading(self, *_):
        self.phone.active = ""
        def status():
            return "starting" if self.phone.writes else "idle"
        with patch.object(self.phone, "status", side_effect=status):
            self.phone.start("bluetooth", False, diagnostic=True)
        self.assertEqual(len(self.phone.writes), 1)
        self.assertIn("-e approval CHECK_ONLY", self.phone.writes[0])

    def test_fixed_status_precedes_missing_banner(self):
        self.phone.active = ""
        self.phone.reply = "Broadcasting: Intent { private-fixture }\r\nBroadcast completed: result=2800"
        self.phone.doctor()
        self.phone.check_idle()
        self.assertNotIn("fixture", self.output.getvalue())
        for value in ("2801","2802","2803","2804","2805","0","28000"):
            self.phone.reply = "Broadcast completed: result=" + value
            with self.assertRaises(kit.Blocked):
                self.phone.check_idle()

    def test_cancel_and_recheck(self):
        for answer in ("yes", "", "ONE TRIAL"):
            phone = Phone()

            def respond(_):
                phone.identity = "another-phone"
                return answer

            with patch("builtins.input", side_effect=respond), self.assertRaises(kit.Blocked):
                phone.start("bluetooth", False)
            self.assertFalse(phone.writes)

    @patch("builtins.input", return_value="ONE TRIAL")
    @patch.object(kit.time, "sleep")
    def test_bounded_launch(self, prompt, sleep):
        for route, greeting, mode in (("bluetooth", False, "2R"), ("wired", True, "3G"), ("earpiece", True, "1G")):
            phone = Phone()
            phone.start(route, greeting)
            self.assertEqual(len(phone.writes), 1)
            command = phone.writes[0]
            self.assertRegex(command, r"^\(am instrument -w -e approval ONE_TRIAL -e mode " + mode +
                             r" -e ticket [1-9][0-9]{5} app\.iris\.device/app\.iris\.UsbTrial\) ")
            self.assertTrue(command.endswith("2>&1 &"))

    @patch.object(kit, "check_apk")
    def test_update_only(self, _):
        with patch("builtins.input", return_value="no"), self.assertRaises(kit.Blocked):
            self.phone.install(kit.APK)
        self.assertFalse(self.phone.writes)
        with patch("builtins.input", return_value="INSTALL"):
            self.phone.install(kit.APK)
        self.assertEqual(self.phone.writes, [("install", "-r", str(kit.APK))])

    def test_reject_mismatched_checksum(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "Iris-Device.apk"
            with kit.zipfile.ZipFile(path, "w") as archive:
                archive.writestr("classes.dex", b"Lapp/iris/UsbTrial;Lapp/iris/ActiveMail;")
            path.with_suffix(".apk.sha256").write_text("0" * 64, encoding="ascii")
            with self.assertRaisesRegex(kit.Blocked, "checksum mismatch"):
                kit.check_apk(path)

    @patch("builtins.input", return_value="ONE TRIAL")
    @patch.object(kit.time, "sleep")
    def test_unconfirmed_launch(self, *_):
        with patch.object(self.phone, "status", return_value="idle"), patch.object(self.phone, "test_active", return_value=False):
            with self.assertRaisesRegex(kit.Blocked, "Do not call"):
                self.phone.start("bluetooth", False)
        self.assertEqual(len(self.phone.writes), 1)

    def test_signer_mismatch_no_retry(self):
        result = subprocess.CompletedProcess([], 1, b"", b"INSTALL_FAILED_UPDATE_INCOMPATIBLE private-fixture")
        with patch.object(subprocess, "run", return_value=result) as call:
            with self.assertRaisesRegex(kit.Blocked, "Do not uninstall"):
                kit.Phone("dummy").run("install")
            call.assert_called_once()
        self.assertNotIn("fixture", self.output.getvalue())


if __name__ == "__main__":
    unittest.main()
