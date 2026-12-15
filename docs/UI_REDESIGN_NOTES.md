# UI redesign implementation notes

This pass applies the shared design direction described in `UI_DESIGN_SYSTEM.md`.

## Implemented

- Shared screen headers now use a more compact vertical rhythm and a smaller headline scale.
- Shared cards use consistent surface colors, borders, and elevation.
- Typography and shape tokens were tightened across all Material 3 themes.
- Bottom navigation elevation was reduced to visually separate navigation without making it compete with the content.
- Servers rows now distinguish a selected profile from an active VPN connection. Selecting a row is labeled **Select**; the selected state is labeled **Selected**.
- Subscription quota bars have a consistent visual height and avoid dividing by a zero quota total.
- Settings section descriptions were rewritten to be shorter and more task-oriented; long switch descriptions can wrap to two lines.
- Diagnose uses a clearer hierarchy and more consistent page spacing.

## Intentionally unchanged

- VPN service lifecycle and tunnel startup/shutdown.
- Xray configuration generation and validation.
- TUN/tun2socks and native library integration.
- Profile identity, persistence, imports, and subscription update logic.
- TCP and proxy-latency test semantics.

## Validation status

A full Gradle compile and unit-test run could not be completed in this environment. The Gradle wrapper distribution could not be downloaded from `services.gradle.org`, and the native dependency verification script could not reach GitHub to fetch the pinned native archives. This is an environment/network limitation, not a successful build result. Run the repository's normal CI workflow with network access to complete validation.


## Beginner-friendly testing and settings update (2026-12-05)

- Home server-test activity is anchored below the scrollable dashboard rather than above it.
- Servers actions are named `TCP check` and `Proxy test`. TCP measures DNS/socket reachability only; the proxy test sends an HTTPS request through the Xray outbound and records response latency. The latter is not a throughput/download-speed test.
- Server result chips identify whether the displayed measurement came from the proxy test or TCP check. Sort labels use the same distinction.
- Settings copy uses plain language, explains risky/advanced options, and includes an introductory note that defaults can be kept. DNS and Smart Connect choices include short explanations.
- Shared cards have a softer gradient, stronger outline, and larger corner radius for a more cohesive premium appearance.

## Country policy and Smart Connect update (2026-12-06)

Home now distinguishes the default random-country policy from a manually locked country. The Home country picker labels the current random choice as random, while a manual country selection becomes persistent and restricts automatic selection to that country. Missing country servers produce an explicit message rather than a cross-country fallback.

Smart Connect is an opt-in Home control and defaults to OFF. When enabled, it performs a TCP sweep, tests a shortlist through the actual proxy path, ranks successful proxy responses, and connects to the best measured server. TCP-only reachability does not qualify as a Smart Connect winner. Failed tunnel setup advances through the ranked candidates from the same country. A manually pinned server continues to take precedence.


## Manual server selection and Smart Connect (2026-12-06)

Manual selection is an explicit override: selecting a server pins its profile ID and disables Smart Connect in the same persisted settings update. Any active Smart Connect job is cancelled and its progress cleared, so the Home toggle reflects OFF through the settings StateFlow.
