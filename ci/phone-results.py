"""Fail closed when CI produced no artifacts, or skipped the named regression suite."""
from pathlib import Path
import sys
from xml.etree import ElementTree as ET
from zipfile import ZipFile


def android(build):
    with ZipFile(build / "outputs/apk/debug/app-debug.apk") as apk:
        names = set(apk.namelist())
        if not {"AndroidManifest.xml", "classes.dex"} <= names or apk.testzip() is not None:
            raise ValueError("Invalid debug APK")
    suite = ET.parse(build / "test-results/testDebugUnitTest/TEST-com.grapsee.phone.DialRulesTest.xml")
    cases = suite.findall(".//testcase")
    if len(cases) < 4 or any(c.find(tag) is not None for c in cases
                            for tag in ("error", "failure", "skipped")):
        raise ValueError("Expected at least four passing, unskipped Android rule tests")
    print(f"Verified a readable debug APK and {len(cases)} Android rule tests.")


if __name__ == "__main__":
    if len(sys.argv) != 3 or sys.argv[1] != "android":
        raise SystemExit("Usage: phone-results.py android /path/to/app/build")
    android(Path(sys.argv[2]))
