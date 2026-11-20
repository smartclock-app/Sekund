# Links (`sekund://`)

A display can be handed a widget, a sign-in provider or a whole old config with a link, for example
from a web page, a chat message or a QR code scanned on the device itself. **Nothing changes until
someone at the screen allows it.**

## The links

| Link | Does |
|---|---|
| `sekund://import?url=<address>` | Downloads the file at `<address>` (http or https, at most 1 MB), works out what it is, and asks on screen whether to install it |
| `sekund://pair?client=<name>&id=<pairing id>` | Shows a pairing PIN for the companion called `<name>`, as `POST /v1/pair` does |

Encode the values (`url=https%3A%2F%2Fexample.com%2Fbins.widget.json`). Anything else is refused, and
the screen says why for 20 seconds.

### What can be imported

The file name decides first, then the content:

| File | Recognised by | Installed as |
|---|---|---|
| `*.widget.json`, `*.photos.json`, `*.calendar.json` | a `manifest` | `<config>/widgets/<id>.widget.json` (or `.photos.json`, `.calendar.json`) — see [declarative widgets](plugins/declarative-widgets.md) |
| `*.auth.json` | `methods` and `baseUrls` | `<config>/auth-providers/<id>.auth.json` |
| an old Sekund `config.json` | `widgets` and no `instances` | replaces the current setup, like `POST /v1/import/legacy` (config.json is backed up first) |

A definition with mistakes isn't offered at all: the screen shows the first problems instead.

### The question on screen

Before anything is written the display shows, above everything else:

- what it is and its name ("Install widget 'Bin day'?"),
- where it came from (the download's host),
- every host it will contact (a definition's `hosts`; a provider's `baseUrls` and sign-in addresses).
  An address filled in from settings shows as "an address you enter",
- whether it replaces something already installed, and other notes (the providers a widget signs in
  with; an old config's number of widgets and accounts).

**Deny** has the focus, so an accidental OK on a remote installs nothing. Nobody answering within
**2 minutes** counts as Deny.

### Pairing links

A companion that opens `sekund://pair` on the device can't read the answer of `POST /v1/pair`, so it
picks the pairing id itself: 16 to 64 letters, digits, `-` or `_`, random. The device shows the usual
"Pair with …? PIN …" alert; the companion then calls `POST /v1/pair/confirm` with that id and the PIN.
The PIN is the confirmation here, so there's no extra Allow/Deny question.

## Without a link

- **On the device:** Settings → *Install from a link…*, then type the address of a widget or sign-in
  provider. The same question follows.
- **From a companion:** the action `definitions.installFromUrl` with `{"url": "…"}` (see
  [device-api.md](api/device-api.md#actions)). Old configs are refused there; use `POST /v1/import/legacy`.

## Each platform

- **Android:** Sekund's screen handles `sekund://` (a `VIEW` intent filter). Test with
  `adb -s <device> shell am start -a android.intent.action.VIEW -d "'sekund://import?url=…'"`.
- **macOS:** the app declares the scheme (`CFBundleURLTypes`); macOS hands links to the running app.
- **Linux (.deb):** the menu entry declares `MimeType=x-scheme-handler/sekund` and runs
  `/opt/sekund/bin/Sekund %u` (added by `scripts/add-deb-url-handler.sh` when the package is built).
  `xdg-open 'sekund://…'` then works.
- **Command line (any desktop):** `Sekund 'sekund://…'`. If Sekund is already running, the link goes to
  that copy and the new process quits at once: the running copy writes its private loopback address and
  a token made fresh at each start to `<data>/running.json` (owner-only), and the new process sends the
  link to `POST /v1/links` there. If nothing answers, Sekund starts and opens the link itself.
