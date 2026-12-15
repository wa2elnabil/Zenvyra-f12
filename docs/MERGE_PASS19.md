# Pass 19 merge notes

## Inputs
- `Zenvyra_Proxy_Pass18_Source-4.zip` — full production client (~190 files): VPN pipeline, parsers, tests, CI, premium M3 UI.
- `zenvyra-duck-full-source.zip` — compact redesign (~33 files): cyber themes, RadarPowerButton, gauges, sparklines; incomplete data plane.

## Decision
**Pass 18 is the base.** Duck contributes **UI components and visual polish only**.

## Taken from Duck
- Radar power control aesthetic
- Traffic sparkline
- Radial speed gauge
- Cyber accent color ideas (mapped onto existing semantic colors, not as a separate broken theme system)

## Kept from Pass 18
- Multi-process VPN service, hev-socks5-tunnel, libXray, readiness checks
- Smart Connect / bulk test progress fixes
- Subscriptions, diagnostics, logs redaction, per-app routing
- Unit tests, ProGuard, native fetch script, GitHub Actions five-APK pipeline
- Theme modes: System / Light / Dark / AMOLED

## Not taken from Duck
- Simplified `ProxyVpnService` / `AppStore` / single-file models
- Incomplete parsers and missing subscription/diagnose depth
- Replacing M3 theme modes with only three dark cyber skins

## Result
One coherent app: production reliability + higher-end Home visuals.
