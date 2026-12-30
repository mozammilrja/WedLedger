#!/usr/bin/env python3
"""Checks what a finished APK declares: permissions, visible components, flags. Usage: python3 -I scripts/manifest_check.py <aapt2> <apk> [offline|firebase]. Exit code 1 when anything unexpected is there."""
import re, subprocess, sys
tree = subprocess.run([sys.argv[1], "dump", "xmltree", "--file", "AndroidManifest.xml", sys.argv[2]], capture_output=True, text=True, check=True).stdout
MAY = {"CAMERA", "POST_NOTIFICATIONS", "RECORD_AUDIO", "RECEIVE_BOOT_COMPLETED", "USE_BIOMETRIC", "WAKE_LOCK", "DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
# Visible, but each asks for a permission only Android itself has.
GUARDED = {"androidx.work.impl.background.systemjob.SystemJobService", "androidx.work.impl.diagnostics.DiagnosticsReceiver", "androidx.profileinstaller.ProfileInstallReceiver"}
cloud = len(sys.argv) > 3 and sys.argv[3] == "firebase"
if cloud:
    MAY |= {"INTERNET", "ACCESS_NETWORK_STATE", "READ_GSERVICES", "RECEIVE"}
    # Signing in through a browser window, and messages that only Google Play services may deliver.
    GUARDED |= {"com.google.firebase.iid.FirebaseInstanceIdReceiver", "com.google.android.gms.auth.api.signin.RevocationBoundService"}
SIGN_IN = {"com.google.firebase.auth.internal.GenericIdpActivity", "com.google.firebase.auth.internal.RecaptchaActivity"} if cloud else set()
NEVER = (*(() if cloud else ("datatransport",)), "PreviewActivity", "androidx.test", "com.wedledger.app.Test", "MlKitLogging")
bad = []; perms = set(); parts = []; tag = None; now = {}
for l in tree.split("\n") + ["  E: end"]:
    m = re.match(r"\s*E: ([\w-]+)", l)
    if m:
        if tag in ("activity", "service", "receiver", "provider"): parts.append((tag, now))
        if tag == "uses-permission": perms.add(now.get("name", "").split(".")[-1])
        if tag == "application" and now.get("debuggable", "false") != "false": bad.append("the app can be debugged")
        if tag == "application" and now.get("allowBackup") != "false": bad.append("Android's cloud backup is on")
        tag, now = m[1], {}; continue
    m = re.match(r'\s*A: http://schemas.android.com/apk/res/android:(\w+)\(0x\w+\)=(?:"([^"]*)"|(\S+))', l)
    if m: now[m[1]] = m[2] if m[2] is not None else m[3]
if perms - MAY: bad.append("permissions nobody expected: " + ", ".join(sorted(perms - MAY)))
for kind, x in parts:
    n = x.get("name", "?")
    if any(w in n for w in NEVER): bad.append(f"{kind} {n} should not be in there")
    if x.get("exported") == "true" and n != "com.wedledger.app.MainActivity" and n not in SIGN_IN and not (n in GUARDED and x.get("permission")): bad.append(f"{kind} {n} can be reached by other apps")
print("permissions:", ", ".join(sorted(perms))); print("visible to other apps:", ", ".join(x["name"].split(".")[-1] for _, x in parts if x.get("exported") == "true")); print(len(parts), "components;", "nothing unexpected" if not bad else "UNEXPECTED"); print("\n".join(bad)); sys.exit(bool(bad))
