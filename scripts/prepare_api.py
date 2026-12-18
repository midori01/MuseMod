#!/usr/bin/env python3
"""Fetch and verify libxposed API 102; api is compile-only, service and interface are packaged."""
import hashlib
import io
import urllib.request
import zipfile
from pathlib import Path

deps = Path(__file__).resolve().parent.parent / "build" / "dependencies"
artifacts = {
    "libxposed-api-102.jar": (
        "https://repo1.maven.org/maven2/io/github/libxposed/api/102.0.0/api-102.0.0.aar",
        "423484a6e1807e7a423c4b88fcd8176d104318259d91791877fed88fe91479d0",
    ),
    "libxposed-service-102.jar": (
        "https://repo1.maven.org/maven2/io/github/libxposed/service/102.0.0/service-102.0.0.aar",
        "a665e4af4638924047f5d5cb610553e15bc2c0ea2ce64a27afb6dee257ff014c",
    ),
    "libxposed-interface-102.jar": (
        "https://repo1.maven.org/maven2/io/github/libxposed/interface/102.0.0/interface-102.0.0.aar",
        "4e0b76d6050be1d3dc0d35525180ad7d9b60a47fd8d8fe1d18c2bdc840be9ddb",
    ),
}
deps.mkdir(parents=True, exist_ok=True)
for name, (url, expected) in artifacts.items():
    aar = deps / url.rsplit("/", 1)[1]
    data = aar.read_bytes() if aar.exists() else urllib.request.urlopen(url, timeout=60).read()
    if hashlib.sha256(data).hexdigest() != expected:
        raise SystemExit(f"Checksum mismatch for {url}")
    aar.write_bytes(data)
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        (deps / name).write_bytes(z.read("classes.jar"))
