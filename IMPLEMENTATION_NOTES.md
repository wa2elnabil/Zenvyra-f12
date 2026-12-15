# Implementation notes

## Product behaviour (current)

| Area | Behaviour |
|---|---|
| Connect (default) | Connects to the **selected** or **pinned** server. No ranking. |
| Smart Connect | **Opt-in** (`smartConnectEnabled`). Tests eligible servers in the Home country, ranks by successful **proxy** latency (not TCP alone), then connects. |
| Import | Adds nodes; may pick a random country / server. Does **not** run catalogue-wide tests. |
| Servers → TCP | Reachability probe only. |
| Servers → Speed | Full proxy path measurement. |
| Last connected | Persisted profile id; Manual sort places that server first in its group. |
| Leak-oriented defaults | DoH DNS, kill switch on, LAN bypass off (user-changeable). |

Historical pass notes below are retained for context; prefer this table when behaviour differs.

---

# Zenvyra-Bang — profile testing and subscription safety update

## Implemented

### Testing semantics
- DNS lookup time is measured separately from TCP socket-connect time.
- The proxy-latency test remains a real HTTPS request through the configured Xray outbound and is the primary usability metric.
- TCP and proxy measurements have independent timestamps. Running only one test no longer marks the other as timed out.
- Hysteria2 is excluded from TCP screening because it uses QUIC/UDP.
- Bulk profile testing can be cancelled from the Profiles header.
- Test history is retained when a subscription refresh returns the same stable profile IDs.

### Cleanup safeguards
- Automatic cleanup requires at least two failed proxy-test rounds, separated by at least 30 minutes.
- A successful proxy test resets the failure streak.
- Cleanup is skipped if no profile in the subscription is reachable.
- The active profile is protected in foreground and background update flows.

### Subscription safety and presentation
- Empty subscription responses are rejected.
- If a subscription previously had at least six nodes, a response with fewer than half that count is rejected and the previous profiles are retained.
- Refresh results report added, removed, and retained profile counts.
- Subscription cards show how many nodes have been tested and how many are currently working.
- Token-bearing URL paths are hidden in the card; the copy action still copies the full original URL.
- Provider-advertised update intervals are used per subscription. The global auto-update setting still controls whether automatic updates are enabled and is the fallback interval.

## Validation status

- ZIP integrity checked after packaging.
- Kotlin parser scan found no syntax diagnostics in the source tree.
- Gradle unit tests and APK compilation were **not run successfully** in this environment: the Gradle wrapper could not download Gradle 8.11.1 because `services.gradle.org` DNS/network access was unavailable. This is not a passing build claim.
- Run `./gradlew :app:testDebugUnitTest` and `./gradlew :app:assembleDebug` in an environment with Gradle distribution access and the Android SDK configured.

# UI redesign pass 3 — Profiles and diagnostics

## Implemented
- Added a persistent search field to Profiles. It matches profile name, server hostname/IP, endpoint, and protocol, and combines with the existing country/protocol filters.
- Empty-state recovery now clears both the text query and structured filters.
- Added a diagnostic summary card that distinguishes in-progress, failed, warning, and completed-success states.
- The summary gives targeted next checks for common failure classes (network, system DNS, server TCP reachability, TLS, proxy path, and exit-IP probe).
- The DNS guidance explicitly avoids treating the configured DNS path as proof of a leak.

## Validation
- ZIP integrity checked after packaging.
- Gradle unit tests attempted but could not start: wrapper download failed with `UnknownHostException: services.gradle.org` while fetching Gradle 8.11.1.
- APK compilation therefore remains unverified.

## UI redesign pass 4

- Logs screen now supports free-text search across the currently selected log source, in addition to source and severity filters.
- Added visible error and warning counts for the filtered result set.
- Improved app-log severity heuristics so common retry, timeout, fallback, and degraded-state messages are surfaced as warnings rather than ordinary info.
- Kept the existing log source, sharing, clearing, and Xray log-level controls intact.
- No VPN service, tunnel lifecycle, proxy protocol, subscription parsing, or persistence behavior was changed in this pass.

Verification: ZIP integrity and source-level checks only. Full Gradle tests/APK build remain blocked because pinned native artifacts cannot be downloaded in this environment (DNS resolution for github.com fails).

## 2026-12-06: country selection and Smart Connect behavior

- Added persisted `homeCountryRandom` and `smartConnectEnabled` settings. The random-policy default is inferred from an empty country for legacy settings without the new field, preserving existing non-empty country choices as manual choices.
- Removed random-country replacement from import/detection when the user has manually locked a country.
- Normal Home connection in random mode chooses a random country/server. Manual country mode selects only matching nodes and reports when none exist.
- Smart Connect uses fresh results from the current run only. Successful proxy-response measurements determine the order; TCP-only results are insufficient to connect.
- The VPN service retries the saved ranked candidate list when initial tunnel setup fails.
- Manual server pinning bypasses Smart Connect until the user returns to automatic selection.

## Theme visual redesign pass (2026-12-06)

- Strengthened shape language: Sci-Fi and Cyberpunk now use `CutCornerShape` (and asymmetric cuts for Cyberpunk) so cards and controls read as HUD / neon-edge UI instead of rounded Material.
- Refined color schemes for Medieval, Sci-Fi, Steampunk and Cyberpunk for deeper material feeling and higher neon contrast.
- `ZenvyraButton` and `SectionCard` now vary border width, elevation, fill and gradient intensity per theme so the same component family feels different under each identity.
- Cleaned two safe-but-ugly null assertions (`!!`) in ProxyVpnService recheck path and HomeScreen selected-profile display.
- Added `docs/THEME_VISUAL_IDENTITY.md` documenting the intended visual language of each of the seven themes.

## Theme visual redesign – second pass

- RadarPowerButton completely differentiated: hexagonal frames (Sci-Fi), gear rings (Steampunk), heraldic arcs (Medieval), neon broken rings + trails (Cyberpunk), classic radar (AMOLED/Dark/Light). Orb shapes and ring styles vary; labels remain neutral (START / WAIT / STOP).
- EmptyState, StatTile, ProtocolBadge, StatusPill, LatencyChip now use theme-specific shapes and borders.
- Bottom navigation Surface elevation and border thickness adapt to the active theme.
- No functional or navigation changes; pure visual identity deepening.
