# :app:ui

The design system: `SekundTheme` tokens (colours, type scale, spacing) and reusable components
(`Card`, `FittedText`, `ErrorCard`, QR codes, ...). Used by the shell and by plugins.

## Theme

- `SekundThemeTokens`: colours, corner radii, spacing, `clockScale`, `fontScale`. Read with `Sekund.theme`.
- `SekundPalettes.Light` (the default) and `SekundPalettes.Dark`. Every text colour has at least 4.5:1
  contrast on its surface; `SekundPalettesTest` enforces it.
- `SekundTypography`: the type scale (`clock`, `display`, `headline`, `title`, `body`, `label`, `caption`).
  Read with `Sekund.type`.

## Fonts

Inter and Inter Display by The Inter Project Authors (https://github.com/rsms/inter), v4.1, under the
SIL Open Font License 1.1 (see `FONT-LICENSE-Inter.txt`). The files are in `composeResources/font/`.
