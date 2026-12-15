# Zenvyra-Bang UI design system

## Design direction

Zenvyra-Bang uses a premium, restrained network-utility aesthetic: a dashboard-led Home screen, balanced information density, clear operational states, and consistent Material 3 behavior. Visual decoration must never obscure connection state or imply network health that has not been measured.

## Shared layout

- Screen gutters: 20 dp for primary tab content; 16–20 dp for secondary screens.
- Screen headers use the shared `ScreenHeader` component and a compact headline scale.
- Cards use shared `SectionCard` styling with subtle outline separation and 20 dp-class corner radii.
- Repeated content uses consistent 8–12 dp internal spacing.
- Bottom navigation remains limited to Home, Servers, and Settings; secondary management screens are reached from Settings.

## Typography

- Headlines identify the current screen, not marketing claims.
- Titles identify a section or item.
- Body text explains behavior in plain language.
- Labels are reserved for compact metadata, test states, and values.
- Long setting explanations may wrap to two lines; important configuration is not hidden behind ellipses.

## Color and state semantics

- Primary/indigo: selection, navigation, and primary actions.
- Cyan: secondary network activity and informational emphasis.
- Green: confirmed healthy/connected states only.
- Amber: warning or degraded performance.
- Red: errors, failed checks, or destructive actions.
- Light, Dark, AMOLED, and System themes share the same semantic meanings.

A selected server is not necessarily an active connection. The Servers list therefore uses **Selected** rather than **Connected** for profile selection. Actual VPN connection state is displayed by the Home connection status.

## Screen guidance

### Home

Keep the connect/disconnect control dominant. Show one concise status, session duration when connected, the selected location, and live transfer metrics. Do not show synthetic historical charts or duplicate connection-detail cards.

### Servers

Prioritize server identity, country, protocol, endpoint, and measured latency. Distinguish TCP reachability from real proxy latency. Selection must not be represented as a live connection. Keep advanced actions in the overflow menu.

### Subscriptions

Each source card should make its name, profile count, refresh state, quota usage, and expiry easy to scan. Unlimited quota must be explicit. Only render a percentage bar when the provider supplies a positive total quota.

### Settings

Group controls by purpose. Use short section descriptions, concise titles, and explanatory subtitles. Preserve warnings for settings that can affect connectivity or privacy.

### Diagnostics

Show an overall result first, then individual checks with distinct pass, warning, failure, running, and skipped states. Diagnostic wording must describe what was actually tested and avoid claiming that a warning proves a leak or failure.

## Motion and feedback

Use motion to communicate transitions (connecting, testing, refreshing), not as decoration. Progress indicators must correspond to real work. Keep touch targets accessible and provide content descriptions for icon-only actions.

## Engineering constraints

- UI-only changes must not alter VPN service lifecycle, Xray configuration, routing, persistence, subscription parsing, or profile identity.
- Do not fabricate traffic history, latency, quota, expiry, or connectivity.
- Keep user-visible copy consistent with the actual callback behavior.
