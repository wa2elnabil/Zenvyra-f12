## 2026-12-12 — Random/country switch candidate fix

- Fixed active random-country and explicit-country switches reconnecting to the previous server when `LastConnect` still contained the previous connection's candidate list.
- `reconnectToSelectedServer()` now persists the newly selected target as the sole candidate after the old tunnel is fully disconnected and immediately before issuing the new connect request. This matches the manual server-switch path and prevents stale candidates from overriding the selected country/server.
- Added a diagnostic log containing the requested reconnect target, profile ID, reason, and candidate ID.

## Plan pass 9–14 (2026-12-12)

- Smart Connect: bounded TCP concurrency (16), TCP screen cap (120), clearer TCP / response progress; response tests still decide the winner.
- Diagnostic logs redact share-link credentials.
- Terminology: prefer “server” / “response test”; subscriptions UI uses server counts.
- CI builds five debug APKs (four ABI + universal) with checksums and release assets.
- README: VMess, protection levels, country detection; changelog this section.

## Documentation and copy pass (2026-12-10)

- Aligned README feature list and Home description with current behaviour: selected-server connect by default, opt-in Smart Connect, no bulk test on import, last-connected sort on Servers.
- Clarified Settings section blurbs and option subtitles (DNS, kill switch, post-update testing, Smart Connect).
- Refreshed implementation notes and key KDoc so comments describe what the code does today.

# Changelog

## 2026-12-07 — Complete Zenvyra identity replacement

- Replaced all previous product-name references with **Zenvyra** and the slogan **“Privacy that moves with you.”**
- Changed Android namespace and application ID to `com.zenvyra.app`; moved Kotlin and AIDL source trees to the matching package.
- Renamed app/application classes, Compose root, theme identifiers, logging/work identifiers, persistent MMKV store ID, CI labels, signing environment variables, docs and screenshots.
- Removed the former product-specific URI scheme; standard proxy/import URI schemes remain supported.
- See `BRAND_RENAME.md` for the installation and build implications.

## Zenvyra rebrand (2026-12-07)

- Renamed the user-facing Android app to **Zenvyra** with the slogan **Privacy that moves with you.**
- Replaced the launcher icon with a custom cyan-blue-violet ribbon Z mark and added an adaptive icon for Android 8+.
- Added the Z mark to the Home header and updated the notification, VPN session, widget, Settings About section, and diagnostic report branding.
- Kept the application ID, Kotlin package names, persisted data keys, VPN actions, and share-link schemes unchanged to avoid breaking upgrades or imports.
- Added brand artwork and a usage guide under `docs/branding/`.

## Six visual themes and stable random-country selection (2026-12-06)

- Added six selectable visual themes: AMOLED, Light, Medieval, Sci-Fi, Steampunk, and Cyberpunk.
- Reworked the Home country selector into a searchable chooser with a dedicated Random country tile and server counts.
- Random country now resolves once and persists across disconnect/reconnect, subscription imports, and background country detection. Choosing Random again explicitly requests a new draw.
- Smart Connect uses the same persisted resolved country rather than rerolling on each invocation.

## Manual server selection disables Smart Connect (2026-12-06)

- Choosing a server manually now pins that server and disables Smart Connect in one settings update.
- Any in-progress Smart Connect operation is cancelled and its progress is cleared.
- The Home toggle observes the persisted settings state and therefore switches OFF immediately.

## Unreleased — beginner-friendly UI refinement (2026-12-05)

- Moved Home's background server-testing indicator from above the dashboard to a fixed bottom status panel with a cancel action.
- Renamed the Servers actions to **TCP check** and **Proxy test**, and added an explanation: TCP checks address/port reachability; Proxy test sends a real HTTPS request through the proxy and measures response latency, not download throughput.
- Server result chips now identify whether the displayed result is a Proxy or TCP measurement; sort labels distinguish the two.
- Rewrote Settings descriptions in plain language, added a beginner note, clarified DNS, Smart Connect and per-app routing choices, and renamed advanced options by their practical effect.
- Refined shared cards with softer tonal gradients, clearer outlines and more consistent corner radii.
- Restored the Compose delegated-state imports in HomeScreen.

## Unreleased — application-wide visual refinement

- Unified screen headers, card surfaces, corner radii, outlines, and typography to make Home, Servers, Subscriptions, Settings, and Diagnose feel like one product.
- Tightened header and navigation-bar spacing to reclaim vertical space without removing controls.
- Refined subscription cards and quota bars; guarded quota visualization against a zero-total value.
- Improved Settings section descriptions and allowed longer switch explanations to wrap cleanly.
- Improved diagnostic screen hierarchy and spacing for easier scanning.
- Corrected the Servers row state label: a chosen profile is now shown as **Selected**, not **Connected**. The row action is **Select**, reflecting that it chooses a profile rather than starting the VPN.
- Preserved Light, Dark, AMOLED, and System palettes and kept VPN/data-plane behavior unchanged.

## Unreleased — compact Home and documentation pass

- Reworked Home around one compact connection card: state, session duration, power control, and selected server stay together.
- Reduced the power control footprint to give live transfer stats more room above the fold.
- Removed the synthetic traffic sparkline. It repeated current upload/download rates and could be mistaken for historical traffic.
- Removed the duplicate connected-server detail card; the selected-server summary remains the single source of connection context on Home.
- Updated user-visible product naming and clarified Home copy.
- Reviewed source comments and refreshed current-facing project documentation; historical audit notes remain labeled by their original pass.

## Unreleased

- **One Import dialog** for Servers, Settings → Subscriptions and Home: paste a server link (or several) or a subscription URL and it detects which one it is.
- **Subscriptions moved** from Home to Settings → Subscriptions; Home is only the connect screen now.
- **Servers tab:** the search box is gone (country/protocol filters and sorting stay).
- **After an import** the app now measures instead of picking by list order: TCP-sweeps the servers (32 at a time), then always re-measures a shortlist through the real proxy path and selects the fastest.
- **Background "best server"** no longer trusts stored numbers: the shortlist (quickest by TCP, a few Hysteria2 nodes, and the previous leaders) is re-measured every time.
- CI uploads each APK as its own unzipped artifact (plus the GitHub Release assets).


## Pass 19b — Servers list UI (mockup parity)

- Renamed **Profiles** tab to **Servers**.
- Server rows redesigned like premium VPN country lists: flag disc, name, country/protocol/endpoint, latency pill, primary **Connect** / **Connected** action, overflow menu for test/share/edit/delete.
- Home hero already uses large timer + radar power + location card; removed redundant testing text under Location picker.

## Pass 19 — Best of both (Pass18 + Duck cyber UI)

Merged the production-complete **Pass 18** tree with the premium visual language from **zenvyra-duck**:

- **RadarPowerButton** on Home (radar rings + rotating dots + START/STOP orb) while keeping Material 3 Light/Dark/AMOLED/System.
- **TrafficSparkline** under the upload/download tiles for a live traffic feel.
- **RadialSpeedGauge** component available for stats surfaces.
- Kept the full VPN data plane, Smart Connect batching, logs redaction, tests, Gradle wrapper, and GitHub Actions from Pass 18.
- Duck’s incomplete/simplified service & store layers were **not** used (they would regress reliability).

## Pass 18b — pre-publish debug pass

- **Disconnect** now cancels in-flight Smart Connect *and* background ranking (`findJob`), and clears both progress streams so the Home hero cannot stay stuck on “Testing…”.
- **Home connect button** treats `findingProgress` the same as Smart Connect progress: tap cancels testing instead of starting a second connect.
- **Subscriptions** error text no longer force-unwraps `lastError` (uses `orEmpty()` after a null/blank guard).

## Pass 18 — Premium UI polish + Smart Connect progress

### UI
- **Home connection hero** surfaces both Smart Connect and finding progress in the main status text, with a pulsing Connect orb while servers are measured or the tunnel is establishing.
- **Profiles** shows a live testing banner (`Testing N servers…` + Cancel) while bulk tests run; indicators clear progressively as batches finish.
- **Logs export** redacts share links, UUIDs, passwords, tokens, and basic-auth credentials before sharing.
- Preserved Material 3 premium system: Light / Dark / AMOLED / System, dashboard-first Home, shared cards, and semantic status colors.

### Testing pipeline
- **Smart Connect progress** no longer stays at `0/N` for the entire run. Proxy latency tests now run in batches of 5 (matching libXray `pingBatch` limit) and the progress string advances after each batch.
- **Bulk Test Servers** clears per-profile testing indicators as TCP finishes (when HTTP is not requested) and as each HTTP batch completes, so the UI is not frozen until the whole set is done.
- TCP connectivity remains independent of proxy latency; Hysteria2 continues to skip meaningless TCP probes.

## UI refresh — Premium dashboard

- Refined the dark palette around deeper navy surfaces, indigo primary actions, and clearer surface separation.
- Updated shared cards and traffic tiles with consistent 18 dp corners, subtle outlines, and calmer elevation.
- Rebuilt the Home connection area as a centered dashboard hero with a larger connection control, explicit state messaging, and a clear connection-duration label.
- Increased screen gutters and vertical rhythm for a less crowded layout while preserving existing navigation and callbacks.
- Masked the LAN SOCKS password in the Settings summary so the secret is not displayed in plain text.
- Retained the existing System, Dark, Light, and AMOLED theme modes.

## Unreleased (review fixes)

- **Smart connect** waits for the result of the node it just started (it used to read the previous state and race through every candidate, ending on the slowest one); it now tries at most 8 reachable nodes.
- A node chosen on **Profiles** is now what Home connects to (with "Use the fastest instead"); background auto-select no longer overrides it.
- **DNS:** Xray has no DNS-over-TLS, so DoT is removed (old settings become DoH). DoH now actually applies to app queries (port-53 traffic is handed to the core's DNS module); the TUN DNS address is derived from the configured server.
- **Kill switch** now really blocks traffic: the TUN stays up with no reader when the core fails or is being replaced, instead of closing and leaking.
- **LAN share** requires a password (user `zenvyra`) and cannot reach the phone's own LAN.
- Notification **Recheck/Connect** button now works; health monitor needs 3 failed probes before failing over; failover candidates follow the node you picked.
- **Diagnose** reports the exit IP measured through the tunnel (it used to show the direct IP while connected, and the report dropped it), checks TLS with the node's SNI, and runs a real protocol test when disconnected.
- Node de-duplication no longer merges nodes that differ in SNI, host, path, flow or REALITY id.
- Intent mode chips now apply their tuning.

## Unreleased

- **Home** only selects a country; the app tests that country’s nodes and picks the fastest. Specific nodes are chosen on the Profiles tab.
- Country filter lists stay **alphabetical** (selected/connected country is never pinned to the top).
- **DNS modes:** Plain, DNS-over-HTTPS (DoH) and DNS-over-TLS (DoT), configurable in Settings.
- **Diagnose** screen (Settings → Diagnose): one-tap network, DNS, server, TLS, proxy, exit IP and leak-signal report with share.
- **AppViewModel** split: smart connect, country detection and post-update helpers under `ui/vm/`.
- Unit tests restored/extended (`ProfileFilter`, `Countries`, DNS config) and run in CI before the APK build.

## 1.1.0

- Per-architecture APKs (arm64-v8a, armeabi-v7a, x86, x86_64) plus a universal one; arm64 is about a quarter of the old size.
- Release builds are minified and resource-shrunk; every build is signed with the same key so updates install over each other.
- Certificate pinning (with a "Fetch from server" button) replaces the removed "allow insecure" option.

# Changelog

## 1.0.1 — connection pipeline and latency testing

### Connection pipeline

- **Correct startup order:** the service now builds/validates the Xray config, creates the TUN
  (`ParcelFileDescriptor`), starts hev-socks5-tunnel with the raw TUN fd and the allocated loopback
  SOCKS port, then starts Xray. The UI is set to `CONNECTED` only after the SOCKS listener answers.
- **Correct shutdown order:** stop Xray first, then tun2socks, then close the TUN fd. The PFD is never
  detached.
- **Hard readiness check:** poll `127.0.0.1:<socks_port>` with a TCP connect every 200 ms for 3 s.
  Failure returns a visible `Core failed to start: …` state instead of a false `CONNECTED`.
- **Config validation:** `XrayConfigValidator` checks the generated JSON structure (one loopback SOCKS
  inbound, expected port, supported proxy outbound, direct/blackhole outbounds, unique tags, DNS
  servers). Immediately before starting, libXray's real `testXray` constructor validates the config.
- **Socket protect:** libXray's dialer/listener controller is registered before Xray starts, and every
  `protect(fd)` result is logged. The app is also excluded from the VPN, so core sockets cannot loop.
- **Diagnostics:** `adb logcat -s ZenvyraPipeline` shows the raw TUN fd, MTU, IPv4/IPv6, local SOCKS
  port, protocol/core type, tun2socks start, Xray config test/start, SOCKS readiness, protect results
  and shutdown order.
- **Bounded core test:** config construction is validated before installing a bad tunnel; a failed
  bridge or core tears down in reverse order and publishes an error.

### Latency testing UI

- **TCP test:** direct 3 s `Socket.connect()` to each profile's host/port.
- **HTTP test:** protocol-level HTTP HEAD via libXray `pingBatch` to
  `https://www.gstatic.com/generate_204`, giving a real end-to-end RTT through VLESS/Trojan/SS/Hysteria2.
- **Bulk testing:** per-subscription test button plus test-all, with TCP concurrency capped at 8;
  libXray HTTP batches are capped at 5 and run sequentially.
- **In-place results:** TCP and HTTP values update as they arrive and are persisted in MMKV.
- **Color thresholds:** green `<200 ms`, yellow `200–800 ms`, red `>800 ms` or timeout. Untested
  profiles show a neutral dash.
- **Sorting:** after a bulk test the subscription is reordered by HTTP latency, then TCP latency.
- **Cancellation:** leaving Profiles cancels all test coroutines; starting another subscription test
  cancels the previous one.
- **No tunnel test traffic:** the UI app's UID is excluded from the VPN in every routing mode, so test
  sockets go direct; the HTTP tester uses a temporary Xray instance in the UI process, separate from
  the `:vpn` core.

## 1.0.0 — initial import

Initial Android client with Compose UI, subscription parser, MMKV persistence, per-app routing,
hev-socks5-tunnel, libXray and VLESS/Trojan/Shadowsocks/Hysteria2 support.

## Profile testing and subscription safety

- Split DNS resolution, TCP connect, and end-to-end proxy latency into distinct measurements.
- Store TCP and proxy test timestamps independently so a one-metric test cannot make the other metric look like a timeout.
- Label the end-to-end HTTP probe as proxy latency in the Profiles UI; Hysteria2 is explicitly marked as not applicable for TCP screening.
- Added a cancel control to the bulk profile test action.
- Preserve test history across subscription refreshes for stable profile IDs.
- Automatic unavailable-node cleanup now requires two proxy failures at least 30 minutes apart, skips cleanup when all nodes fail, and protects the active profile (including background updates).
- Subscription cards show tested/working node counts and hide token-bearing URL paths; the copy action still copies the original URL.
- Reject empty or suspiciously truncated subscription responses (less than half the previous node count when at least six nodes existed), preserving the old profile list and surfacing an error.
- Show added/removed/retained node counts after refresh.
- Honor provider-advertised update intervals per subscription, with the global update setting remaining the master enable/disable and fallback interval.

## Unreleased — subscription review workflow

- Added a non-destructive subscription refresh preview with added/removed/retained counts.
- Added stale-preview protection and visible subscription refresh errors.
- Replaced silent multi-subscription refresh with an explicit review-first flow.

## UI Redesign Pass 5

- Added app-routing list filters for all, selected, and unselected installed apps.
- Clarified installed selections and surfaced selected package names that are no longer installed.
- Preserved the existing routing mode and package-selection persistence behavior.
- Changed live log auto-follow so new entries do not pull the reader away from older log lines when they have scrolled upward.
- Kept VPN service, tunnel configuration, protocol parsing, and persistence schemas unchanged.

## UI Redesign Pass 13 — finalized visual system

- Finalized the four theme modes: AMOLED black, deep navy Dark, clean Light, and automatic System.
- Rebuilt the Material 3 color palettes with coordinated primary/secondary/tertiary roles, readable surface hierarchy, and semantic connection/error colors.
- Completed the typography scale and shared shape tokens so headings, body copy, labels, dialogs, and cards use one consistent visual language.
- Refined shared screen headers, section cards, and bottom navigation elevation.
- Updated the Appearance section with live theme description and color preview; theme changes still persist through the existing settings model.
- Standardized the App Routing header and improved log-line separation and readability.
- Preserved VPN behavior, Xray configuration, profile/subscription data, settings persistence, and navigation routes.


## Build pipeline Pass 15

- Separated JVM unit tests from APK packaging so test failures no longer prevent debug APK generation.
- Added an Actions artifact containing all five ABI-specific/universal APKs and a SHA-256 manifest.
- Retained individual GitHub Release APK assets and added exact filename/non-empty-file checks before publishing.
- Updated build documentation to match the actual debug-only verification script and new artifact delivery paths.

## Country policy and opt-in Smart Connect (2026-12-06)

- Random country is the default Home policy. A random country and server are chosen for ordinary automatic connections; the policy is retained across launches.
- A manually selected country is persisted as a hard boundary. Importing subscriptions or completing country detection no longer silently replaces it. If no matching server exists, Home reports that instead of switching countries.
- Added a Home Smart Connect toggle, OFF by default. When enabled, the Home connect action TCP-checks eligible servers, proxy-tests a shortlist, and ranks only successful real proxy-response measurements. TCP-only reachability is not treated as a working proxy.
- Smart Connect saves its ranked same-country candidates. If tunnel setup fails, the VPN service tries the next ranked candidate.
- A server explicitly selected on the Servers tab remains pinned and takes priority over Smart Connect until the user returns to automatic selection.


## Home country picker, theme artwork, and APK packaging (2026-12-06)

- Removed the country search field from the Home location chooser. Countries now appear in a compact two-column tile grid with flag, name, server count, and selected state.
- Added a dedicated dice-style Random Country button immediately beside the country selector.
- Added lightweight vector artwork to the app background for AMOLED (circuit traces), Medieval (castle/arch), Sci-Fi (HUD rings), Steampunk (gears), Cyberpunk (neon skyline), and Light (abstract orbits). Artwork is drawn at runtime and adds no bitmap assets.
- Disabled universal APK generation. CI now publishes only four ABI-specific APKs, avoiding the oversized all-architecture package.


## 2026-12-06 — Theme identity refinement

- Added bundled Inter, Lato, Noto Serif, and DejaVu Sans Mono font families with their license texts included in the source archive.
- Assigned theme-specific typography pairings: serif display typography for Medieval/Steampunk, technical monospace display typography for Sci-Fi, and distinct sans-serif systems for the remaining themes.
- Added theme-specific shape tokens and a reusable ZenvyraButton with per-theme surface, border, and elevation treatments; applied it to key Home actions and the Diagnostics action.
- Changed the main power control silhouette by theme (round, cut-corner, or rounded mechanical form).
- Kept decorative artwork behind the navigation content and removed the opaque content-pane fill that hid it.
- Kept the Home country chooser at six columns, with flag, country label, selection state, and server count.
- Corrected a duplicated click argument in the country selector.
- Android compilation was not verified in this environment because the Gradle 8.11.1 distribution could not be downloaded (network DNS unavailable).

## 2026-12-06 — Home controls, theme density, and copy refinement

- Restored short toast feedback for Random Country, including clear messages when a reconnect is needed or no servers have been imported.
- Removed the redundant Home disconnect/cancel control; the main power button remains the single connect/disconnect control. Background profile tests retain their own Stop tests action.
- Made the selected-server panel content-sized with a minimum height so larger text can expand it safely.
- Reduced the theme selector's vertical footprint and exposed all eight theme modes, including Dark and System.
- Clarified settings descriptions, server maintenance actions, cleanup confirmations, import guidance, and diagnostic wording.
- Restored the six-column country picker layout with more compact tiles.

## 2026-12-07 — independent server test results and country-detection review

- Servers now display TCP reachability and real proxy-test latency as two independent results. Running or updating one no longer visually hides the other.
- Each metric has its own untested, failed, or measured state. Hysteria2 correctly shows TCP as not applicable because it uses UDP/QUIC.
- Country detection now checks every resolved IPv4 address for a hostname. It reports a country only when all returned IPv4 addresses are covered by the bundled database and agree; it no longer trusts an arbitrary first DNS answer.
- Server rows now expose a disagreement between the detected IP country and a country encoded in the profile name instead of silently presenting them as if they agree.
- Added common country-name aliases such as USA and Britain, with token-boundary matching to avoid accidental substring matches.
- Re-importing an existing manual profile now preserves its custom SNI/host/path/certificate overrides, country result, test history, and failure counters instead of resetting those user-specific fields.
- The bundled GeoIP database remains IPv4-only and offline. IPv6-only hosts and stale/misclassified database entries cannot be authoritatively resolved by this dataset.


## Security hardening — DNS, IPv6 and lockdown

- Clarified the app kill switch boundary: it retains the TUN and drops traffic after a core failure while the VPN service remains alive; Android system lockdown is required for process-death and reboot protection.
- Updated the Android VPN settings guidance to enable both Always-on VPN and Block connections without VPN.
- Documented that Zenvyra always captures IPv6 traffic: enabled mode forwards it through tun2socks; disabled mode deliberately drops it instead of allowing physical-network fallback.
- Clarified DNS-over-HTTPS behavior: traditional port-53 DNS is redirected to the selected Xray resolver through the proxy; applications using their own DoH/DoT may choose a separate resolver.
- Added a unit test covering custom DoH endpoints, DNS interception, and default proxy outbound ordering.
- Added diagnostic checks for IPv6 TUN policy and kill-switch configuration; the report explicitly distinguishes configuration checks from a live packet-level leak test and warns about per-app exclusions.

## Source audit cleanup

- Corrected diagnostic status semantics so configuration checks cannot claim packet-level leak protection.
- Clarified TLS certificate inspection, DNS path, IPv6 policy, and kill-switch limitations.
- Rejected unsupported DoT configuration rather than silently downgrading it; retained migration for old settings.
- Validated DoH endpoint URLs and clarified ranking presets and TCP-only network-transition checks.


## 2026-12-07 — Smart Connect and settings cleanup

- Smart Connect now includes every Hysteria2 profile in its real proxy-test shortlist; TCP latency is never used to screen QUIC/UDP servers.
- TCP-based candidates are shortlisted per protocol (up to three TCP leaders plus two previous proxy leaders per protocol), preventing a large protocol group from crowding out other protocols.
- Network-change quality rechecks now run the real Xray HTTP proxy test on the shared protocol-aware shortlist and switch only to a successful candidate. If no candidate passes, the current profile is retained for reconnection.
- Removed the six misleading intent-mode presets and their side effects. Existing serialized values are retained but ignored for backward compatibility; DNS, TLS fragmentation, and failover remain independent controls.
- Removed the unused radial speed gauge and traffic sparkline components.
- Added shortlist unit tests for full Hysteria2 inclusion and protocol fairness.
- Gradle tests/build remain unverified: the Gradle 8.11.1 wrapper could not resolve services.gradle.org in this environment.


## 2026-12-07 — Audit follow-up
- Preserve ISO country codes in the interface.
- Remove unused settings, preset model, constants, latency compatibility methods, and codec helpers while retaining Base64 decoding.
- Clarify that active-profile tweaks save now and apply on the next connection.
- Improve HTTPS connection verification coverage.
- Keep VPN UI state active when health probes fail but no alternate profile exists; show a warning and retry instead of falsely presenting the tunnel as disconnected.


## 2026-12-07 — Extreme theme identity pass
- Expanded seven themes with stronger full-screen ambient lighting and detailed vector artwork unique to each visual world.
- Removed the System theme option; legacy saved settings and imported backups using it now fall back to AMOLED without discarding other preferences.
- Kept theme-specific palettes, typography, geometry and shared component styling.


## 2026-12-07 — Last-connected priority and Servers header treatment

- Persist the ID of the last profile that actually reaches the VPN service's `CONNECTED` state.
- In Manual sort mode, float that profile to the top of the Servers list and move its subscription group to the first group position.
- Keep the underlying manual `sortOrder` values unchanged; all other servers retain their existing relative order.
- Preserve the priority across app restarts and clear it when the profile is removed.
- Add a theme-aware gradient and the selected theme's vector artwork behind the Servers header, test status, filters and sort chips.
