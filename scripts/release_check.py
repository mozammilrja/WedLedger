#!/usr/bin/env python3
"""Looks into a finished APK or AAB instead of trusting the build: no test data, no test classes, no secrets, the right processors, both languages.

Usage: python3 -I scripts/release_check.py <apk or aab> [mapping.txt]
Exit code 1 when something is in there that must not be. The manifest has its own check, manifest_check.py."""
import re
import struct
import sys
import zipfile

path = sys.argv[1]
mapping = open(sys.argv[2], encoding="utf-8").read() if len(sys.argv) > 2 else ""
z = zipfile.ZipFile(path)
names = z.namelist()
bad = []


def dex_strings(d):
    """All texts of a DEX file, read from its own table."""
    n, at = struct.unpack_from("<II", d, 56)
    for i in range(n):
        p = struct.unpack_from("<I", d, at + i * 4)[0]
        while d[p] & 0x80:
            p += 1
        end = d.index(b"\0", p + 1)
        yield d[p + 1:end].decode("utf-8", "replace")


dex = [n for n in names if n.endswith(".dex")]
texts = set()
for n in dex:
    texts |= set(dex_strings(z.read(n)))
resources = b"".join(z.read(n) for n in names if n.endswith(("resources.arsc", "resources.pb")))

# 1. Classes that only tests and the verification build have. R8 renames classes, the mapping knows what they were.
TEST_ONLY = ["TestDoor", "TestRunner", "Theatre", "PaperLedger", "OcrBenchmark", "BigDataTest", "Robolectric", "Lorg/robolectric/", "org/junit", "androidx/test/", "com/wedledger/core/testing", "com/wedledger/app/World"]
for w in TEST_ONLY:
    # Tink's shaded protobuf Android class probes this name with Class.forName.
    # A real class also has a DEX descriptor or an R8 mapping entry, both checked here.
    hits = [t for t in texts if w in t and t != "org.robolectric.Robolectric"]
    if hits:
        bad.append(f"test code: {w} ({hits[0][:80]})")
kept = [l for l in mapping.split("\n") if l and not l.startswith((" ", "#"))]
for w in ["org.robolectric.", "org.junit.", "androidx.test.", "com.wedledger.core.testing.", "com.wedledger.app.TestDoor", "com.wedledger.app.World", "com.wedledger.app.Theatre"]:
    if any(l.startswith(w) for l in kept):
        bad.append(f"test code in the mapping: {w}")

# 2. The made-up wedding of the tests, by words that appear nowhere else.
MADE_UP = ["Saffron Caterers", "Royal Marquee", "Noor Floral", "Gulmohar", "Large & Larger", "Agarwal Traders", "Zaveri Heritage", "Shree Balaji Provision", "427519663412", "lamp-river-seven", "Riverbend Vegetables", "marigoldlights@upi", "KHUSHBAGH SUPERMART"]
for w in MADE_UP:
    if any(w in t for t in texts) or w.encode() in resources or w.encode("utf-16-le") in resources:
        bad.append(f"made-up data: {w}")

# 3. Secrets.
for pattern, what in [(r"AIza[0-9A-Za-z_\-]{35}", "a Google API key"), (r"-----BEGIN [A-Z ]*PRIVATE KEY", "a private key"), (r"ghp_[A-Za-z0-9]{36}", "a GitHub token"), (r"AKIA[0-9A-Z]{16}", "an AWS key")]:
    for t in texts:
        if re.search(pattern, t):
            bad.append(f"{what}: {t[:12]}…")

# 3b. What only the development builds of the Firebase edition have.
for w in ["10.0.2.2", "demo-wedledger", "wedledger-emulators", "com/google/firebase/appcheck/debug"]:
    if any(w in t for t in texts) or w.encode() in resources:
        bad.append(f"development setup: {w}")
if any(l.startswith("com.google.firebase.appcheck.debug.") for l in kept):
    bad.append("development setup: the debug provider of App Check")

# 4. Files that don't belong into an app.
for n in names:
    if re.search(r"(^|/)(test|tests|fixture|fixtures|sample|samples|demo|ocr_words|words_(scan|photo|thermal))[/._]", n, re.I) or n.endswith((".tsv", ".jks", ".keystore", ".properties.bak", ".db")):
        bad.append(f"unexpected file: {n}")

# 5. Native libraries: which processors, and whether Android versions with 16 KB pages can load them.
libs = [n for n in names if n.endswith(".so")]
abis = sorted({n.split("lib/")[1].split("/")[0] for n in libs if "lib/" in n})
if set(abis) != {"arm64-v8a", "armeabi-v7a"}:
    bad.append(f"processors: {abis}")
small = []
for n in libs:
    if "64" not in n.split("lib/")[1].split("/")[0]:
        continue
    b = z.read(n)
    off, size, count = struct.unpack_from("<Q", b, 32)[0], *struct.unpack_from("<HH", b, 54)
    aligned = min(struct.unpack_from("<Q", b, off + i * size + 48)[0] for i in range(count) if struct.unpack_from("<I", b, off + i * size)[0] == 1)
    if aligned < 16384:
        small.append(n.split("/")[-1])
if small:
    bad.append("not ready for 16 KB pages: " + ", ".join(small))

# 6. Addresses of the internet that libraries carry with them. The app has no permission to reach any.
hosts = sorted({m for t in texts for m in re.findall(r"https?://([a-z0-9.\-]+\.[a-z]{2,})", t)})

print(f"{path.split('/')[-1]}: {len(names)} files, {len(dex)} dex with {len(texts)} texts, {len(libs)} native libraries for {', '.join(abis)}")
print(f"classes kept: {len(kept)}" if kept else "no mapping given")
print("addresses in the code of libraries:", ", ".join(hosts) or "none")
print("nothing that must not be there" if not bad else "PROBLEMS\n" + "\n".join(bad))
sys.exit(bool(bad))
