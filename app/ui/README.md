# :app:ui

The design system: `SekundTheme` tokens (colours, type scale, spacing) and reusable components.
Used by the shell and by plugins (which see it through `:app:sdk`). Every token and component, with
values, is described in [docs/design.md](../../docs/design.md).

## Theme

- `SekundThemeTokens`: colours, corner radii, spacing, `clockScale`, `fontScale`. Read with `Sekund.theme`.
- `SekundPalettes.Light` (the default) and `SekundPalettes.Dark`. Every text colour has at least 4.5:1
  contrast on its surface; `SekundPalettesTest` enforces it.
- `SekundTypography`: the type scale (`clock`, `display`, `headline`, `title`, `body`, `label`, `caption`).
  Read with `Sekund.type`.

## Icons

`SekundIcons` (package `ui.icons`): a small set of Material Symbols, used with Material's `Icon`.
`SekundIcons.named("rainy")` looks one up by name, for declarative widgets; `SekundIcons.names` lists them.

## Components (`ui.components`, one per file)

- `SekundCard`: the rounded card (shadow in light mode, `elevated` for cards on cards), optional `header`.
- `CardHeader`: small icon + muted uppercase label + optional trailing content.
- `ListRow`: colour bar or icon, title, subtitle, trailing text; optionally clickable.
- `StatTile`: big value + unit + label + icon.
- `Pill`: status label ("Offline", "Live") with a `PillTone`.
- `MessageCard` with a `MessageKind` (Info, Warning, Error, Success); `ErrorCard` is the Error shorthand.
- `FittedText`: text that shrinks to fit its box.
- `SekundButton`: `Primary`, `Tonal` and `Text` styles.

## Fonts

Inter and Inter Display by The Inter Project Authors (https://github.com/rsms/inter), v4.1, under the
SIL Open Font License 1.1 (see `FONT-LICENSE-Inter.txt`). The files are in `composeResources/font/`.

## Icon artwork

The icons in `composeResources/drawable/ic_*.xml` are Material Symbols (Rounded) by Google
(https://github.com/google/material-design-icons), under the Apache License 2.0.
