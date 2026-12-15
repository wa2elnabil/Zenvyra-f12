# Zenvyra network security protections

## Zero-Leak Lockdown

Zenvyra has two layers with different failure coverage:

1. **App kill switch** (`killSwitch`, enabled by default): after a tunnel/core failure, the service keeps the established TUN interface open while it remains alive. The core reader is stopped, so packets remain captured and are dropped instead of being sent through the physical network.
2. **Android system lockdown**: open **Settings → VPN → Zenvyra**, enable **Always-on VPN**, then enable **Block connections without VPN**. Android owns this control; Zenvyra cannot silently enable it or reliably read its state. This is the layer needed to cover service/process death and reboot windows.

A deliberate user disconnect closes the TUN and restores normal networking. Android system lockdown may continue blocking traffic until the VPN is reconnected or lockdown is disabled in Android settings.

## IPv6 leak sentinel

The VPN builder always installs `::/0` into the TUN. It must not remove this route when IPv6 forwarding is disabled, because an absent IPv6 route could let IPv6 use the physical network.

- **Protect IPv6 traffic ON**: tun2socks receives its IPv6 tunnel address and forwards captured IPv6 through the proxy.
- **Protect IPv6 traffic OFF**: the IPv6 default route is still captured, but tun2socks is not given an IPv6 tunnel address; captured IPv6 packets are dropped.

The Diagnose screen reports this configured policy and warns when per-app routing excludes apps from the VPN. This is a configuration audit, not a packet-capture proof against every OEM or application behavior. End-to-end leak testing still requires device/network testing.

## DNS sovereignty

- Zenvyra configures the selected DNS resolver on the Android VPN interface.
- In **DNS-over-HTTPS** mode, ordinary DNS requests on port 53 are routed to Xray's DNS outbound and resolved using the configured HTTPS endpoint. The Xray proxy outbound remains the default outbound, so resolver traffic follows the proxy route unless explicitly overridden by routing.
- In **Standard DNS** mode, ordinary DNS queries remain inside the VPN tunnel but are plaintext between the VPN exit and the selected resolver.
- Apps with their own DNS-over-HTTPS or DNS-over-TLS implementation can use a separate resolver over HTTPS/TLS. Zenvyra's port-53 interception does not claim to override those app-level choices.
- Apps excluded from the VPN by per-app routing use their normal network and DNS path.

The Diagnose screen describes the configured DNS path and these limitations; it does not label a configuration inspection as a live DNS leak test.

## Validation notes

A complete security validation requires runtime tests on physical Android devices, including IPv4 and IPv6 destinations, DNS over UDP/TCP 53, Android Private DNS, app-owned DoH/DoT, per-app routing, Wi-Fi/mobile transitions, service crashes, force-stop/reboot behavior, and Android lockdown enabled/disabled. A successful source build alone would not prove leak protection.
