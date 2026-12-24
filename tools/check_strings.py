#!/usr/bin/env python3
"""Check that the default and English Android string resources have the same keys."""

from pathlib import Path
import sys
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[1]
DEFAULT = ROOT / "app/src/main/res/values/strings.xml"
ENGLISH = ROOT / "app/src/main/res/values-en/strings.xml"


def keys(path: Path) -> set[str]:
    tree = ET.parse(path)
    return {node.attrib["name"] for node in tree.getroot().findall("string")}


def main() -> int:
    default = keys(DEFAULT)
    english = keys(ENGLISH)
    missing_in_english = sorted(default - english)
    missing_in_default = sorted(english - default)
    if missing_in_english or missing_in_default:
        if missing_in_english:
            print("Missing in values-en/strings.xml:", ", ".join(missing_in_english))
        if missing_in_default:
            print("Missing in values/strings.xml:", ", ".join(missing_in_default))
        return 1
    print(f"String key parity OK: {len(default)} keys")
    return 0


if __name__ == "__main__":
    sys.exit(main())
