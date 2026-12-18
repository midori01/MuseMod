#!/usr/bin/env python3
"""Read the release version from the manifest; optionally validate a Git tag."""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

manifest = Path(__file__).resolve().parent.parent / "AndroidManifest.xml"
root = ET.parse(manifest).getroot()
version = root.attrib["{http://schemas.android.com/apk/res/android}versionName"]
if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+(?:-[A-Za-z0-9.-]+)?", version):
    raise SystemExit("Invalid manifest versionName")
if len(sys.argv) > 1 and sys.argv[1] != "v" + version:
    raise SystemExit("Release tag must match manifest versionName: v" + version)
print(version)
