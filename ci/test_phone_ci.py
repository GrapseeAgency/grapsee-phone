"""Tests for the CI evidence gates only; these are not native app tests."""
import contextlib
import importlib.util
import io
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile


def module(name):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).with_name(name + ".py"))
    result = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(result)
    return result


choose = module("phone-simulator").choose
check = module("phone-results").android
R = "com.apple.CoreSimulator.SimRuntime.iOS-"
T = "com.apple.CoreSimulator.SimDeviceType."


def device(name="iPhone-16", available=True):
    return dict(deviceTypeIdentifier=T + name, isAvailable=available)


class CIContracts(unittest.TestCase):
    def test_compatibility_and_device_type(self):
        sims = {R+"18-5": [device()], R+"18-9": [device(available=False)], R+"26-0": [device()],
                R+"18-8": [device("iPad-Pro")], R+"15-5": [device()]}
        self.assertEqual(choose(sims, "18.9"), (T+"iPhone-16", R+"18-5"))

    def test_both_fake_ui_results_required(self):
        verify = module("phone-ui-result").verify
        good = {"passedTests": 2, "failedTests": 0, "skippedTests": 0}
        self.assertEqual(verify(good), 2)
        for incomplete in ({}, dict(good, passedTests=1), dict(good, passedTests=True),
                           dict(good, failedTests=1), dict(good, skippedTests=1)):
            with self.subTest(incomplete=incomplete), self.assertRaises(ValueError):
                verify(incomplete)

    def test_no_eligible_sim_fails(self):
        with self.assertRaises(ValueError):
            choose({R+"18-1": [device("iPad-mini")], R+"15-5": [device()]}, "18.1")

    def test_multi_digit_minor_version(self):
        self.assertEqual(choose({R+"16-9": [device()], R+"16-10": [device()]}, "16.10.1")[1], R+"16-10")

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.apk = self.root / "outputs/apk/debug/app-debug.apk"
        self.apk.parent.mkdir(parents=True)
        self.android_test = self.root / "outputs/apk/androidTest/debug/app-debug-androidTest.apk"
        self.android_test.parent.mkdir(parents=True)
        self.xml = self.root / "test-results/testDebugUnitTest/TEST-com.grapsee.phone.DialRulesTest.xml"
        self.xml.parent.mkdir(parents=True)

    def prepare(self, count=4, x="", entries=("AndroidManifest.xml", "classes.dex"), instrumentation=True):
        with ZipFile(self.apk, "w") as z:
            for name in entries:
                z.writestr(name, b"synthetic shape only")
        if instrumentation:
            with ZipFile(self.android_test, "w") as z:
                z.writestr("AndroidManifest.xml", b"synthetic test manifest")
                z.writestr("classes.dex", b"synthetic unmatched library")
                z.writestr("classes2.dex", b"Lcom/grapsee/phone/PhoneHomeTest;\0"
                           b"confirmationIsRequiredAndCancellationKeepsDraft\0happySaveRecallAndRemoveNeverHandOff\0freshHomeDisplaysOnlyProvidedHistory\0deniedRoleShowsManualReviewWithoutGrantingAnything\0newKeypadLongPressAndServiceCodeGuard\0historyDetailAndFavoritesAreRealReachableScreens\0nativeDirectoryAndRecentsRoutesUseRealLocalData\0voicemailAndSimAvailabilityNeverInventCarrierData\0settingsRoutesAndNestedBackAreReachableWithoutHandoff")
                z.writestr("classes3.dex", b"Lcom/grapsee/phone/PhoneVisualReferenceTest;\0captureRealNativeEmptyPages")
        self.xml.write_text("<testsuite>"+"".join(f'<testcase name="case{n}">{x}</testcase>' for n in range(count))+"</testsuite>")
        for name in ("CallHistoryDetailTest","FavoriteStateTest","ContactMetaTest","PhoneRecentSearchTest","BlockNumberRulesTest","PhoneCallScreenTest","PhoneRoutingTest","PhoneVoicemailTest","PhoneInteractionTest","QuickReplyRulesTest","LocalSpamScanTest","PhoneSettingsTest","PhoneSimNetworkTest","PhoneExportTest"):
            self.xml.with_name(f"TEST-com.grapsee.phone.{name}.xml").write_text('<testsuite><testcase name="one"/><testcase name="two"/><testcase name="three"/></testsuite>')

    def test_shapes_accept(self):
        self.prepare()
        with contextlib.redirect_stdout(io.StringIO()):
            check(self.root)

    def test_installable_preview_fails(self):
        self.prepare()
        with ZipFile(self.apk, "a") as z:
            z.writestr("classes2.dex", b"Lcom/grapsee/phone/PhonePreviewActivity;")
        with self.assertRaisesRegex(ValueError, "fictional Home preview code"):
            check(self.root)

    def test_missing_bytecode_fails(self):
        self.prepare(entries=("AndroidManifest.xml",))
        with self.assertRaises(ValueError):
            check(self.root)

    def test_missing_instrumentation_apk_fails(self):
        self.prepare(instrumentation=False)
        with self.assertRaises(FileNotFoundError):
            check(self.root)

    def test_instrumentation_apk_without_named_methods_fails(self):
        self.prepare(instrumentation=False)
        with ZipFile(self.android_test, "w") as z:
            z.writestr("AndroidManifest.xml", b"synthetic test manifest")
            z.writestr("classes.dex", b"Lcom/grapsee/phone/PhoneHomeTest;\0confirmationIsRequiredAndCancellationKeepsDraft")
        with self.assertRaisesRegex(ValueError, "does not package the named PhoneHomeTest suite"):
            check(self.root)

    def test_zero_or_partial_report_fails(self):
        for n in (0, 3):
            with self.subTest(n=n), self.assertRaises(ValueError):
                self.prepare(count=n)
                check(self.root)

    def test_skipped_failed_errored_report_fails(self):
        for tag in ("skipped", "failure", "error"):
            with self.subTest(tag=tag), self.assertRaises(ValueError):
                self.prepare(x=f"<{tag}/>")
                check(self.root)


if __name__ == "__main__":
    unittest.main()
