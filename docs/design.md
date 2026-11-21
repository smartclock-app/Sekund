# Design: tokens, palettes and components

Sekund is read from across a room, on screens that stay on all day. Everything on screen is drawn
from one set of **design tokens** (colours and sizes) and a handful of shared **components**, so that
switching between light and dark mode, or changing a colour in Settings, changes the whole app at
once, plugins included.

The code lives in `:app:ui` (`uk.dnpk.sekund.ui.theme` and `uk.dnpk.sekund.ui.components`).
How people change the tokens is in [config.md](config.md) (`theme` in config.json) and the
[device API](api/device-api.md#theme).

## Reading the theme

In any composable:

| What | How |
|---|---|
| Colours | `Sekund.theme.colors.card`, `.onCard`, `.accent`, … |
| Sizes | `Sekund.theme.cardRadius`, `.cardPadding`, `.spacing`, … |
| Text styles | `Sekund.type.title`, `.body`, `.caption`, … |
| Icons | `SekundIcons.Calendar`, `SekundIcons.Refresh`, … |
| A plugin's own token | `Sekund.pluginToken(MyColor)` (from `:app:sdk`) |

Never hard-code `Color(0x…)` or a font size: a hard-coded value won't follow dark mode or the user's
changes. (QR codes are the one exception: they're always black on white, because many phone cameras
can't read light-on-dark codes.)

## Colours

Colours are named by **role**, not by hue: `card`, not `white`. `onX` means "text or icons drawn on
top of X", so the text inside a card is `onCard`.

| Token | Used for | Light | Dark |
|---|---|---|---|
| `background` / `onBackground` | the screen itself and text straight on it | `#F5F3EF` / `#1B1C1E` | `#0E1013` / `#ECEDEF` |
| `surfaceTint` | the big rounded panel the clock sits on | `#EBE7E0` | `#15181C` |
| `card` / `onCard` | sidebar cards and menus, and their text | `#FFFFFF` / `#1B1C1E` | `#1A1D22` / `#ECEDEF` |
| `cardElevated` | a card on top of another surface (dialogs) | `#FFFFFF` | `#22262C` |
| `onCardMuted` | secondary text: subtitles, times, labels | `#6B6F76` | `#9AA0A8` |
| `outline` | thin dividers and borders | `#E3DFD8` | `#2C3036` |
| `accent` / `onAccent` | the one highlight colour: buttons, progress, "today" | `#2563EB` / `#FFFFFF` | `#6EA0FF` / `#0E1013` |
| `success`, `warning`, `error` | status | `#2E7D32`, `#9A5B00`, `#C62828` | `#6FCF7F`, `#F2B24C`, `#FF7A7A` |
| `scrim` | darkens what's behind a menu (already transparent) | 45 % black | 60 % black |
| `onPhoto` / `photoScrim` | text on photos and the shade behind it | white / 55 % black | the same |
| `focusRing` | the outline around whatever has D-pad or keyboard focus | `#2563EB` | `#8DB4FF` |

**Contrast.** Every `onX` colour has at least a 4.5:1 contrast ratio against its background (WCAG AA
for normal text). `SekundPalettesTest` checks this, so a change to the built-in palettes that makes
text hard to read fails the build. Colours people set themselves aren't checked.

**Dark mode** is not just "invert": the dark palette is near-black with charcoal cards, draws **no
shadows** (they don't show on a dark background), and raises cards by colour instead
(`cardElevated`). The accent is lighter so it stays readable on dark cards.

## Sizes

| Token | Default | Meaning |
|---|---|---|
| `cardRadius` | 24 dp | corner radius of cards |
| `cardPadding` | 20 dp | space between a card's edge and its content |
| `spacing` | 16 dp | gap between cards, and between the screen edge and the cards |
| `panelRadius` | 32 dp | corner radius of the clock panel |
| `cardShadow` | 6 dp | how far a card's shadow spreads (light mode only) |
| `clockScale` | 1.0 | multiplies the clock face's text |
| `fontScale` | 1.0 | multiplies all other text |

Sizes are the same in light and dark mode unless someone sets a mode's own value.

## Text

A small, fixed type scale, larger than a phone app's. Fonts are bundled Inter (text) and Inter
Display (the clock and big numbers). Styles carry no colour; the colour comes from where the text
sits.

| Style | Size | Use |
|---|---|---|
| `clock` | 140 sp, light, tabular digits | the clock (faces usually fit it to their space) |
| `display` | 52 sp, tabular digits | big values, e.g. the temperature |
| `headline` | 30 sp, semibold | screen titles, the date under the clock |
| `title` | 21 sp, semibold | card titles, the main line of a list row |
| `body` | 18 sp | ordinary text |
| `caption` | 15 sp, medium | times, footnotes, secondary details |
| `label` | 13 sp, semibold, spaced | small uppercase card headers ("CALENDAR") |

All sizes are multiplied by `fontScale` (the clock by `clockScale`).

## Components

Use these rather than drawing your own, so plugins look like the rest of the app and work with a TV
remote.

| Component | What it's for |
|---|---|
| `SekundCard` | the rounded card most sidebar content sits in; `elevated` for one on top of another surface |
| `CardHeader` | the small icon + uppercase label at the top of a card, with optional content on the right |
| `ListRow` | one line in a list: a calendar event, a show, a setting; optional muted subtitle |
| `StatTile` | one big number with its unit and a label (put it inside a card) |
| `Pill` | a small status label ("Offline", "Live"); the tone shows in a coloured dot, the text stays readable |
| `MessageCard` / `ErrorCard` | status, problems and empty states; with `qrCode`, a QR code a phone can open |
| `SekundButton` | buttons in three styles (`Primary`, `Tonal`, `Text`); at most one `Primary` per screen |
| `FittedText` | text that shrinks to fit instead of being cut off (clocks, long titles) |
| `QrCode` | a QR code, always black on white with a quiet zone |
| `Modifier.sekundFocusRing()`, `sekundFocusable()`, `sekundFocusTrap()` (`Focus.kt`) | the focus outline and slight zoom for D-pad and keyboard use, and keeping focus inside a menu. The outline only shows after a key press and hides again after 10 s without one (`FocusVisibility`) |
| `Modifier.widgetCardFocus()` (sdk, `WidgetCardFocus.kt`) | for a widget with several cards (`focusesOwnCards = true`): each card is its own focus stop instead of the whole widget |
| `BackHandler` | closes the topmost menu or page on Back, Esc or the Android back gesture |

## How plugins theme themselves

1. **Use the core tokens and components** above. That alone makes a plugin follow light and dark mode
   and the user's colour changes.
2. **Add your own tokens** only for things people may want to change that aren't covered by a core
   role. Declare a `ColorToken` or `NumberToken` (`uk.dnpk.sekund.sdk.theme`) named
   `"<plugin id>.<name>"`, with a light and a dark default:

   ```kotlin
   val TodayColor = ColorToken("calendar.todayColor", "Today", light = Color(0xFF2563EB), dark = Color(0xFF6EA0FF))

   override fun register(registrar: PluginRegistrar) {
       registrar.themeTokens(listOf(TodayColor))
   }

   Text("Today", color = Sekund.pluginToken(TodayColor))
   ```

   Registered tokens appear in Settings → Appearance and the companion, and can be set in
   config.json's `theme.overrides` like the built-in ones (`"calendar.todayColor": "#FF9F0A"`).
   A `NumberToken` has a `min` and `max`; values outside them are reported and the default used.
   See `CalendarTokens.kt` and the slideshow's `scrimStrength` for examples.
3. **Check both modes.** Your defaults should meet the same 4.5:1 contrast as the core palettes in
   both light and dark.
4. Only listen for the `ThemeChanged` event if you draw outside Compose; `Sekund.theme` and
   `Sekund.pluginToken` recompose by themselves.

Declarative widgets (JSON) have no tokens of their own; they're drawn with the core components and
follow the theme automatically.

## Night dimming and burn-in

Separate from the theme, config.json's `display` section can dim the screen at night and shift
everything by up to 3 dp now and then to avoid burn-in. See [config.md](config.md).
