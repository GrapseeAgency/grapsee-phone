"""Retain only explicitly named, non-failure native screenshot attachments."""
import json
import pathlib
import shutil
import struct
import sys

EXPECTED = set("""
01-Incoming-Call
02-Outgoing-Call
03-Active-Call
04-Voicemail
05-Conference-Call
06-Voicemail-Detail
07-SIM-Calling-Line
08-Blocked-Numbers
09-Caller-ID-Spam
10-Phone-Settings
11-Call-Recordings
12-Call-Forwarding-Waiting
13-Quick-Responses
14-Sounds-Vibration
15-Accessibility
16-WiFi-Calling
17-Caller-ID-Spam-Settings
18-Blocked-Numbers-Settings
19-SIM-Network
20-Advanced-Settings
21-SIP-Internet-Calling
22-About-Grapsee-Phone
23-Account-and-Settings
24-Default-Phone-and-Permissions
25-Local-First-Privacy
26-Account-Large-Text
27-Local-My-Card
28-Phone-Menu
29-Quick-Response-Editor
30-Home-Empty
31-Favorites-Empty
32-Contacts-Empty
33-Keypad-Empty
34-Recents-Unavailable
35-Search-Empty
""".split())
assert len(EXPECTED) == 35

def retain(source: pathlib.Path, destination: pathlib.Path, navigation_passed: bool):
    manifest = json.loads((source / "manifest.json").read_text())
    by_route = {}
    for index, group in enumerate(manifest):
        for attachment in group.get("attachments", []):
            human_name = attachment.get("suggestedHumanReadableName", "")
            route = human_name.split("_", 1)[0]
            filename = attachment.get("exportedFileName", "")
            if route not in EXPECTED or attachment.get("isAssociatedWithFailure") is not False:
                continue
            if not filename or pathlib.Path(filename).name != filename or not filename.lower().endswith(".png"):
                continue
            image = source / filename
            if not image.is_file() or image.is_symlink() or image.stat().st_size < 10000:
                continue
            with image.open("rb") as f:
                header = f.read(24)
            if len(header) != 24 or header[:8] != b"\x89PNG\r\n\x1a\n" or header[12:16] != b"IHDR":
                continue
            w, h = struct.unpack(">II", header[16:24])
            if w < 360 or h < 640:
                continue
            by_route.setdefault(route, []).append((index, group, attachment, image))
    destination.mkdir(parents=True, exist_ok=True)
    filtered, retained = {}, []
    ambiguous = sorted(route for route, entries in by_route.items() if len(entries) != 1)
    for route in sorted(EXPECTED):
        matches = by_route.get(route, [])
        if len(matches) != 1:
            continue
        index, group, attachment, image = matches[0]
        # Keep original bytes and export filename, preserving the native attachment metadata.
        shutil.copyfile(image, destination / image.name)
        filtered.setdefault(index, dict(group, attachments=[]))["attachments"].append(attachment)
        retained.append(route)
    (destination / "manifest.json").write_text(json.dumps(list(filtered.values()), indent=2) + "\n")
    coverage = {
        "navigation_passed": navigation_passed,
        "expected": len(EXPECTED),
        "retained": retained,
        "missing": sorted(EXPECTED - set(retained)),
        "ambiguous": ambiguous,
    }
    (destination / "coverage.json").write_text(json.dumps(coverage, indent=2) + "\n")
    return len(retained)

if __name__ == "__main__":
    if len(sys.argv) != 4 or sys.argv[3] not in {"0", "1"}:
        raise SystemExit("usage: phone-ios-visual.py RAW_EXPORT DESTINATION NAVIGATION_PASSED")
    print(retain(pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2]), sys.argv[3] == "1"))
