# WindBro for Android

An unofficial Windscribe client for Android, written in Kotlin and powered by [sing-box](https://github.com/SagerNet/sing-box). It's the Android version of WindBro for Windows.

## Features

- Sign in with your Windscribe account, including 2FA and the slider captcha
- Server list with country flags
- Search by country or city
- Ping all servers and sort them by speed
- One-tap connect and disconnect
- Saved session encrypted with the Android Keystore (your password isn't saved)

## Requirements

- Android 8.0 or newer
- A 64-bit ARM (arm64) device
- A Windscribe account

## Install

1. Download the APK from [Releases](../../releases).
2. Open it on your phone and allow installing from that source.
3. Sign in, pick a server and accept the VPN prompt.
4. Check your IP in a browser to confirm the connection.

## Limitations

- UDP traffic is blocked, so some calls and games won't work.
- "Connected" means the VPN engine has started. It doesn't guarantee the server is reachable.

## Troubleshooting

- Turn off **Private DNS** and any other VPN on your phone.
- Try another server.
- When opening an issue, remove usernames, passwords and session data from any logs.

## Build from source

### GitHub Actions

Every push builds a debug APK, available under the run's **Artifacts**. Pushing a tag such as `v0.1` publishes a signed release. For releases from your own fork, add these repository secrets:

- `KEYSTORE_BASE64`: your keystore file, Base64 encoded
- `KEYSTORE_PASSWORD`: its password (the key alias must be `windbro`)

### Android Studio

1. Install JDK 17, Go 1.25.5 or newer, Git and the Android NDK (28 recommended).
2. Build `libbox.aar` from sing-box `v1.14.4`:

   ```bash
   git clone --depth 1 -b v1.14.4 https://github.com/SagerNet/sing-box
   cd sing-box
   make lib_install
   make lib_android
   ```

3. Copy `libbox.aar` into `app/libs/`.
4. Open the project, set the Gradle JDK to 17 and run.

On Windows, `make` may not be available, and `gomobile` 0.1.13 can crash on hidden environment variables. Building on Linux or with GitHub Actions avoids both.

## Credits

- [sing-box](https://github.com/SagerNet/sing-box), the tunnel engine
- [acylicide/access](https://github.com/acylicide/access), the source of the API logic

## More info

WindBro is an independent project, not affiliated with or endorsed by Windscribe or sing-box. It uses Windscribe's private client API with your own account, so it can break if Windscribe changes that API, and Windscribe's terms of service may restrict it.

## Disclaimer

**Use at your own risk.** WindBro is provided "as is", without warranty of any kind. It may stop working, fail to protect your privacy or leak traffic, and using it could get your Windscribe account restricted or banned. You are responsible for following the laws where you live and Windscribe's terms of service. The developer isn't liable for any damage or loss from using this app.

## License

[GNU General Public License v3.0 or later](LICENSE). Third-party components keep their own licenses.
