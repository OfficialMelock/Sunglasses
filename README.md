# Sunglasses (Android)

**Publisher:** OfficialMelock · **Version:** `4.4.0` · **License:** GNU GPL-3.0  
**Application ID:** `com.officialmelock.sunglasses`  
**Languages:** English & German (`EN / DE`) with automatic OS language detection + in-app switcher  
**Website:** [officialmelock.github.io](https://officialmelock.github.io) · **Support:** [ko-fi.com/officialmelock](https://ko-fi.com/officialmelock)

Modular Android security & privacy suite built with Kotlin & Jetpack Compose (Material 3 Dark Theme) featuring **10 dedicated privacy modules** (including Wi-Fi Hidden Camera Scanner), full **English & German localization**, and dedicated **`github` / `play` distribution flavors**.


## Real Android 16 Screenshots & Walkthrough

![Sunglasses Real Android Walkthrough](docs/media/demo.gif)

| Master Password, 10-Module Hub & DNS-VPN | Privacy Modules, System Health Scan & Settings |
| :---: | :---: |
| ![Master Password Modules VPN](docs/media/01-modules-lock-vpn.png) | ![Modules Health Scan Settings](docs/media/02-health-modules-settings.png) |

## Modules & Highlights
1. **Password Lock, Decoy Vault & Panic Escape:** PBKDF2-HMAC-SHA256 + Android Keystore (AES-256-GCM), optional **Decoy Password** opening a clean empty vault, **Flip-to-Escape** & screen-off instant lock, **Intruder Selfie**, encrypted `.sgbackup` offline export/import.
2. **Secure WebBrowser (Multi-Tab + Vault Capture):** Encrypted tabs, ad/popup/redirect blocker, direct encrypted HTML5/HLS video & EXIF-stripped image capture into the Vault.
3. **System Health & Backdoor Check:** Scans for ADB, root, foreign MITM certs, accessibility/notification spies, X.509 signature audit & 1-click hardening guidance.
4. **Network & Anonymity Check + 1-Click Super Protection:** Local IPv4/IPv6 DNS split-tunnel adblock VPN + Orbot/Tor integration (`:8118` HTTP & `:9050` SOCKS5).
5. **Encrypted Media Vault:** 64-KB-chunk AES-256-GCM media safe with per-file 256-bit DEK, zero-plaintext video player, and polyglot/malware scan.
6. **EXIF & GPS Photo Scrubber:** Inspect and wipe GPS/camera/timestamp metadata directly in RAM.
7. **Ghost-Cam:** Capture photos in RAM straight into the encrypted Vault — zero traces in Gallery, DCIM, or cloud sync.
8. **Phishing & Link Inspector:** Resolves shortlinks safely via `HEAD` requests without loading JS and flags spoofing, punycode, IP links & APK traps.
9. **Secret Notes & BLE Tracker Radar:** Hardware-encrypted notes plus live BLE detection for hidden AirTag, SmartTag, Tile & Find My trackers.
10. **Wi-Fi & Hidden Camera Scanner:** Detects hidden IP cameras on Wi-Fi (`RTSP`/`ONVIF`/`UPnP`), camera hotspots, plus offline magnetometer & optical/IR lens checks.

## Distribution Flavors & Build from Source
Sunglasses defines two Gradle product flavors (`dimension = "distribution"`):
- **`github`** (`ENABLE_EXTERNAL_DONATIONS = true`): GitHub direct-release build including the optional Ko-fi support button in Settings.
- **`play`** (`ENABLE_EXTERNAL_DONATIONS = false`): Google Play Store build with external donation links hidden to comply with Google Play Payments Policy.

```powershell
# Run JVM unit tests (github flavor)
.\gradlew.bat testGithubDebugUnitTest

# Build release APKs / bundles per distribution flavor
.\gradlew.bat assembleGithubRelease
.\gradlew.bat assemblePlayRelease
```
*(Configure your own Android signing keystore locally before building signed release APKs — never commit keystores to Git.)*

## License
Licensed under **GNU GPL-3.0** — see [LICENSE](LICENSE).

## Support
100% free, open source, and ad-free. Voluntary tips welcome at [ko-fi.com/officialmelock](https://ko-fi.com/officialmelock).
