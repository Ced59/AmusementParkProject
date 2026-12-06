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
# Pin the official binary and checksum from the MapLibre 6.31.0 Swift package.
# Source: https://github.com/maplibre/maplibre-gl-native-distribution/blob/6.31.0/Package.swift
maplibre_dir="$(mktemp -d)"
trap 'rm -rf "$maplibre_dir"' EXIT
archive="$maplibre_dir/maplibre.zip"
if [[ -n "${APF_MAPLIBRE_CACHE_DIR:-}" ]]; then
  mkdir -p "$APF_MAPLIBRE_CACHE_DIR"
  archive="$APF_MAPLIBRE_CACHE_DIR/ios-v6.31.0.zip"
fi
digest=de3aaa435dd86768b06d90245e630d068dd7eef1491afae7217d1654c52c462a
if [[ ! -f "$archive" ]]; then
  curl --fail --location --retry 3 --max-time 300 \
    https://github.com/maplibre/maplibre-native/releases/download/ios-v6.31.0/MapLibre.dynamic.xcframework.zip \
    -o "$maplibre_dir/download.zip"
  echo "$digest  $maplibre_dir/download.zip" | shasum -a 256 -c
  mv "$maplibre_dir/download.zip" "$archive"
fi
# Verify upstream checksum even on a cache hit.
echo "$digest  $archive" | shasum -a 256 -c
ditto -x -k "$archive" "$maplibre_dir"
map_framework="$(python3 - "$maplibre_dir" "$arch" <<'PY'
import pathlib, plistlib, sys
root = pathlib.Path(sys.argv[1])
matches = list(root.rglob("MapLibre.xcframework/Info.plist"))
assert len(matches) == 1, "Expected exactly one pinned XCFramework"
info = plistlib.loads(matches[0].read_bytes())
slices = [lib for lib in info["AvailableLibraries"]
          if lib["SupportedPlatform"] == "ios"
          and lib.get("SupportedPlatformVariant") == "simulator"
          and sys.argv[2] in lib["SupportedArchitectures"]]
assert len(slices) == 1, "Missing simulator architecture"
lib = slices[0]
print(matches[0].parent / lib["LibraryIdentifier"] / lib["LibraryPath"])
PY
)"
test -d "$map_framework"
map_parent="$(dirname "$map_framework")"
# Compile the actual SwiftUI host against the linked Kotlin and native map frameworks.
xcrun --sdk iphonesimulator swiftc -parse-as-library -typecheck -sdk "$sdk" -target "${arch}-apple-ios16.0-simulator" -F "$framework" -F "$map_parent" iosApp/SpikeApp.swift
# Link the simulator app (unsigned, no Apple developer account).
version="$(python3 -c 'import json; print(json.load(open("../../release-version.json"))["version"])')"
build="$(python3 -c 'import json; print(json.load(open("../../release-version.json"))["iosBuildNumber"])')"
mkdir -p build/ios/Spike.app
xcrun --sdk iphonesimulator swiftc -parse-as-library -sdk "$sdk" -target "${arch}-apple-ios16.0-simulator" -F "$framework" -F "$map_parent" -framework SpikeShared -framework MapLibre -Xlinker -rpath -Xlinker @executable_path/Frameworks iosApp/SpikeApp.swift -o build/ios/Spike.app/Spike
python3 - "$version" "$build" <<'PY'
import plistlib, sys
with open("build/ios/Spike.app/Info.plist", "wb") as stream:
    plistlib.dump({"CFBundleIdentifier": "com.amusementparks.spike", "CFBundleName": "APF Spike", "CFBundleExecutable": "Spike", "CFBundlePackageType": "APPL", "CFBundleShortVersionString": sys.argv[1], "CFBundleVersion": sys.argv[2], "MinimumOSVersion": "16.0", "CADisableMinimumFrameDurationOnPhone": True, "NSLocationWhenInUseUsageDescription": "Tester ta position à ta demande, sans envoi ni historique.", "UILaunchScreen": {}, "UIDeviceFamily": [1, 2]}, stream)
PY

mkdir -p build/ios/Spike.app/Frameworks
ditto "$map_framework" build/ios/Spike.app/Frameworks/MapLibre.framework
codesign --force --sign - build/ios/Spike.app/Frameworks/MapLibre.framework
# Local simulator only, no private key, certificate or device provisioning.
codesign --force --sign - build/ios/Spike.app
