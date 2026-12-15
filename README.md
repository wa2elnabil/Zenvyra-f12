# Zenvyra

**Privacy that moves with you.**

Zenvyra is a native Android VPN/proxy client for **VLESS / REALITY, Trojan, Shadowsocks and Hysteria2**.
Kotlin + Jetpack Compose (Material 3) UI, a dedicated `:vpn` process for the data plane, Xray-core for
the protocols, and hev-socks5-tunnel as the TUN → SOCKS5 bridge.

> **Legal:** Zenvyra is provided for personal, lawful use only. Users are responsible for complying
> with the laws and network policies that apply to them. The maintainers do not operate, endorse or
> provide proxy servers.

**License:** [Apache-2.0](LICENSE) · [NOTICE](NOTICE) · [Release pipeline](docs/RELEASE.md) · [Fastlane metadata](fastlane/metadata/android/en-US/)

## Brand identity

See [`docs/branding/BRAND_GUIDE.md`](docs/branding/BRAND_GUIDE.md) for the logo, slogan, color palette, and asset usage.

![Zenvyra brand identity](docs/branding/zenvyra-brand-banner.png)

## UI design system

See [`docs/UI_DESIGN_SYSTEM.md`](docs/UI_DESIGN_SYSTEM.md) for the shared visual language, screen-level design rules, state semantics, and UI engineering constraints.

## Screenshots

The images below are **placeholders**; replace them with real device captures before publishing the
repository or a release.

| Home | Servers |
|---|---|
| ![Home screen placeholder](docs/screenshots/home.svg) | ![Servers screen placeholder](docs/screenshots/profiles.svg) |
| **Subscriptions** | **Settings** |
| ![Subscriptions screen placeholder](docs/screenshots/subscriptions.svg) | ![Settings screen placeholder](docs/screenshots/settings.svg) |

## Supported protocols

| Protocol | Share link | Transport notes |
|---|---|---|
| VLESS | `vless://` | TLS, REALITY, WS, gRPC, XHTTP, TCP; UUID + flow |
| Trojan | `trojan://` | TLS/SNI, WS, gRPC, TCP |
| Shadowsocks | `ss://` | SIP002 and legacy links; AEAD methods |
| Hysteria2 | `hysteria2://`, `hy2://` | QUIC/TLS, salamander obfuscation, port hopping |

Hysteria2 is handled by **Xray-core's native `hysteria` outbound** through libXray. There is no separate
`libHysteria2` dependency, and no sing-box dependency, in this project. See [NOTICE](NOTICE) for the
license implications and [Native dependency policy](#native-dependency-policy).

## Features

- **Import** subscription URLs (Base64 or plain-text lists) or individual share links (`vless://`, `vmess://`, `trojan://`, `ss://`, `hysteria2://` / `hy2://`). Quota and expiry come from `Subscription-Userinfo` when the provider sends it.
- **Servers** grouped by subscription. Select, pin, reorder, delete, and clean up broken or duplicate entries.
- **Last-connected server** is remembered and sorted to the top of its group in Manual sort so you can find it quickly.
- **Optional measurements** (user-triggered only):
  - **TCP** — host reachable within a short timeout (not a proof the proxy works).
  - **Response test** — real HTTP check through the server’s own protocol (`pingBatch` to a generate_204 endpoint).
- **Connect** uses the selected or pinned server by default. **Smart Connect** is opt-in: when enabled, Home tests eligible servers in the chosen country, ranks by successful proxy response time, and connects to the winner.
- Import and country selection do **not** bulk-test the catalogue.
- Live upload/download rates and session duration while connected.
- Per-app routing (all apps, allow-list, or disallow-list). Zenvyra excludes its own package from the tunnel.
- Defaults oriented toward fewer leaks: DNS-over-HTTPS, kill switch on, LAN bypass off (all adjustable in Settings).
- Themes: AMOLED, Dark, Light, Medieval, Sci-Fi, Steampunk, Cyberpunk.
- Foreground VPN notification with disconnect; tunnel state lives in the `:vpn` process.
- MMKV multi-process storage; 16 KB page-aligned native libraries on 64-bit ABIs.

## Home screen

Home stays compact and connection-focused:

- Connection status, session timer, and the primary connect / disconnect control.
- Selected server card and country policy (random or fixed).
- **Smart Connect** toggle (off by default). When on, Connect measures and ranks before opening the tunnel; when off, Connect uses the selected server only.
- Live traffic totals while connected.

Server lists and subscription management live under **Servers** and **Settings → Subscriptions**.

## Protection levels (Home)

While connected, Home shows a short protection label:

| Label | Meaning |
|-------|---------|
| **Strong protection** | Kill switch on, and the server uses an encrypted path (TLS / REALITY / Shadowsocks / Hysteria2). |
| **Moderate protection** | Kill switch on, but this server uses no TLS (`security=none`). |
| **Weak protection** | Connected with kill switch **off** — traffic may use the normal network if the tunnel drops. |

## Country detection

- On import, countries come from a **local IP database** (no network call).
- **Update country database** (Settings) refreshes that local file.
- **Recheck countries online** is explicit only; it uses RIPE Stat and only updates each server’s country field — it does not change connect settings.

## Architecture

```text
┌──────────────────────────── UI process ────────────────────────────┐
│ Compose UI ── AppViewModel ── Repositories ── MMKV                  │
│                         │ AIDL state / startService intents         │
└─────────────────────────┼───────────────────────────────────────────┘
                          ▼
┌──────────────────────── :vpn process ───────────────────────────────┐
│ ProxyVpnService (VpnService, foreground)                            │
│   │ ParcelFileDescriptor (fd kept open; detachFd() is never used)   │
│   ▼                                                                 │
│ hev-socks5-tunnel (JNI) ── 127.0.0.1:<ephemeral SOCKS5> ── libXray   │
│                                                        │            │
│                                                        ▼            │
│                                  VLESS / Trojan / SS / Hysteria2    │
└─────────────────────────────────────────────────────────────────────┘
```

Key invariants:

1. Xray/Hysteria do not read packets from the TUN fd; **hev-socks5-tunnel is mandatory**.
2. TUN IPv4 `10.255.0.2/32`, IPv6 `fc00::2/128`, MTU `1500` and the hev YAML must match.
3. The app is excluded from the tunnel, and libXray receives a `VpnService.protect(fd)` controller.
4. Startup order is TUN → hev → Xray → SOCKS-ready → `CONNECTED`; shutdown is Xray → hev → close PFD.
5. A failed SOCKS probe or config test produces `Core failed to start: …` / `Core config failed: …`,
   never a false `CONNECTED`.

More detail: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Build

### Prerequisites

- JDK 17
- Android SDK platform 35 and build-tools 35.0.0
- `curl`, `unzip`, and `sha256sum`
- Optional, for `--from-source`: Go 1.27.x, Python 3, git, and Android NDK 27+

```bash
cp sdk.properties.example local.properties   # set sdk.dir
./scripts/verify.sh                            # fetch native libs, run JVM tests, build debug APKs
```

The app builds one APK per CPU architecture (`arm64-v8a`, `armeabi-v7a`, `x86_64`, and `x86`). A universal APK is intentionally disabled: it bundles every native architecture and can be dramatically larger without providing any benefit on a single phone. For a OnePlus 13, install `app-arm64-v8a-debug.apk`.

**Build without a local Android SDK:** every push to `main` automatically starts **Build and publish Android debug APKs**. You can also start it manually from **Actions → Build and publish Android debug APKs → Run workflow**. The workflow runs JVM unit tests and builds four ABI-specific APKs. Unit tests and APK packaging run in separate jobs, so a test failure does not block APK generation. After a successful package build, each APK is uploaded as its own individual Actions artifact and as a separate GitHub Release asset. Open the release linked in the workflow summary for direct `.apk` downloads.

The release assets are debug builds and are automatically debug-signed by Android Gradle Plugin, making them suitable for installation/testing. This workflow intentionally does not build release variants.
### Rebuild native dependencies from source

```bash
./scripts/fetch-native-libs.sh --from-source
```

This clones the pinned upstream tags, builds `libXray.aar` with gomobile/NDK, builds
`libhev-socks5-tunnel.so` for all four ABIs with `APP_PLATFORM=android-21`, and places the outputs in
the ignored paths. Building libXray is heavy (Go runtime + NDK); the default fetch mode is recommended
for normal development.

### Native dependency policy

The source repository intentionally **does not commit** these redistributed build artifacts:

- `app/libs/libXray.aar` (51 MB, MIT wrapper + MPL-2.0 Xray-core)
- `app/src/main/jniLibs/<abi>/libhev-socks5-tunnel.so` (MIT)

`scripts/fetch-native-libs.sh` downloads the exact pinned upstream releases and verifies SHA-256, or
rebuilds them from source. The release APK attached to GitHub Releases contains the compiled artifacts.

`libHysteria2` is **not** a dependency of this project; Hysteria2 support comes from Xray-core. Do not add
a second Go runtime to the `:vpn` process: libXray and libHysteria2 would each embed a Go runtime and can
crash the process. If you add a new native component, update [NOTICE](NOTICE) and the fetch script.

## Project layout

```text
app/src/main/java/com/zenvyra/app/
  core/              libXray JSON bridge, Xray config builder, CoreManager, tun2socks
  data/model/        ProxyProfile, Subscription, VpnSettings, VpnStatus
  data/net/          OkHttp subscription fetcher, latency tester
  parser/            Share-link and subscription parsers
  data/repo/         Subscription/Profile repositories
  data/store/        MMKV-backed AppStore
  service/           ProxyVpnService, VpnController, AIDL contract
  ui/                Compose screens (home, profiles, subscriptions, settings)
  util/              Base64, formatting, ports, TUN address helpers
app/src/main/aidl/    IVpnService + IVpnStateListener
scripts/              Native dependency fetch/build script
docs/                 Architecture, UI design, testing, verification, and audit notes
```

## Testing

```bash
./gradlew :app:testDebugUnitTest
```

26 JVM tests cover the parsers, Base64, subscription metadata, Xray config assembly and structural
config validation. On-device integration/leak/lifecycle steps are in [docs/TESTING.md](docs/TESTING.md).
The build/verification record for the last checked build is in [docs/VERIFICATION.md](docs/VERIFICATION.md).

### Pipeline diagnostics

```bash
adb logcat -s ZenvyraPipeline
```

The log contains the raw TUN fd, MTU, IPv4/IPv6, local SOCKS port, protocol/core type, tun2socks start,
Xray config test/start, SOCKS readiness, the first 20 `protect(fd)` results and shutdown order.

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for the current changes and historical release notes.

## Known limitations

- **Hysteria2 TLS options:** current Xray-core rejects `insecure=1`, `pinSHA256` and `obfs=gecko` links.
  Salamander obfuscation and port hopping are supported. A provider that requires insecure TLS needs a
  separate Hysteria core process.
- **Shadowsocks SIP003 plugins:** plugin strings are parsed for display, but Xray-core does not execute
  SIP003 plugins. A plugin-dependent SS server will not work.
- **hev prebuilt:** the fetched 2.20.0 binary is compiled against API 29. The manifest is `minSdk 21`;
  use `--from-source` (which builds with `APP_PLATFORM=android-21`) if you need verified Android 5 support.
- **On-device validation:** the headless build environment used for this import could build and unit-test
  the project, but could not run `adb`/a real VPN session. Follow [docs/TESTING.md](docs/TESTING.md) before
  publishing a release.
- TCP latency testing measures a TCP handshake; the separate HTTP column is the end-to-end protocol
  measurement. Both are direct from the UI process, not through the active tunnel.
- The real HTTP latency test starts a temporary Xray instance in the UI process. This is separate from
  the `:vpn` process's Go runtime; avoid adding another Go library to the UI process.

## Security

- `android:allowBackup="false"`; subscription credentials are not backed up.
- No secrets, keystores or `local.properties` are tracked.
- Credentials are never logged.
- The app excludes itself from the VPN, so Zenvyra subscription refresh and latency-test traffic bypasses the
  tunnel by design.
- `QUERY_ALL_PACKAGES` is used only by the per-app routing picker. If you publish on Google Play, provide
  the required policy justification or remove the picker.

## License

Project code: **Apache License 2.0** (see [LICENSE](LICENSE)).
Third-party components: see [NOTICE](NOTICE).

## Publishing

The GitHub Actions workflow builds **debug** APKs on pushes to `main` and on manual dispatch. Each ABI APK
is uploaded as an individual Actions artifact and attached to a prerelease GitHub Release. For ARM64 phones,
download `app-arm64-v8a-debug.apk`.

For a manually signed release build, provide the four signing environment variables documented in
`app/build.gradle.kts` (`ZENVYRA_KEYSTORE_PATH`, `ZENVYRA_KEYSTORE_PASSWORD`, `ZENVYRA_KEY_ALIAS`, and
`ZENVYRA_KEY_PASSWORD`) and run:

```bash
bash ./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Do not distribute an unsigned release build. Keep keystore files and passwords outside the repository.


## CI artifacts and storage

GitHub Actions **artifact storage is separate from Releases**. If uploads fail with
“Artifact storage quota has been hit”, delete old workflow artifacts under
**Actions → Artifacts** (or wait for retention expiry). Debug APKs are still published
as **individual GitHub Release assets** when the release step succeeds.
