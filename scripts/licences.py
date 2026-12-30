#!/usr/bin/env python3
"""Lists every library that is in the release and its licence, from the POM files Gradle downloaded.
Usage: scripts/gw -q :app:dependencies --configuration <edition>ReleaseRuntimeClasspath > deps.txt; python3 -I scripts/licences.py <repo root> deps.txt offline|firebase
Writes the list the app shows (offline: feature/settings raw/licences.json; firebase: the same name in app/src/firebase, which replaces it) and docs/SBOM[-firebase].cyclonedx.json."""
import hashlib, json, os, re, sys, uuid
import xml.etree.ElementTree as ET
root, tree, edition = sys.argv[1], sys.argv[2], sys.argv[3]; cache = os.path.expanduser("~/.gradle/caches/modules-2/files-2.1")
found = {}
for line in open(tree, encoding="utf-8"):
    m = re.search(r"[+\\]--- ([\w.\-]+):([\w.\-]+)(?::(\{strictly [^}]+\}|[\w.\-]+))?(?: -> ([\w.\-]+))?", line)
    if not m or "(c)" in line and not m.group(4) and not m.group(3): continue
    v = m.group(4) or (m.group(3) or "").replace("{strictly ", "").replace("}", "")
    if v and not v.startswith("project"): found[(m.group(1), m.group(2))] = v
def files(g, a, v): 
    d = f"{cache}/{g}/{a}/{v}"; return [os.path.join(p, f) for p, _, fs in os.walk(d) for f in fs]
def pom(g, a, v):
    r = next((ET.parse(f).getroot() for f in files(g, a, v) if f.endswith(".pom")), None)
    if r is not None and not r.tag.startswith("{"):  # very old files have no namespace
        for x in r.iter(): x.tag = "{" + NS["m"] + "}" + x.tag
    return r
def text(e, path): x = e.find(path, NS) if e is not None else None; return (x.text or "").strip() if x is not None else ""
NS = {"m": "http://maven.apache.org/POM/4.0.0"}
def info(g, a, v, depth=0):
    p = pom(g, a, v)
    if p is None: return [], "", ""
    l = [(text(x, "m:name"), text(x, "m:url")) for x in p.findall("m:licenses/m:license", NS)]; url = text(p, "m:url"); name = text(p, "m:name")
    if not l and depth < 5 and p.find("m:parent", NS) is not None: l = info(text(p, "m:parent/m:groupId"), text(p, "m:parent/m:artifactId"), text(p, "m:parent/m:version"), depth + 1)[0]
    return l, url, name
IDS = [("apache", "Apache-2.0"), ("mit", "MIT"), ("bsd", "BSD-3-Clause"), ("eclipse public", "EPL-1.0"), ("ml kit", "ML Kit Terms of Service"), ("mlkit", "ML Kit Terms of Service"), ("android software development kit", "Android SDK License"), ("isc", "ISC"), ("zetetic", "BSD-3-Clause"), ("golang.org/license", "BSD-3-Clause")]
out, unknown = [], []
for (g, a), v in sorted(found.items()):
    fs = files(g, a, v); art = next((f for f in fs if f.endswith((".aar", ".jar")) and "sources" not in f), None)
    if art is None: continue  # a platform or a pointer to another module: nothing of it is in the app
    l, url, name = info(g, a, v); lic = next((i for n, u in l for k, i in IDS if k in (n + " " + u).lower()), None)
    if lic is None: unknown.append(f"{g}:{a}:{v} {l}"); lic = l[0][0] if l else "unknown"
    out.append(dict(group=g, name=a, version=v, licence=lic, licenceUrl=l[0][1] if l else "", url=url, sha256=hashlib.sha256(open(art, "rb").read()).hexdigest()))
other = [dict(name=n, licence=l, url=u) for n, l, u in (  # the ones the release really carries, see core/designsystem res/font
    ("Playfair Display", "OFL-1.1", "https://github.com/clauseggers/Playfair-Display"), ("Plus Jakarta Sans", "OFL-1.1", "https://github.com/tokotype/PlusJakartaSans"),
    ("Spline Sans Mono", "OFL-1.1", "https://github.com/SorkinType/SplineSansMono"), ("Noto Sans Devanagari", "OFL-1.1", "https://github.com/notofonts/devanagari"),
    ("Noto Serif Devanagari", "OFL-1.1", "https://github.com/notofonts/devanagari"), ("Material Symbols", "Apache-2.0", "https://github.com/google/material-design-icons"))]
raw = f"{root}/" + ("feature/settings/src/main/res/raw" if edition == "offline" else "app/src/firebase/res/raw"); os.makedirs(raw, exist_ok=True)
json.dump(dict(libraries=[{k: x[k] for k in ("group", "name", "version", "licence")} for x in out], fonts=[{k: x[k] for k in ("name", "licence", "url")} for x in other]), open(f"{raw}/licences.json", "w"), indent=0, ensure_ascii=False)
version = re.search(r'versionName = "([^"]+)"', open(f"{root}/app/build.gradle.kts").read()).group(1)
part = lambda x: dict(type="library", group=x.get("group", ""), name=x["name"], version=x.get("version", ""), purl=f"pkg:maven/{x['group']}/{x['name']}@{x['version']}" if "group" in x else None, licenses=[dict(license=dict(id=x["licence"]) if re.fullmatch(r"[A-Za-z]+-[\d.]+(-Clause)?|MIT|ISC", x["licence"]) else dict(name=x["licence"]))], hashes=[dict(alg="SHA-256", content=x["sha256"])] if "sha256" in x else [])
json.dump(dict(bomFormat="CycloneDX", specVersion="1.6", serialNumber="urn:uuid:" + str(uuid.uuid5(uuid.NAMESPACE_URL, "wedledger/" + ("" if edition == "offline" else edition + "/") + version + "/" + str(len(out)))), version=1, metadata=dict(component=dict(type="application", name="WedLedger", version=version)), components=[{k: v for k, v in part(x).items() if v not in (None, "", [])} for x in out + other]), open(f"{root}/docs/SBOM{'' if edition == 'offline' else '-firebase'}.cyclonedx.json", "w"), indent=1, ensure_ascii=False)
by = {}; [by.setdefault(x["licence"], []).append(x) for x in out]; print(len(out), "libraries:", {k: len(v) for k, v in by.items()}); print("\n".join("licence not recognised: " + u for u in unknown))
