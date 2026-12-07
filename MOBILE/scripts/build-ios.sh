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
version="$(python3 -c 'import json; print(json.load(open("release-version.json"))["version"])')"
build="$(python3 -c 'import json; print(json.load(open("release-version.json"))["iosBuildNumber"])')"
mkdir -p build/ios/APF.app
xcrun --sdk iphonesimulator swiftc -parse-as-library -sdk "$sdk" -target "${arch}-apple-ios16.0-simulator" -F "$framework" -framework ApfShared iosApp/APFApp.swift -o build/ios/APF.app/APF
python3 - "$version" "$build" <<'PY'
import plistlib, sys
with open("build/ios/APF.app/Info.plist", "wb") as stream:
    plistlib.dump({"CFBundleIdentifier": "fun.amusementparks.dev", "CFBundleName": "APF Dev", "CFBundleExecutable": "APF", "CFBundlePackageType": "APPL", "CFBundleShortVersionString": sys.argv[1], "CFBundleVersion": sys.argv[2], "MinimumOSVersion": "16.0", "CADisableMinimumFrameDurationOnPhone": True, "UILaunchScreen": {}, "UIDeviceFamily": [1, 2]}, stream)
PY
codesign --force --sign - build/ios/APF.app
shasum -a 256 build/ios/APF.app/APF
