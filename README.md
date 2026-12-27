# WindBro for Android and Android TV

This fork of [WindBro for Android](https://github.com/rasool-mrr/windbro-android) keeps the [phone app](https://github.com/kianograph/windbro-android/tree/main) on `main` and the [TV app](https://github.com/kianograph/windbro-android/tree/android-tv) on `android-tv`. WindBro is an unofficial Windscribe client written in Kotlin and powered by [sing-box](https://github.com/SagerNet/sing-box).

## Android TV and Google TV

**Xiaomi TV Box S (2nd Gen)** — installation and VPN connection confirmed on a physical device. The exact APK variant used for that test was not recorded.

[Download ARMv7 APK](https://github.com/kianograph/windbro-android/actions/runs/52180780733/artifacts/18004817377) · [Download Universal ARM ZIP](https://github.com/kianograph/windbro-android/actions/runs/52176056798/artifacts/18003160981) · [TV source](https://github.com/kianograph/windbro-android/tree/android-tv) · [Install test](https://github.com/kianograph/windbro-android/actions/runs/52180780733)

### Device compatibility

TV builds require Android 8.0 (API 26) or newer, Android VPN support and a Windscribe account. Choose the APK by the Android system's supported ABIs. A 64-bit processor can run a 32-bit OS.

| Device or system | Suggested build | Test status |
| --- | --- | --- |
| Xiaomi TV Box S (2nd Gen) | ARMv7 for 32-bit Android | Installed and connected on hardware |
| Other Android TV or Google TV boxes and TVs with `armeabi-v7a` | ARMv7 or Universal ARM | Architecture supported, individual models untested |
| Android TV or Google TV with `arm64-v8a` | Universal ARM | Architecture supported, individual models untested |
| Android 11 emulator with ARM translation | Both TV builds | Both installed, ARMv7 launched |
| x86/x86_64 without ARM translation, or Android below 8.0 | None | Unsupported |

### What changed for TV

- Open WindBro TV from the TV launcher and navigate with a remote. A cyan outline marks the focused control or selected server.
- Browse servers alongside connection controls in a two-column layout. The sign-in form scrolls on short screens.
- Use Left and Right to move the CAPTCHA piece manually, then move down to confirm.
- Install TV and phone editions side by side. Universal ARM uses `app.windbro.tv` and standalone ARMv7 uses `app.windbro.tv.armv7`. Each keeps its own session.
- GitHub Actions checks both native libraries in the universal APK. The [ARMv7 workflow](https://github.com/kianograph/windbro-android/blob/android-tv/.github/workflows/tv-install.yml) uses legacy native library packaging and checks the signature, alignment and archive integrity.

### Install on a TV

1. Sign in to GitHub to download a debug build above. These artifacts expire on **27 March 2027 (UTC)**. Check [Actions](https://github.com/kianograph/windbro-android/actions?query=branch%3Aandroid-tv) for newer builds.
2. Open the ARMv7 APK directly. For Universal ARM, extract the ZIP first and transfer the APK inside to the TV. Renaming the ZIP will not work.
3. Install the APK, open WindBro TV, sign in, choose a server and accept Android's VPN prompt. Check the public IP in a browser to verify traffic is routed through the VPN.

If Android reports an invalid package, verify that the file is an APK and that the transfer finished. With an authorized ADB connection, run `adb shell getprop ro.product.cpu.abilist` to check the system, then `adb install --no-streaming -r WindBro-TV-ARMv7.apk` for the standalone file. Save the exact `INSTALL_FAILED_…` message. If multiple devices appear, add `-s SERIAL` after `adb`.

### راهنمای فارسی

**نصب و اتصال VPN روی شیائومی TV Box S نسل دوم تأیید شده است.** مدل‌های دیگر روی دستگاه واقعی آزمایش نشده‌اند. برنامه از اندروید ۸ به بالا با قابلیت VPN پشتیبانی می‌کند. برای کنترل با ریموت، گزینهٔ انتخاب‌شده با کادر فیروزه‌ای مشخص می‌شود. قطعهٔ کپچا را با دکمه‌های چپ و راست جابه‌جا کنید.

- برای اندروید ۳۲ بیتی روی پردازندهٔ ARM، [فایل APK نسخهٔ ARMv7](https://github.com/kianograph/windbro-android/actions/runs/52180780733/artifacts/18004817377) را مستقیم نصب کنید.
- برای اندروید ۶۴ بیتی ARM یا وقتی معماری دقیق را نمی‌دانید، [نسخهٔ یونیورسال ARM](https://github.com/kianograph/windbro-android/actions/runs/52176056798/artifacts/18003160981) را بگیرید. ابتدا فایل ZIP را استخراج کنید و فقط APK داخل آن را نصب کنید.
- برای دانلود وارد گیت‌هاب شوید. پس از ورود به برنامه، سرور را انتخاب کنید و درخواست اتصال VPN را تأیید کنید. برای اطمینان از عبور ترافیک، IP عمومی را در مرورگر بررسی کنید.

## Shared features

- Sign in with your Windscribe account, including 2FA and the slider captcha
- Server list with country flags
- Search by country or city
- Ping all servers and sort them by speed
- One-tap connect and disconnect
- Saved session encrypted with the Android Keystore (your password isn't saved)

## Android phones

The phone build on `main` requires Android 8.0 or newer, a 64-bit ARM Android system and a Windscribe account. See [phone builds](https://github.com/kianograph/windbro-android/actions?query=branch%3Amain) or [upstream releases](https://github.com/rasool-mrr/windbro-android/releases). Install the APK, sign in and approve the VPN prompt.

## Limitations

- UDP traffic is blocked, so some calls and games won't work.
- "Connected" means the VPN engine has started. It doesn't guarantee the server is reachable.

## Troubleshooting

- Turn off **Private DNS** and any other VPN on your device.
- Try another server.
- When opening an issue, remove usernames, passwords and session data from any logs.

## Build from source

Use the [TV branch](https://github.com/kianograph/windbro-android/tree/android-tv) for TV builds. The [TV build workflow](https://github.com/kianograph/windbro-android/blob/android-tv/.github/workflows/apk.yml) targets `android/arm,android/arm64` for Universal ARM.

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
