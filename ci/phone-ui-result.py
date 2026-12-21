"""Require both specified UI tests; applies to the UI-only xcresult, not PhoneCore."""
import json
import sys


def verify(summary):
    for field, expected in (("passedTests", 2), ("failedTests", 0), ("skippedTests", 0)):
        actual = summary.get(field)
        if type(actual) is not int or actual != expected:
            raise ValueError(f"Expected {field}={expected}, got {actual!r}")
    return summary["passedTests"]


if __name__ == "__main__":
    with open(sys.argv[1], encoding="utf-8") as file:
        print(f"Verified {verify(json.load(file))} isolated simulator UI results.")
