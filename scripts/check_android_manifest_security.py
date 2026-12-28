#!/usr/bin/env python3
"""Fail CI on unexpected high-risk Android manifest permissions; report known Play Protect risk."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "android/app/src/main/AndroidManifest.xml"
ONLINE_MANIFEST = ROOT / "android/app/src/online/AndroidManifest.xml"
ANDROID = "{http://schemas.android.com/apk/res/android}"
TOOLS = "{http://schemas.android.com/tools}"

if not MANIFEST.is_file():
    print(f"ERROR: Android manifest not found: {MANIFEST}")
    sys.exit(1)

root = ET.parse(MANIFEST).getroot()
permissions = set()
for tag in ("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"):
    for node in root.findall(tag):
        name = node.get(ANDROID + "name")
        if name:
            permissions.add(name)

# These permissions are not part of Mitra's intended feature set. Their addition
# must be explicitly reviewed rather than silently entering a release build.
forbidden = {
    "android.permission.READ_SMS",
    "android.permission.RECEIVE_SMS",
    "android.permission.SEND_SMS",
    "android.permission.RECEIVE_MMS",
    "android.permission.RECEIVE_WAP_PUSH",
    "android.permission.READ_CALL_LOG",
    "android.permission.WRITE_CALL_LOG",
    "android.permission.SYSTEM_ALERT_WINDOW",
    "android.permission.REQUEST_INSTALL_PACKAGES",
}
unexpected = sorted(permissions & forbidden)
if unexpected:
    print("ERROR: Unexpected sensitive permissions found:")
    print("\n".join(f"  - {name}" for name in unexpected))
    sys.exit(1)

if "android.permission.INTERNET" in permissions:
    print("ERROR: INTERNET permission is not approved for the offline-first Android build.")
    sys.exit(1)

# The optional hybrid build is isolated in its own source-set manifest. Offline
# build types also remove library-contributed INTERNET permission during manifest
# merging; the online overlay adds no capability other than INTERNET.
if not ONLINE_MANIFEST.is_file():
    print("ERROR: Optional online variant manifest is missing.")
    sys.exit(1)
online_root = ET.parse(ONLINE_MANIFEST).getroot()
online_permissions = {
    node.get(ANDROID + "name")
    for tag in ("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m")
    for node in online_root.findall(tag)
    if node.get(ANDROID + "name")
}
if online_permissions != {"android.permission.INTERNET"}:
    print("ERROR: Online variant must add only android.permission.INTERNET; found: " + str(sorted(online_permissions)))
    sys.exit(1)
permission_tags = {"uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"}
unexpected_online_elements = [child.tag for child in online_root if child.tag not in permission_tags]
if unexpected_online_elements:
    print("ERROR: Online manifest overlay contains non-permission elements: " + str(unexpected_online_elements))
    sys.exit(1)

internet_source_manifests = []
internet_removal_manifests = []
for candidate in sorted((ROOT / "android/app/src").glob("*/AndroidManifest.xml")):
    candidate_root = ET.parse(candidate).getroot()
    relative = str(candidate.relative_to(ROOT / "android/app"))
    for tag in permission_tags:
        for node in candidate_root.findall(tag):
            if node.get(ANDROID + "name") != "android.permission.INTERNET":
                continue
            if node.get(TOOLS + "node") == "remove":
                internet_removal_manifests.append(relative)
            else:
                internet_source_manifests.append(relative)
if internet_source_manifests != ["src/online/AndroidManifest.xml"]:
    print("ERROR: INTERNET must be added only in src/online/AndroidManifest.xml; found: " + str(internet_source_manifests))
    sys.exit(1)
expected_removals = [
    "src/debug/AndroidManifest.xml",
    "src/liteRelease/AndroidManifest.xml",
    "src/playRelease/AndroidManifest.xml",
    "src/release/AndroidManifest.xml",
    "src/sideload/AndroidManifest.xml",
]
if sorted(internet_removal_manifests) != expected_removals:
    print("ERROR: Every offline build type must remove library-contributed INTERNET; found: " + str(sorted(internet_removal_manifests)))
    sys.exit(1)
print("PASS: online variant isolates INTERNET permission to src/online/AndroidManifest.xml.")
print("PASS: all offline build types remove library-contributed INTERNET during manifest merging.")

services = root.find("application").findall("service")
listener = next(
    (s for s in services if s.get(ANDROID + "name", "").endswith("NotificationInboxService")),
    None,
)
if listener is None:
    print("ERROR: NotificationInboxService declaration is missing; review notification feature wiring.")
    sys.exit(1)
if listener.get(ANDROID + "permission") != "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE":
    print("ERROR: Notification listener is not protected by BIND_NOTIFICATION_LISTENER_SERVICE.")
    sys.exit(1)
if listener.get(ANDROID + "exported") != "true":
    print("ERROR: Notification listener must be system-bindable and protected by its binding permission.")
    sys.exit(1)

print("PASS: offline manifest has no SMS, call-log, overlay, package-install, or INTERNET permissions.")
print("PASS: notification listener is protected by BIND_NOTIFICATION_LISTENER_SERVICE.")
if "android.permission.READ_PHONE_STATE" in permissions:
    print("INFO: READ_PHONE_STATE is declared for cellular-call lifecycle handling; retain only while feature requires it.")
if "android.permission.RECORD_AUDIO" in permissions:
    print("INFO: RECORD_AUDIO is declared for user-started voice/wake-word functionality.")
print("PLAY PROTECT REVIEW REQUIRED: NOTIFICATION_LISTENER access is declared.")
print("Google identifies NOTIFICATION_LISTENER as a sensitive access that can trigger install blocking")
print("for internet-sideloaded apps in select markets. CI cannot certify Play Protect acceptance.")
