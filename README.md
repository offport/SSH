# SSH

**One switch for the SSH server on a rooted Android phone.**

> [!IMPORTANT]
> **Root required.** This app does nothing on a phone that is not rooted: it shows a "NO ROOT" screen. It was written for Magisk.

A one-screen Android app that shows whether the OpenSSH server inside [Termux](https://termux.dev) is running and starts or stops it with one button. It is for people who keep a phone as a small Linux box and want to see at a glance whether it can be reached.

**[Try the live demo](https://offport.github.io/SSH/)** (the app's real screen in your browser, with sample data).

![SSH app: online, offline and no root](screenshots/ssh.png)

## What it shows

- **Status:** online or offline, read from the running process, not from a saved setting.
- **Address and port:** the phone's Wi-Fi address and the port the server is listening on.
- **Sessions:** how many connections are open, and for how long the server has been up.
- **Sign-in:** whether the server's settings allow passwords or keys only.
- **Connect command:** the full `ssh -p ...` line, with a COPY button.

Stopping the server also closes the open sessions; the app says how many before you press the button.

## What it needs

- Android 8 or newer, **rooted** (written for Magisk; it calls `su --mount-master`).
- Termux with `openssh` installed and set up. The app does not install or configure anything.

## What it does on the phone

- It asks for **no Android permissions** and has no network access of its own.
- It runs a short root script every 3 seconds while the screen is open to read the state (`pgrep`, `ss`, `ip`, the server's settings file).
- START runs Termux's `sshd` as the Termux user; STOP ends it and its sessions.
- The page can do four things only: read the state, start, stop, copy the command. See `MainActivity.java`.

## Status

Written for and used on one phone (LineageOS with Magisk). The paths assume a standard Termux install (`/data/data/com.termux`). Not tested on other devices or root tools.

## Build

No Gradle and no Android Studio: one script compiles, packs and signs the app.

You need a JDK (17 or newer), and from the Android SDK the build tools (35) and the `android.jar` of platform 35.

```sh
ANDROID_JAR=/path/to/platforms/android-35/android.jar \
BUILD_TOOLS=/path/to/build-tools/35.0.0 \
./build.sh
```

The APK lands in `out/`. It is signed with a debug key that the script creates on first use; to use your own, set `KEYSTORE` and `KEYSTORE_PASS`.

The script also runs inside Termux on the phone itself (install a JDK plus the `d8`, `aapt`, `aapt2` and `apksigner` packages): leave `BUILD_TOOLS` unset there.

No APK is published here. Build it yourself and install it with `adb install out/ssh.apk`.

## Layout

| Path | What it is |
|---|---|
| `src/` | The Android wrapper (one activity) |
| `assets/index.html` | The whole interface; opens in a desktop browser with sample data |
| `index.html` | The demo page served by GitHub Pages |
| `build.sh` | Build script |

The bundled font is IBM Plex Mono, under the SIL Open Font License (`assets/fonts/IBMPlex-OFL.txt`).
