# Zenvyra-Bang source review

Date: 2026-12-05

## Scope

Reviewed the supplied source archive, including the Home Compose screen, user-visible app strings, project README, changelog, UI redesign notes, build workflow, and source comments. This pass changes Home presentation and project-facing copy/documentation. It does not alter VPN service lifecycle, Xray configuration, profile parsing, subscription persistence, or network-testing behavior.

## Home screen changes

- Reduced the radar power control from 168 dp to 136 dp.
- Kept connection state, elapsed session time, primary action, and selected-server context together in the main connection card.
- Removed the traffic sparkline. Its values were synthesized by multiplying the current upload/download rates; they were not timestamped samples and therefore did not represent traffic history.
- Removed the separate connected-server detail card because it repeated information already shown in the selected-server summary.
- Kept live upload/download rates and cumulative byte totals as paired stat tiles.
- Kept clipboard import, error feedback, and country selection available as contextual sections.
- Updated the Home title to the current product name, Zenvyra-Bang, and shortened the country-selection description.

## Copy and documentation

- Standardized user-facing product references from “Zenvyra Proxy” to “Zenvyra-Bang”; the Android application ID and Kotlin package remain unchanged intentionally.
- Updated the README with the current Home-screen purpose and a note explaining why the synthetic chart is absent.
- Added the Home layout hierarchy and future visual-polish criteria to `docs/UI_REDESIGN.md`.
- Added this review record and an Unreleased changelog entry.
- Removed outdated mockup-oriented comments from Home and Profiles and updated the session-clock comment.
- Kept historical pass/audit records intact rather than rewriting past implementation history.

## UI recommendations

1. **Use a single spacing and shape system.** Standardize card radii, horizontal gutters, and vertical gaps across Home, Servers, Subscriptions, and Settings.
2. **Reduce competing accent colors.** Use the primary accent for the main action and cyan/green only for meaningful connection or measurement states.
3. **Strengthen hierarchy.** Screen title, section title, primary metric, and helper copy should have distinct typography roles; avoid using multiple title-sized labels inside one card.
4. **Make empty states actionable.** Each empty state should offer one obvious action and avoid listing every supported capability in paragraph form.
5. **Use genuine data visualizations.** Add a traffic graph only after the VPN service exposes a bounded, timestamped sample history. Do not derive a graph from a single instantaneous rate.
6. **Keep advanced controls progressive.** Put rarely changed protocol overrides and diagnostics behind dedicated screens or expandable sections rather than adding them to the Home dashboard.
7. **Check accessibility and responsive behavior.** Verify contrast in Light/Dark/AMOLED themes, touch targets, TalkBack labels, font scaling, and narrow device widths.

## Verification status

- Basic source-structure checks on the edited Home file: balanced parentheses, braces, and brackets.
- A Gradle test/build was attempted with `:app:testDebugUnitTest :app:assembleDebug`, but the environment could not resolve `services.gradle.org` to download the configured Gradle 8.11.1 distribution.
- The archive also omits `app/libs/libXray.aar` and the ABI-specific `libhev-socks5-tunnel.so` files; the repository's checksum-pinned fetch script must populate these before a complete Android build.
- Therefore, this source revision is **not build-verified** in this environment. Run `bash ./gradlew :app:testDebugUnitTest :app:assembleDebug` after the wrapper distribution and native dependencies are available.

