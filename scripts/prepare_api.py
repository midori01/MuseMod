#!/usr/bin/env python3
"""Fetch and verify libxposed API 102 and DexKit dependencies."""
import hashlib
import io
import urllib.request
import zipfile
from pathlib import Path

deps = Path(__file__).resolve().parent.parent / "build" / "dependencies"
central = "https://repo.maven.apache.org/maven2"
artifacts = {
    "dexkit.jar": (
        f"{central}/org/luckypray/dexkit/2.3.1/dexkit-2.3.1.aar",
        "da4448017a2a66dd299da2a300db05987e253aa6e865ad7a7879a7a48906b373",
    ),
    "flatbuffers.jar": (
        f"{central}/com/google/flatbuffers/flatbuffers-java/23.5.26/flatbuffers-java-23.5.26.jar",
        "8d10cac2ea9878896077ba437d76fdb1b9a07f55a863c560bb8a024b04103f8b",
    ),
    "kotlin.jar": (
        f"{central}/org/jetbrains/kotlin/kotlin-stdlib/1.5.0/kotlin-stdlib-1.5.0.jar",
        "52283996fe4067cd7330288b96ae67ecd463614dc741172c54d9d349ab6a9cd7",
    ),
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
    artifact = deps / (name if url.endswith(".jar") else url.rsplit("/", 1)[1])
    data = artifact.read_bytes() if artifact.exists() else urllib.request.urlopen(url, timeout=60).read()
    if hashlib.sha256(data).hexdigest() != expected:
        raise SystemExit(f"Checksum mismatch for {url}")
    if not artifact.exists():
        artifact.write_bytes(data)
    if artifact.suffix == ".jar":
        continue
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        (deps / name).write_bytes(z.read("classes.jar"))
        if name == "dexkit.jar":
            lib = "lib/arm64-v8a/libdexkit.so"
            (deps / lib).parent.mkdir(parents=True, exist_ok=True)
            (deps / lib).write_bytes(z.read("jni/arm64-v8a/libdexkit.so"))
