"""Choose a supported *type and runtime*, never take over an existing simulator."""
import json
import re
import sys


def choose(devices, sdk):
    sdk_tuple = tuple((list(map(int, sdk.split("."))) + [0, 0])[:3])
    choices = []
    for rt, rows in devices.items():
        m = re.fullmatch(r"com\.apple\.CoreSimulator\.SimRuntime\.iOS-(\d+(?:-\d+){0,2})", rt)
        if not m:
            continue
        v = tuple((list(map(int, m[1].split("-"))) + [0, 0])[:3])
        if v < (16, 0, 0) or v > sdk_tuple:
            continue
        for row in rows:
            kind = row.get("deviceTypeIdentifier", "")
            if row.get("isAvailable") is True and re.fullmatch(r"com\.apple\.CoreSimulator\.SimDeviceType\.iPhone-[a-zA-Z0-9-]+", kind):
                choices.append((v, kind, rt))
    if not choices:
        raise ValueError("No available iPhone runtime between iOS 16 and the selected Xcode SDK")
    _, kind, rt = max(choices)
    return kind, rt


if __name__ == "__main__":
    print(*choose(json.load(sys.stdin)["devices"], sys.argv[1]))
