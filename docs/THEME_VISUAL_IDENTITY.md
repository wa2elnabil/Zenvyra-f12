# Zenvyra Theme Visual Identity

Each of the seven themes is designed as a distinct visual language, not a palette swap.

## Shared principles
- Functionality and information hierarchy are identical across themes.
- Artwork is vector Canvas drawing only (zero image assets) and stays in non-content areas.
- All interactive elements remain large enough for comfortable touch and high-contrast readable.
- Semantic state colors (connected green, warning amber, danger red) keep their meaning.

## Theme identities

### 1. AMOLED
- True-black OLED canvas with obsidian elevated panels.
- Electric violet and luminous cyan accents, precision circuitry and orbital nodes.
- Tight geometry, restrained surface elevation and vivid status lighting.

### 2. Dark
- Midnight navy panels with aurora ribbons and constellation links.
- Deep indigo, arctic cyan and emerald highlights.
- Atmospheric gradients with a refined, readable utility layout.

### 3. Light
- Pearl-white surfaces, crisp ink, sapphire accents and cool silver outlines.
- Concentric sun-disc artwork and blueprint-like geometry.
- Bright, airy hierarchy with strong contrast; not a washed-out version of Dark.

### 4. Medieval
- Warm parchment / leather surfaces, antique gold, bronze and sage.
- Noto Serif headlines, carved panel geometry and heraldic framing.
- Gilded shield crest, castle battlements and manuscript-like ornamental arcs.
- Feels like a royal atlas or illuminated guild register.

### 5. Sci-Fi
- Deep-space navy with holographic cyan, ice-blue and mint telemetry.
- Cut-corner panels, technical mono labels and instrument-style hierarchy.
- Multi-ring radar, crosshairs, targeting brackets, scan ticks and telemetry bars.
- Feels like a high-end starship command deck.

### 6. Steampunk
- Antique brass, oxidized copper, dark walnut and patinated teal.
- Noto Serif headings, heavy mechanical panels and riveted borders.
- Interlocking gears, gauge arcs, pressure pipes and metal fasteners.
- Industrial Victorian instrumentation aesthetic.

### 7. Cyberpunk
- Hot magenta, toxic teal and electric violet over purple-black.
- Asymmetric cut corners, bright edge lighting and high-contrast neon panels.
- Dense megacity skyline, diagonal light rails, holographic rings and glitch bars.
- Rain-lit nocturnal megacity atmosphere.

## Component behavior
- `ZenvyraButton`, `SectionCard`, shapes, typography and `ThemeArtwork` all branch on `LocalZenvyraThemeMode`.
- Screens continue to use the shared components so every surface inherits the active identity automatically.

## Implementation notes
- Fonts are bundled (Inter, Lato, Noto Serif, technical mono) and licensed for redistribution.
- No runtime image downloads or extra asset packs.
- Performance remains lightweight: Canvas drawings are simple paths/circles/lines.

## Second pass (component depth)

The following shared components now carry strong theme identity:

- **RadarPowerButton** — completely different outer frames per theme:
  - Medieval: heraldic arcs + directional ticks, shield-shaped orb
  - Steampunk: heavy ring + gear teeth, industrial orb
  - Sci-Fi: hexagonal targeting reticle + crosshair
  - Cyberpunk: broken neon rings + diagonal light trails, asymmetric cut orb
  - AMOLED/Dark/Light: classic pulsing radar with rotating dots

- **EmptyState** — icon container shape and border follow the active theme; action uses ZenvyraButton.

- **StatTile / ProtocolBadge / StatusPill / LatencyChip** — shapes, borders and icon containers adapt (cut-corners for Sci-Fi/Cyberpunk, heavier borders for Steampunk, etc.).

- **Bottom NavigationBar** — elevation, border thickness and opacity change per theme so the bar itself feels like metal, HUD glass, or soft Material surface.

All changes remain pure Compose (no extra assets) and preserve every existing callback and state flow.

## Extreme visual pass (2026-12-07)

- Expanded full-screen ambient radial lighting, with intensity tuned separately for all seven themes.
- Rebuilt vector artwork: medieval heraldry and battlements; Sci-Fi tactical HUD and telemetry; Steampunk gears, pipes and gauges; Cyberpunk skyline and neon rails; AMOLED circuit orbits; Dark aurora and constellations; Light pearl/sapphire blueprint geometry.
- Theme selection now contains exactly seven choices. The Android-following System option has been removed.
- Existing saved settings and imported backups containing `themeMode: SYSTEM` are mapped to AMOLED during load/restore so removing the option does not reset unrelated preferences.
- No theme assets are downloaded; artwork remains lightweight Compose Canvas drawing.
