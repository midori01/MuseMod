#!/usr/bin/env python3
"""Fetch and verify the compile-only legacy Xposed API; never package it in the APK."""
import hashlib
import urllib.request
from pathlib import Path

jar = Path(__file__).resolve().parent.parent / "build" / "dependencies" / "xposed-api-82.jar"
url = "https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar"
expected = "f48c635f1c7469fdec0e00ad2ea0b7a6b2f5b55065784a35b7ca3a84615e8e25"
jar.parent.mkdir(parents=True, exist_ok=True)
data = jar.read_bytes() if jar.exists() else urllib.request.urlopen(url, timeout=60).read()
if hashlib.sha256(data).hexdigest() != expected:
    raise SystemExit("Xposed API checksum mismatch")
jar.write_bytes(data)
