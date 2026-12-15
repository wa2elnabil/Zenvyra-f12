# Zenvyra source audit and corrections

Audit target: `Zenvyra-Security-Hardening-Source.zip` supplied in the conversation Library.

## Corrections applied

1. **Diagnostics no longer claims security proof from configuration.** IPv6 routing, kill-switch, and DNS-path checks now report warnings because they inspect settings/routing policy rather than proving packet-level leak resistance. Their titles explicitly identify them as policy/configuration checks.
2. **Phone DNS availability is no longer conflated with VPN DNS.** The DNS resolution check is labelled as the phone's system DNS and its result explicitly says it does not test the tunnel resolver.
3. **TLS certificate inspection is no longer presented as certificate validation.** The TLS probe intentionally accepts any certificate to read its fingerprint. It does not validate the CA chain or hostname. A successful handshake is now a warning with that limitation stated, not a PASS.
4. **DoT is not silently downgraded.** Existing saved DoT settings are migrated by `VpnSettings.normalized()` to DoH for backward compatibility. New Xray config generation rejects direct DoT mode instead of quietly emitting DoH.
5. **DoH endpoint validation tightened.** Only a valid HTTPS URL with a host is accepted; HTTP, malformed URLs, embedded credentials, and URL fragments are rejected. Plain DNS accepts a resolver hostname/IP rather than a URL.
6. **Misleading use-case presets removed from the UI and behavior.** The six intent modes did not reliably change the winner after successful proxy tests, and some modes silently changed unrelated settings. The selector and setter were removed. The serialized enum/property remain unused solely so existing settings files continue to deserialize; independent controls now govern DNS, TLS fragmentation, failover, and network-change behavior.
7. **Network-change selection now tests the proxy path.** It uses the same protocol-aware shortlist as Smart Connect and runs the actual Xray HTTP proxy test, including Hysteria2/QUIC. It switches only to a successful candidate; if none pass, it reconnects the existing profile.
8. **Smart Connect shortlist is protocol-fair.** Every Hysteria2 candidate is included because TCP cannot screen QUIC/UDP. Each TCP protocol contributes up to three TCP leaders plus up to two previous proxy leaders, preventing a large protocol group from monopolizing the shortlist.
9. **Unused UI components removed.** The unreferenced radial speed gauge and traffic sparkline source files were deleted.
8. **Certificate pinning no longer silently does nothing.** A configured pin is accepted only for TLS outbounds, rejected for REALITY/non-TLS profiles, and malformed SHA-256 fingerprints are rejected instead of being silently discarded.

## Security boundaries that remain real

- Android **Always-on VPN** and **Block connections without VPN** are the system-level lockdown mechanism. The app cannot reliably verify their state through a public API. The in-app TUN-retention behavior only applies while the VPN service/process remains alive.
- IPv6 is captured by `::/0`; when forwarding is disabled the app configures no IPv6 tunnel address so captured IPv6 traffic is intended to be dropped. This is a routing design, not a device-wide packet-capture proof.
- The DoH rule handles conventional DNS traffic routed to port 53. Applications that implement their own DoH/DoT over HTTPS/TLS can use a different resolver. Per-app exclusions intentionally bypass the VPN.
- The configured DNS provider can see the domains queried. DoH encrypts the phone-to-resolver leg; it does not make DNS queries invisible to that resolver.
- The TLS fingerprint tool is observational only. A fingerprint is not a trust decision unless independently verified and explicitly pinned.

## Features retained rather than removed

- TLS fragmentation remains an opt-in compatibility feature. It is not enabled by default and can reduce compatibility/performance.
- Smart Connect's TCP sweep is retained as a shortlist mechanism; a real proxy test is still required before selecting a Smart Connect winner.
- Automatic failover is retained as an availability feature, not a privacy/security feature. It is now controlled only by its explicit independent setting.
- Per-app routing, LAN proxy sharing, subscription headers, and subscription cleanup are retained because they have concrete functionality; they should be tested on-device for their respective platform/network conditions.

## Verification limits

- Static source review and targeted unit-test updates were performed, including protocol-shortlist tests for Hysteria2 coverage and per-protocol fairness.
- Gradle unit tests/build could not start because the wrapper could not resolve `services.gradle.org` (DNS `UnknownHostException`).
- No physical-device packet capture or IPv4/IPv6/DNS leak test was performed. No claim of leak-proof operation is made.


## 2026-12-07 — Additional audit cleanup

- Kept country identifiers in ISO-code form; no country-name substitution was made.
- Removed the unused `autoConnect` setting and obsolete `IntentMode` preset model/property.
- Removed the unused `MAX_SMART_ATTEMPTS` constant and combined TCP/HTTP latency compatibility wrappers. TCP and proxy latency continue to be updated independently.
- Removed unused `TextCodec.percentEncode` and `TextCodec.shortHash`; retained percent decoding and stable profile IDs.
- Removed `Base64Codec.encode`; retained Base64 decoding and detection used by share-link and subscription parsing. Updated its unit test accordingly.
- Corrected the active-profile tweak message: edits save immediately and explicitly say they take effect on the next connection.
- Changed connection verification probes to HTTPS and added a third independent endpoint, with shorter per-endpoint timeouts. Any successful endpoint is sufficient.
- Fixed the no-alternate-server health-check case: failed exit probes no longer change an otherwise active tunnel to `ERROR`/`Start`. The UI keeps the active connection state, shows a recoverable warning, retries health checks, and clears the warning after a successful probe.

Build and Android-device runtime verification remain outstanding; these changes have not been represented as build-tested.
