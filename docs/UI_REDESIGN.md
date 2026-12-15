# Zenvyra-Bang UI redesign — final visual system

The visual direction is **Premium / Balanced / Dashboard-first**, applied consistently across Home, Profiles, Subscriptions, Settings, App Routing, Diagnostics, and Logs. This is a UI-only pass; it does not change the VPN data plane or persistence model.

## Final theme modes

- **AMOLED** — true-black background, near-black elevated surfaces, indigo primary actions, cyan secondary accents. Intended for OLED power savings and a high-contrast dark appearance.
- **Dark** — deep navy background and layered slate surfaces. This is the standard dark theme and is visually distinct from AMOLED.
- **Light** — cool off-white background, white cards, dark text, and coordinated indigo/cyan accents.
- **System** — follows Android's current light/dark appearance and uses the corresponding Zenvyra palette.

The Appearance setting describes the active mode and displays a small palette preview. Selection continues to be persisted through `VpnSettings.themeMode`; no new preference key or migration is required.

## Shared design system

- A complete Material 3 typography scale, with compact but readable body and label styles.
- Shared rounded shape tokens and a restrained card treatment with low tonal elevation and subtle outlines.
- Consistent screen title/subtitle hierarchy and background treatment.
- Semantic green, amber, and red status colors for connection, latency, and diagnostic states.
- Status and navigation bar icon contrast follows the selected light/dark theme.
- Bottom navigation uses the same surface system and a restrained elevation.

## Screen coverage

- **Home:** dashboard-first connection hero, actual connection state/duration, traffic and connection summaries, Smart Connect, and subscription management.
- **Profiles:** existing grouped profile cards, protocol/status indicators, testing controls, filters, sorting, and profile actions retained.
- **Subscriptions:** consistent cards, refresh/test counts, masked URL display, edit/delete actions, and review-before-apply update preview retained.
- **Settings:** grouped VPN, routing, appearance, automation, backup, and diagnostics controls; theme picker finalized.
- **App Routing:** shared screen header, mode explanation, selected/unselected filters, search, and app rows retained.
- **Diagnostics:** consistent report/check cards and state colors retained.
- **Logs:** live filtering/search retained, with visually separated monospace log rows.

## Explicitly preserved

VPN service lifecycle, TUN/tun2socks/Xray startup and shutdown, protocol parsing, DNS and routing behavior, profile selection, latency tests, subscription fetch/preview/apply logic, cleanup safeguards, settings persistence, and backup behavior are unchanged by this visual pass.

## Verification

- Shell scripts: syntax-checked.
- ZIP integrity: checked after packaging.
- Full Android Gradle compilation: **not verified in this environment**. The Gradle wrapper attempted to download Gradle 8.11.1 but `services.gradle.org` was unreachable (`UnknownHostException`). The archive also intentionally excludes the native `libXray.aar` and hev-socks5-tunnel `.so` files; CI's existing native-fetch step supplies them before building.


## Home screen layout (current)

Home is the connection dashboard, not a second server-management screen. Its content priority is:

1. **Connection state and duration** — one compact status treatment and a fixed-width session clock.
2. **Primary action** — the radar power control remains the visual anchor, sized to avoid pushing useful status below the fold.
3. **Selected server** — one concise server/country summary with a contextual disconnect or cancel action.
4. **Live traffic** — upload and download rates and cumulative byte totals, shown as compact paired tiles.
5. **Exceptions and setup** — clipboard import, connection errors, and country selection appear only where relevant.

The former Home traffic sparkline was removed because its samples were synthesized from the two current speed values; it did not represent a measured time series. A chart should return only when the service exposes timestamped traffic samples. The duplicate connected-server detail card was also removed because it repeated the selected-server summary.

### Further visual polish opportunities

- Use a consistent 16–20 dp card radius and a single spacing scale across every tab.
- Reserve bright cyan/indigo for active states and primary actions; keep inactive surfaces neutral.
- Align section headings, card insets, and filter controls to the same horizontal grid.
- Keep secondary actions as text or tonal buttons; avoid multiple competing filled buttons on one screen.
- Use concise, action-oriented empty states with one obvious next step.
- Ensure all status colors are paired with text or icons, not color alone.
- Validate light, dark, and AMOLED themes at small-phone widths and with large system font settings.
- Prefer real measurements over decorative gauges or charts; label unavailable metrics rather than implying they are measured.
