# Zenvyra-Bang source audit fixes

This source snapshot includes targeted fixes for defects identified during static review.

## Changes made

1. **Signing material removed**: deleted the committed `signing/zenvyra-sideload.p12` and removed hardcoded signing credentials. Debug builds use Android's standard debug signing. Release builds are signed only when `ZENVYRA_KEYSTORE_PATH`, `ZENVYRA_KEYSTORE_PASSWORD`, `ZENVYRA_KEY_ALIAS`, and `ZENVYRA_KEY_PASSWORD` are supplied.
2. **Subscription response size enforcement**: the 5 MiB cap is now enforced during streaming, including responses with unknown/chunked content length.
3. **Profile identity**: fingerprints now include Hysteria2 obfuscation credentials, bandwidth limits, TLS/transport settings, plugin and user overrides. A SHA-256 digest of length-prefixed fields avoids delimiter collisions.
4. **Duplicate cleanup**: duplicate detection now uses the same complete identity function as subscription deduplication, avoiding deletion of distinct configurations.
5. **Hysteria2 testing**: TCP probing is no longer treated as a valid test for Hysteria2. Smart Connect and post-update health checks use protocol-level HTTP proxy tests across candidates; automatic removal of dead profiles is based on proxy-level HTTP results.
6. **Failover state**: after a successful connection, including failover, the service updates and persists the active profile/settings.
7. **Coroutine cancellation**: core preparation/startup now clean up and rethrow `CancellationException` rather than converting cancellation into an ordinary startup failure.
8. **Native DNS error visibility**: failures from native DNS initialization are logged and surfaced instead of silently ignored.
9. **Hysteria2 UI latency state**: a missing TCP result is no longer displayed as a TCP timeout for Hysteria2.

## Important signing note

The repository's previous private signing key was included in the source archive with its password. Treat that key as compromised. This version intentionally does not include it. A new release signing key must be created and kept outside source control. APKs signed with a new key generally cannot update installations signed with the old key; those installations may need an uninstall/reinstall unless the original signing identity is deliberately retained in a secure release process.

## Validation status

The Gradle wrapper requests Gradle 8.11.1, but this environment could not reach `services.gradle.org` (`UnknownHostException`). Therefore unit tests and Android compilation could not be run here. These changes have not been runtime-validated on a device. Review and run the Gradle test/build tasks in an environment with the required Gradle distribution, Android SDK, and bundled native dependencies before publishing.

## Scope limitation

This is a targeted correction pass for the issues identified in the initial review, not a proof that every possible defect in the application has been eliminated. VPN packet routing, IPv6 leak behavior, native Xray/tun2socks lifecycle, DNS behavior under network changes, and failover under real network transitions still require device-level tests.

## Follow-up review — 2026-12-07

10. **Independent server metrics**: the Servers list now renders TCP reachability and proxy-level latency separately. A proxy result no longer hides a TCP result; Hysteria2 is marked TCP N/A because it uses QUIC/UDP.
11. **DNS geolocation ambiguity**: country detection no longer chooses the first IPv4 address returned by DNS. It requires all returned IPv4 addresses to be covered by the bundled DB-IP Lite table and to agree on country. Conflicting or incomplete answers remain unknown rather than being presented as certain.
12. **Advertised-vs-detected country**: server rows show a profile-name country hint alongside the detected IP country when they disagree. Added explicit aliases such as USA and Britain.
13. **Manual profile re-import preservation**: refreshing an existing identical manual share link now retains user overrides, country metadata, latency history, and proxy failure history.

The bundled geolocation asset is IPv4-only and offline. It cannot resolve IPv6-only endpoints, and it can disagree with newer external geolocation databases. The app must treat its result as an estimate, not physical-location proof.
