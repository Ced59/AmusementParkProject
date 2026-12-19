#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
case "$(uname -m)" in
  arm64) task=IosSimulatorArm64; target=iosSimulatorArm64; arch=arm64 ;;
  x86_64) echo "Intel (iosX64) is no longer supported: androidx.sqlite 2.7+ publishes no iosX64 artifact (IMP-027)." >&2; exit 1 ;;
  *) echo "Unsupported macOS architecture" >&2; exit 1 ;;
esac
./gradlew --no-daemon ":shared:linkDebugFramework${task}" ":shared:${target}Test"
framework="$PWD/shared/build/bin/${target}/debugFramework"
sdk="$(xcrun --sdk iphonesimulator --show-sdk-path)"
version="$(python3 -c 'import json; print(json.load(open("release-version.json"))["version"])')"
build="$(python3 -c 'import json; print(json.load(open("release-version.json"))["iosBuildNumber"])')"
mkdir -p build/ios/APF.app
# The standalone Swift host does not run Xcode's embedAndSign resource task.
BUILT_PRODUCTS_DIR="$PWD/build/ios" UNLOCALIZED_RESOURCES_FOLDER_PATH=APF.app \
    ./gradlew --no-daemon :shared:syncComposeResourcesForIos \
    -Pcompose.ios.resources.platform=iphonesimulator -Pcompose.ios.resources.archs="$arch"
test -n "$(find build/ios/APF.app/compose-resources -type f -print -quit)"
# AndroidX cinterop retains wrappers for optional SQLite extension-loading symbols
# absent on iOS. Remove unreachable code just as Xcode release links do.
# Reachable undefined symbols remain fatal; do not allow dynamic lookup or stubs.
xcrun --sdk iphonesimulator swiftc -Xlinker -dead_strip -parse-as-library -sdk "$sdk" -target "${arch}-apple-ios16.0-simulator" -F "$framework" -framework ApfShared -lsqlite3 iosApp/APFApp.swift -o build/ios/APF.app/APF
# Ensure the linked host does not import either unsupported optional symbol.
undefined_symbols="$(xcrun nm -u build/ios/APF.app/APF)"
if grep -Eq '(^|[[:space:]])_sqlite3_(enable_load_extension|load_extension)([[:space:]]|$)' <<< "$undefined_symbols"; then
  echo "Unsupported SQLite extension import" >&2
  exit 1
fi
python3 - "$version" "$build" <<'PY'
import plistlib, sys
with open("build/ios/APF.app/Info.plist", "wb") as stream:
    plistlib.dump({"CFBundleIdentifier": "fun.amusementparks.dev", "CFBundleName": "APF Dev", "CFBundleExecutable": "APF", "CFBundlePackageType": "APPL", "CFBundleShortVersionString": sys.argv[1], "CFBundleVersion": sys.argv[2], "CFBundleDevelopmentRegion": "en", "CFBundleLocalizations": ["en", "fr", "de", "es", "it", "nl", "pl", "pt"], "MinimumOSVersion": "16.0", "CADisableMinimumFrameDurationOnPhone": True, "UILaunchScreen": {}, "UIDeviceFamily": [1, 2]}, stream)
PY
codesign --force --sign - build/ios/APF.app
shasum -a 256 build/ios/APF.app/APF
