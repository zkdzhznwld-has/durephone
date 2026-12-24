# Building DurePhone

Requirements used here were stable Rust with Cargo, a desktop linker, JDK 17, Python 3.10+, Android SDK platform 36, build tools 35.0.0, and the Android NDK r29. The minimum Android OS is 14 (API 34). The APK targets API 35 and arm64-v8a. The Windows build was tested using x86_64-pc-windows-gnu with GCC. An ordinary Windows Rust installation with its native linker can also be used for development.

## Rust

```sh
cargo fmt --check
cargo test --locked --release
cargo build --locked --release --bin durephone
```

The desktop binary embeds web/index.html and serves it on IPv4 loopback only. Pass `--no-open` to print the local UI URL without launching a browser. The URL contains a per-process secret. Never publish the URL or its console output.

## Android · Windows PowerShell

Set JAVA_HOME and ANDROID_HOME to your JDK and SDK. Install the matching NDK and adjust the NDK path below. Use your own signing key stored outside the checkout. Keytool asks for a password interactively. A fresh signing key cannot update APKs signed by somebody else.

```powershell
rustup target add aarch64-linux-android
$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = "$env:ANDROID_HOME/ndk/29.0.14206865/toolchains/llvm/prebuilt/windows-x86_64/bin/aarch64-linux-android34-clang.cmd"
$env:DURE_KEY = "$HOME/durephone-local.p12"
if (!(Test-Path -LiteralPath $env:DURE_KEY)) {
  & "$env:JAVA_HOME/bin/keytool.exe" -genkeypair -keystore $env:DURE_KEY -alias local -keyalg RSA -keysize 3072 -validity 9000 -dname "CN=DurePhone local build"
}
$env:DURE_STORE_PASSWORD = Read-Host "Keystore password" -MaskInput
try { python android/build.py } finally { Remove-Item Env:DURE_STORE_PASSWORD }
```

Use PowerShell 7 for the example. The signing tool verifies out/durephone.apk. Keep signing materials outside all archives. Check the Android tools and Rust version, regenerate notices with `python notices.py` and inspect the distribution before publishing. The checked-in notices describe the Windows GNU and Android ARM64 targets.

## How the pieces fit

- src/room.rs owns the team and one control lease. Invitations expire on room closure. Each pending member waits for the device owner.
- src/wire.rs uses the snow implementation of Noise with a random room key. An invitation is a shared secret. Team members are trusted, and the display name is self-reported.
- src/main.rs binds the local desktop bridge to 127.0.0.1. The browser sends authenticated requests to it. No cloud relay is provided.
- src/android.rs connects Rust to Android. Practice.java draws a single synthetic order. Cast.java uses Android MediaProjection and Point.java dispatches optional gestures for the chosen app.
- tests/session.rs covers direct network sessions. Use the Korean practice checklist in README.md for manual verification. Do not use production data during testing.
