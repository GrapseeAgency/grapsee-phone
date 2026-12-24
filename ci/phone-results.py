"""Fail closed when CI produced no artifacts, or skipped the named regression suite."""
from pathlib import Path
import re
import sys
from xml.etree import ElementTree as ET
from zipfile import ZipFile


PHONE_UI_MARKERS = (
    b"Lcom/grapsee/phone/PhoneHomeTest;",
    b"confirmationIsRequiredAndCancellationKeepsDraft",
    b"happySaveRecallAndRemoveNeverHandOff",
    b"freshHomeDisplaysOnlyProvidedHistory",
    b"deniedRoleShowsManualReviewWithoutGrantingAnything",
    b"newKeypadLongPressAndServiceCodeGuard",
    b"historyDetailAndFavoritesAreRealReachableScreens",
    b"nativeDirectoryAndRecentsRoutesUseRealLocalData",
    b"voicemailAndSimAvailabilityNeverInventCarrierData",
    b"settingsRoutesAndNestedBackAreReachableWithoutHandoff",
)


FORBIDDEN_PREVIEW = (
    b"PhonePreviewActivity", b"PreviewLines", b"Design preview", b"Fictional entries",
    b"Example line", b"Example region", b"+12025550104",
)


VISUAL_UI_MARKERS = (b"Lcom/grapsee/phone/PhoneVisualReferenceTest;", b"captureRealNativeEmptyPages")

def verify_apk(path, markers=(), no_preview=False):
    with ZipFile(path) as apk:
        names = set(apk.namelist())
        if not {"AndroidManifest.xml", "classes.dex"} <= names or apk.testzip() is not None:
            raise ValueError(f"Invalid APK: {path.name}")
        if no_preview:
            manifest = apk.read("AndroidManifest.xml")
            if any(marker in manifest or marker.decode("ascii").encode("utf-16le") in manifest for marker in FORBIDDEN_PREVIEW):
                raise ValueError("Installable APK declares a design preview")
            for name in names:
                if re.fullmatch(r"classes(?:[0-9]+)?\.dex", name):
                    payload = apk.read(name)
                    if any(marker in payload for marker in FORBIDDEN_PREVIEW):
                        raise ValueError("Installable APK contains fictional Home preview code")
        if markers:
            dex = (apk.read(name) for name in names if re.fullmatch(r"classes(?:[0-9]+)?\.dex", name))
            if not any(all(marker in payload for marker in markers) for payload in dex):
                raise ValueError("Instrumentation APK does not package the named PhoneHomeTest suite")


def android(build):
    verify_apk(build / "outputs/apk/debug/app-debug.apk", no_preview=True)
    verify_apk(build / "outputs/apk/androidTest/debug/app-debug-androidTest.apk", PHONE_UI_MARKERS)
    verify_apk(build / "outputs/apk/androidTest/debug/app-debug-androidTest.apk", VISUAL_UI_MARKERS)
    suite = ET.parse(build / "test-results/testDebugUnitTest/TEST-com.grapsee.phone.DialRulesTest.xml")
    cases = suite.findall(".//testcase")
    if len(cases) < 4 or any(c.find(tag) is not None for c in cases
                            for tag in ("error", "failure", "skipped")):
        raise ValueError("Expected at least four passing, unskipped Android rule tests")
    for name,minimum in (("CallHistoryDetailTest",2),("FavoriteStateTest",2),("ContactMetaTest",2),("PhoneRecentSearchTest",2),
                         ("BlockNumberRulesTest",1),("PhoneCallScreenTest",1),("PhoneRoutingTest",3),("PhoneVoicemailTest",1),
                         ("PhoneInteractionTest",3),("QuickReplyRulesTest",3),("LocalSpamScanTest",1),("PhoneSettingsTest",3),("PhoneSimNetworkTest",2),("PhoneExportTest",2)):
        report=ET.parse(build / f"test-results/testDebugUnitTest/TEST-com.grapsee.phone.{name}.xml")
        checks=report.findall(".//testcase")
        if len(checks)<minimum or any(c.find(tag) is not None for c in checks for tag in ("error","failure","skipped")):
            raise ValueError(f"Expected actual passing {name} cases")
        print(f"Verified {len(checks)} {name} tests.")
    print(f"Verified a readable debug APK and {len(cases)} Android rule tests.")
    print("Compiled instrumentation APK and verified the packaged PhoneHomeTest methods and no installable preview; not run on Android.")


if __name__ == "__main__":
    if len(sys.argv) != 3 or sys.argv[1] != "android":
        raise SystemExit("Usage: phone-results.py android /path/to/app/build")
    android(Path(sys.argv[2]))
