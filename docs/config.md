# Editing config.json by hand

Everything Sekund shows is set in `config.json`, in the config folder (where that is on each platform:
[desktop](desktop.md), [Android](android.md)). Settings on the device and the companion app edit the
same file, and so can you, with any text editor.

## Changes apply as soon as you save

Sekund watches the config folder while it runs:

- `config.json`;
- `widgets/` (declarative widgets and photo sources, `*.json`);
- `auth-providers/` (your own sign-in definitions, `*.auth.json`).

About 300 ms after the last save, Sekund reads the changed file again and applies it: widgets
appear or move, the theme changes, and so on. There's no need to restart. (On macOS the system only
reports changes every few seconds, so it can take a little longer there.) `api.port` and
`api.enabled` are the exceptions: they still need a restart.

## Mistakes never cost you the file

If `config.json` can't be read after an edit (a missing comma, say), Sekund:

- keeps running with the last settings that worked;
- shows a card in the sidebar saying what's wrong;
- leaves your file exactly as it is, and doesn't save any changes from Settings or the companion
  until it's fixed.

Fix the file and save again: the card goes away and the new settings apply. A bad value for a single
field (`"orientation": "sideways"`) isn't an error; that field just uses its default.

## Autocomplete with config.schema.json

Sekund writes `config.schema.json` next to `config.json`, and `config.json` starts with:

```json
"$schema": "./config.schema.json"
```

Editors that understand JSON Schema (VS Code does out of the box) then offer completions, show each
setting's description and default, and underline mistakes. The schema covers the whole file:

- the fixed sections (`orientation`, `clock`, `layout`, `api`, `updates`, `server`, `display`,
  `diagnostics`);
- each instance's `settings`, chosen by its `type`, for every widget type installed on this device,
  including your declarative widgets;
- `theme`: `mode`, `darkFrom`, `darkUntil`, and every token you can put in `overrides` (the
  `light` and `dark` colours, plugin tokens such as `calendar.todayColor`, and the shared sizes).

The schema is rewritten whenever the installed widgets change, so it always matches this device.
Unknown keys are flagged, because Sekund silently ignores them and a typo would otherwise go unnoticed.
Don't edit `config.schema.json` itself; Sekund replaces it.

## Night dimming and burn-in protection (`display`)

Settings → Appearance → *Night dimming and burn-in* edits this section; so can you:

```json
"display": {
  "dimDuring": "darkHours",
  "dimFrom": "22:00",
  "dimUntil": "07:00",
  "dimBrightness": 30,
  "pixelShift": false,
  "pixelShiftEvery": 5
}
```

- `dimDuring`: `never` (the default), `darkHours` (the same times as Auto dark mode, `theme.darkFrom`
  → `theme.darkUntil`, whichever mode you use), or `ownTimes` (`dimFrom` → `dimUntil`). Times are
  24-hour `HH:MM`; an end earlier than the start means overnight.
- `dimBrightness`: how bright the screen is while dimmed, 5–100 %. On Android Sekund sets the screen's
  brightness while it's showing (the system setting comes back afterwards). On a computer it can't
  change the monitor's brightness, so it darkens the picture by laying a see-through black layer over it.
- `pixelShift`: moves everything by up to 3 dp, a step every `pixelShiftEvery` minutes (1–60), round a
  small square. Off by default; worth turning on for OLED or plasma screens that show Sekund all day.

A time Sekund can't read turns dimming off and shows the problem on the settings page.
