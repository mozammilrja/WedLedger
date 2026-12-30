#!/usr/bin/env python3
"""Turns the google-services.json of the owner's Firebase project into the resource file the app reads. Nothing is sent anywhere.

Usage: python3 -I scripts/firebase_values.py <google-services.json> debug|release
Writes app/src/firebase<Debug|Release>/res/values/firebase_client.xml, which git ignores."""
import json
import re
import sys
from pathlib import Path
from xml.sax.saxutils import escape

if len(sys.argv) != 3 or sys.argv[2] not in ("debug", "release"):
    sys.exit(__doc__)
kind = sys.argv[2]
package = "com.wedledger.app" + (".debug" if kind == "debug" else "")
data = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
if "private_key" in data:
    sys.exit("This is a service account key. It must never be in an app. Download google-services.json instead.")
clients = [c for c in data.get("client", []) if c["client_info"]["android_client_info"]["package_name"] == package]
if len(clients) != 1:
    sys.exit(f"The file has no entry for {package}. Register that package in the Firebase console and download the file again.")
c, info = clients[0], data["project_info"]
web = next((o["client_id"] for o in c.get("oauth_client", []) if o.get("client_type") == 3), "")
values = {
    "google_app_id": c["client_info"]["mobilesdk_app_id"],
    "google_api_key": c["api_key"][0]["current_key"],
    "project_id": info["project_id"],
    "gcm_defaultSenderId": info["project_number"],
    "default_web_client_id": web,
}
if not re.fullmatch(r"1:\d+:android:[0-9a-f]+", values["google_app_id"]):
    sys.exit("The app id in this file doesn't look like one of an Android app.")
root = Path(__file__).resolve().parents[1]
out = root / f"app/src/firebase{kind.capitalize()}/res/values/firebase_client.xml"
out.parent.mkdir(parents=True, exist_ok=True)
lines = [f'    <string name="{k}" translatable="false">{escape(v)}</string>' for k, v in values.items() if v]
out.write_text("<resources>\n" + "\n".join(lines) + "\n</resources>\n", encoding="utf-8")
print("written", out.relative_to(root), "for", package, "in project", values["project_id"])
if not web:
    print("No web client yet: Google sign-in stays hidden. Switch on the Google provider, add the SHA-1, and download the file again.")
