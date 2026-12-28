---
name: "WedLedger Universal"
description: "Nothing OS-inspired monochrome financial operating system for multi-religion and multi-cultural wedding management, supporting English and Hindi."
---

## Overview

WedLedger Universal is a precision wedding management and financial operating system inspired by Nothing OS. It pairs stark monochrome clarity, crisp hairline structure, and tabular financial typography with a single high-signal crimson accent.

Designed for families across Muslim, Hindu, Buddhist, Christian, Sikh, Jain, Parsi, civil, interfaith, secular, and custom traditions, the visual language stays strictly neutral, respectful, and adaptable—never hardcoding a single cultural aesthetic or religious motif. Every surface prioritizes offline-first legibility, bilingual English and Hindi clarity, and strict separation between operational wedding expenses, voluntary gifts, religious donations, and private obligations such as Mahr.

## Colors

The palette anchors on high-contrast neutral monochrome surfaces in both Light and Dark modes, punctuated by Nothing Red (`#D71921` / `#AE0012`) exclusively for primary actions, active states, and critical financial alerts. Semantic status tokens (`success`, `warning`, `info`) are reserved strictly for ledger reconciliation, payment status, and validation states.

- **Primary:** High-signal crimson for primary actions and active selection indicators.
- **Neutral Surfaces:** Pure alabaster and cool zinc tiers in Light mode; deep obsidian (`#121214`, never pure `#000000`) in Dark mode to prevent halation.
- **Status Tokens:** Emerald for settled/paid obligations, amber for deferred or pending dues, and slate-blue for informational/legal registration items.

```yaml
colors:
  accent: "#D71921"
  success: "#137333"
  on-success: "#FFFFFF"
  success-container: "#E6F4EA"
  on-success-container: "#0D5224"
  warning: "#9A5B00"
  on-warning: "#FFFFFF"
  warning-container: "#FEF3D6"
  on-warning-container: "#5C3600"
  light:
    primary: "#AE0012"
    on-primary: "#FFFFFF"
    primary-container: "#FFDAD6"
    on-primary-container: "#410002"
    secondary: "#3F3F46"
    on-secondary: "#FFFFFF"
    secondary-container: "#E4E4E7"
    on-secondary-container: "#18181B"
    tertiary: "#00598D"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#E8F2FF"
    on-tertiary-container: "#003354"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#410002"
    background: "#F7F7F8"
    on-background: "#141416"
    surface: "#F7F7F8"
    surface-dim: "#E4E4E7"
    surface-bright: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F1F1F3"
    surface-container: "#EAEAEF"
    surface-container-high: "#E2E2E7"
    surface-container-highest: "#D8D8DF"
    on-surface: "#141416"
    surface-variant: "#E4E4E7"
    on-surface-variant: "#52525B"
    outline: "#71717A"
    outline-variant: "#D4D4D8"
    inverse-surface: "#18181B"
    inverse-on-surface: "#F4F4F5"
    inverse-primary: "#FFB4AC"
  dark:
    primary: "#FF544C"
    on-primary: "#2B0002"
    primary-container: "#690007"
    on-primary-container: "#FFDAD6"
    secondary: "#D4D4D8"
    on-secondary: "#18181B"
    secondary-container: "#27272A"
    on-secondary-container: "#F4F4F5"
    tertiary: "#97CBFF"
    on-tertiary: "#003354"
    tertiary-container: "#004A77"
    on-tertiary-container: "#E8F2FF"
    error: "#FFB4AB"
    on-error: "#690005"
    error-container: "#93000A"
    on-error-container: "#FFDAD6"
    background: "#121214"
    on-background: "#F4F4F5"
    surface: "#121214"
    surface-dim: "#0E0E10"
    surface-bright: "#27272A"
    surface-container-lowest: "#0E0E10"
    surface-container-low: "#18181B"
    surface-container: "#1F1F23"
    surface-container-high: "#27272C"
    surface-container-highest: "#303036"
    on-surface: "#F4F4F5"
    surface-variant: "#27272A"
    on-surface-variant: "#A1A1AA"
    outline: "#71717A"
    outline-variant: "#2E2E34"
    inverse-surface: "#F4F4F5"
    inverse-on-surface: "#18181B"
    inverse-primary: "#AE0012"
```

## Typography

WedLedger uses a technical three-family pairing: **Wix Madefor Display** for crisp geometric headings, **Instrument Sans** for high-legibility bilingual body copy and labels, and **Source Code Pro** for tabular currency figures, receipt IDs, screen codes, and ledger totals. All numeric financial data uses `tabular-nums`.

```yaml
typography:
  display-lg:
    fontFamily: "Wix Madefor Display"
    fontSize: 40px
    fontWeight: 700
    lineHeight: 46px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Wix Madefor Display"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Wix Madefor Display"
    fontSize: 28px
    fontWeight: 600
    lineHeight: 34px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Wix Madefor Display"
    fontSize: 22px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: -0.15px
  title-lg:
    fontFamily: "Instrument Sans"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  title-md:
    fontFamily: "Instrument Sans"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Instrument Sans"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 22px
    letterSpacing: 0px
  body-md:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 18px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.2px
  label-sm:
    fontFamily: "Source Code Pro"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 14px
    letterSpacing: 0.4px
  mono-md:
    fontFamily: "Source Code Pro"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0px
```

## Layout & Spacing

The layout follows a **Fluid Grid** on mobile (`390px`, `16px` page margins, `12px` gutters) and a **Fixed-Max-Width Grid** on desktop (`1280px` max container, `24px` page margins, `16px` gutters). Every spacing value is a multiple of the `4px` base unit.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 24px
  section: 32px
  page-margin: 16px
```

## Elevation & Depth

Hierarchy is expressed through **tonal surface tiers** (`surface` -> `surface-container-low` -> `surface-container`) paired with crisp `1px` `outline-variant` hairline borders. Heavy drop shadows, neon glows, and `backdrop-blur` glassmorphism are strictly avoided to preserve Nothing OS-inspired technical clarity and fast offline rendering.

## Shapes

Cards and structural containers use crisp, technical corners (`12px` to `16px`), while interactive buttons, filter chips, and status pills use full pill radii (`9999px`) for unmistakable tap targets.

```yaml
rounded:
  sm: 6px
  DEFAULT: 10px
  md: 12px
  lg: 16px
  xl: 20px
  full: 9999px
```

## Motion & Micro-interaction

Motion is crisp, mechanical, and restrained. State transitions complete in `100ms`, while drawer and sheet entrances decelerate smoothly over `200ms`. Decorative looping animations are never used.

```yaml
motion:
  state-change:
    duration: 100ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 200ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Tone of voice:** Calm, respectful, accurate, and plain-spoken. Never presume a user's religion, community, or dietary habits. Never issue religious or legal rulings.
- **Capitalisation:** Sentence case for headings, buttons, and form labels; uppercase monospace (`Source Code Pro`) only for compact screen IDs, status codes, or ledger tags.
- **Terminology:** Keep **Mahr** strictly distinct from wedding expenses, vendor commitments, and voluntary gifts. Never use the term "dowry" as a functional category.
- **Bilingual Support:** Support English and Hindi (`हिन्दी`) cleanly without clipping or overflow.
- **Numbers & Currency:** Format all Indian Rupee (`₹`) and asset amounts with `tabular-nums`, Indian numbering commas (e.g., `₹12,50,000`), and ISO/short readable dates (`28 Dec 2026`).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
