---
name: "WedLedger — Royal Ivory & Midnight Celebration"
description: "Luxury editorial and financial clarity design system for WedLedger, blending warm Silk Ivory, Royal Burgundy, Champagne Gold, Royal Emerald, and Midnight Plum across English and Hindi."
---

## Overview

WedLedger V2 replaces sterile monochrome accounting software with an intimate, celebratory, and deeply trustworthy wedding editorial experience. It pairs warm heirloom-grade editorial typography (**Playfair Display** and **Noto Serif Devanagari**) with crisp modern financial legibility (**Plus Jakarta Sans** and **Noto Sans Devanagari**) and tabular precision (**Spline Sans Mono** for aligned `₹` totals and reference figures).

Designed for families across Muslim, Hindu, Buddhist, Christian, Sikh, Jain, Parsi, civil, interfaith, secular, and custom traditions, the visual language feels warm, festive, and dignified without hardcoding any single religious motif. Every screen balances emotional storytelling—celebration milestones, couple details, and guest hospitality—with crystal-clear separation between operational wedding expenses, voluntary gifts, religious donations, and private obligations such as Mahr.

## Colors

The palette pairs warm **Silk Ivory** (`#FBF7F0`) and **Royal Burgundy** (`#722F46`) in Light mode (*Royal Ivory*) with deep **Midnight Plum** (`#211A25`) and warm **Champagne Gold** (`#C5A572`) in Dark mode (*Midnight Celebration*). **Royal Emerald** (`#174D43`) anchors settled balances, verified obligations, and positive financial health, while **Blush Rose** (`#E9CCD0`) softens editorial cards and celebratory highlights.

- **Royal Ivory (Light):** Warm Silk Ivory canvases with crisp white elevated cards, Royal Burgundy primary actions, and Midnight Plum ink.
- **Midnight Celebration (Dark):** Deep plum surfaces (never harsh `#000000`) with Champagne Gold highlights paired with dark plum ink for effortless evening readability.
- **Semantic Status:** Royal Emerald for settled/paid obligations, warm amber for pending/deferred commitments, and muted crimson for overdue or over-budget alerts.

```yaml
colors:
  royal-burgundy: "#722F46"
  champagne-gold: "#C5A572"
  silk-ivory: "#FBF7F0"
  royal-emerald: "#174D43"
  blush-rose: "#E9CCD0"
  midnight-plum: "#211A25"
  accent: "#C5A572"
  success: "#174D43"
  on-success: "#FFFFFF"
  success-container: "#E2F2ED"
  on-success-container: "#0B2E27"
  warning: "#8F5600"
  on-warning: "#FFFFFF"
  warning-container: "#FCEFD8"
  on-warning-container: "#4D2C00"
  info: "#2A4E6C"
  on-info: "#FFFFFF"
  info-container: "#E4EEF7"
  on-info-container: "#163047"
  light:
    primary: "#561930"
    on-primary: "#FFFFFF"
    primary-container: "#722F46"
    on-primary-container: "#FFEBF0"
    secondary: "#174D43"
    on-secondary: "#FFFFFF"
    secondary-container: "#D6EFE8"
    on-secondary-container: "#0C332C"
    tertiary: "#5A4319"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#F6E7CE"
    on-tertiary-container: "#3B2804"
    error: "#A61B2B"
    on-error: "#FFFFFF"
    error-container: "#FDE8EA"
    on-error-container: "#6E0B17"
    background: "#FBF7F0"
    on-background: "#211A25"
    surface: "#FBF7F0"
    surface-dim: "#ECE4D8"
    surface-bright: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F7F1E7"
    surface-container: "#F1E9DC"
    surface-container-high: "#EAE0D0"
    surface-container-highest: "#E2D6C4"
    on-surface: "#211A25"
    surface-variant: "#F2E2E5"
    on-surface-variant: "#524346"
    outline: "#7D6B6F"
    outline-variant: "#DECED1"
    inverse-surface: "#2B2230"
    inverse-on-surface: "#FBF7F0"
    inverse-primary: "#F3B6C6"
  dark:
    primary: "#E4C28C"
    on-primary: "#211A25"
    primary-container: "#722F46"
    on-primary-container: "#FFEBF0"
    secondary: "#9CD1C4"
    on-secondary: "#00382F"
    secondary-container: "#174D43"
    on-secondary-container: "#D6EFE8"
    tertiary: "#F3B6C6"
    on-tertiary: "#421123"
    tertiary-container: "#561930"
    on-tertiary-container: "#FFEBF0"
    error: "#FFB4AB"
    on-error: "#690005"
    error-container: "#8C1523"
    on-error-container: "#FFDAD6"
    background: "#17111B"
    on-background: "#FBF7F0"
    surface: "#17111B"
    surface-dim: "#120C16"
    surface-bright: "#332A38"
    surface-container-lowest: "#120C16"
    surface-container-low: "#211A25"
    surface-container: "#29212E"
    surface-container-high: "#332A38"
    surface-container-highest: "#3E3444"
    on-surface: "#FBF7F0"
    surface-variant: "#3D2F35"
    on-surface-variant: "#DCCAD0"
    outline: "#A49297"
    outline-variant: "#463943"
    inverse-surface: "#FBF7F0"
    inverse-on-surface: "#211A25"
    inverse-primary: "#722F46"
```

## Typography

WedLedger pairs **Playfair Display** (and **Noto Serif Devanagari** for Hindi headings) for warm editorial ceremony titles and hero moments with **Plus Jakarta Sans** (and **Noto Sans Devanagari**) for crisp, generous-x-height UI labels, forms, and bilingual copy. **Spline Sans Mono** is reserved strictly for aligned `tabular-nums` currency figures, dates, and reference numbers—never for developer screen codes or technical badges.

```yaml
typography:
  display-lg:
    fontFamily: "Playfair Display"
    fontSize: 38px
    fontWeight: 700
    lineHeight: 44px
    letterSpacing: -0.4px
  display-lg-mobile:
    fontFamily: "Playfair Display"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Playfair Display"
    fontSize: 26px
    fontWeight: 600
    lineHeight: 32px
    letterSpacing: -0.2px
  headline-md:
    fontFamily: "Playfair Display"
    fontSize: 21px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: -0.1px
  title-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  title-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 15px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 23px
    letterSpacing: 0px
  body-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 18px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 16px
    letterSpacing: 0.15px
  label-sm:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 15px
    letterSpacing: 0.2px
  mono-md:
    fontFamily: "Spline Sans Mono"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0px
```

## Layout & Spacing

Mobile screens use a `390px` viewport with `16px` horizontal page margins, `12px` card gutters, and generous `24px`–`32px` vertical rhythm between editorial sections. All interactive controls respect a minimum `48dp` (`48px`) touch target height.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 24px
  section: 28px
  page-margin: 16px
```

## Elevation & Depth

Hierarchy is expressed through warm tonal surface layering (`surface` -> `surface-container-low` -> `surface-container`) paired with subtle `1px` `outline-variant` borders and soft ambient shadows (`0 4px 16px -4px rgba(33, 26, 37, 0.06)`) on featured hero and summary cards. Harsh black borders, neon glows, and Nothing-style dot-matrix dividers are never used.

## Shapes

Cards and editorial containers use soft, welcoming corners (`16px` to `24px`), while primary buttons, filter pills, and status badges use full pill radii (`9999px`) for tactile warmth.

```yaml
rounded:
  sm: 8px
  DEFAULT: 14px
  md: 16px
  lg: 20px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Transitions feel unhurried, graceful, and tactile. Interactive state changes settle in `150ms`, while modal sheets and celebration drawers enter smoothly over `240ms`.

```yaml
motion:
  state-change:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-enter:
    duration: 240ms
    delay: 0ms
    timingFunction: cubic-bezier(0.16, 1, 0.3, 1)
  surface-exit:
    duration: 180ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Tone of voice:** Warm, celebratory, respectful, and effortlessly clear. Never expose internal screen codes (`SCR-XXX`) or developer jargon (`OFFLINE LEDGER ENGINE READY`) to users.
- **Capitalisation:** Sentence case for headings, buttons, and form labels.
- **Terminology:** Keep **Mahr** strictly distinct from wedding expenses, vendor commitments, and voluntary gifts. Never use the term "dowry" as a functional category.
- **Bilingual Support:** Support English and Hindi (`हिन्दी`) seamlessly across every screen without clipping or overflow, loading `Noto Serif Devanagari` and `Noto Sans Devanagari` alongside Latin fonts.
- **Numbers & Currency:** Format all Indian Rupee (`₹`) amounts with `tabular-nums` and Indian numbering commas (e.g., `₹15,00,000`).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **Tabs** → `@components/tabs.html` — `tabs-horizontal`, `tabs-with-icon`
