#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
case "$(uname -m)" in
  arm64) task=IosSimulatorArm64; target=iosSimulatorArm64; arch=arm64 ;;
  x86_64) task=IosX64; target=iosX64; arch=x86_64 ;;
  *) echo "Unsupported macOS architecture" >&2; exit 1 ;;
esac
./gradlew --no-daemon ":shared:linkDebugFramework${task}" ":shared:${target}Test"
framework="$PWD/shared/build/bin/${target}/debugFramework"
sdk="$(xcrun --sdk iphonesimulator --show-sdk-path)"
# Compile the actual SwiftUI host against the linked Kotlin framework.
xcrun --sdk iphonesimulator swiftc -parse-as-library -typecheck -sdk "$sdk" -target "${arch}-apple-ios16.0-simulator" -F "$framework" iosApp/SpikeApp.swift
# Link the simulator app (unsigned, no Apple developer account).
version="$(python3 -c 'import json; print(json.load(open("../../release-version.json"))["version"])')"
build="$(python3 -c 'import json; print(json.load(open("../../release-version.json"))["iosBuildNumber"])')"
mkdir -p build/ios/Spike.app
xcrun --sdk iphonesimulator swiftc -parse-as-library -sdk "$sdk" -target "${arch}-apple-ios16.0-simulator" -F "$framework" -framework SpikeShared iosApp/SpikeApp.swift -o build/ios/Spike.app/Spike
python3 - "$version" "$build" <<'PY'
import plistlib, sys
with open("build/ios/Spike.app/Info.plist", "wb") as stream:
    plistlib.dump({"CFBundleIdentifier": "com.amusementparks.spike", "CFBundleName": "APF Spike", "CFBundleExecutable": "Spike", "CFBundlePackageType": "APPL", "CFBundleShortVersionString": sys.argv[1], "CFBundleVersion": sys.argv[2], "MinimumOSVersion": "16.0", "CADisableMinimumFrameDurationOnPhone": True, "NSLocationWhenInUseUsageDescription": "Tester ta position à ta demande, sans envoi ni historique.", "UILaunchScreen": {}, "UIDeviceFamily": [1, 2]}, stream)
PY

# Local simulator only, no private key, certificate or device provisioning.
codesign --force --sign - build/ios/Spike.app
