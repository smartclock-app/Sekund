# Sekund device API (v1)

The API a companion app uses to set up and control a Sekund device on the local network. Later, the
optional server will relay the **same paths** (`https://server/v1/devices/{deviceId}/…`), so a companion
needs one client with a swappable base URL.

The request and response types are Kotlin data classes in `:core:protocol` (`protocol/api`,
`protocol/config`, `protocol/settings`, `protocol/declarative`, `protocol/auth`). They are the source of
truth; this document describes them.

## Basics

- **Transport:** HTTP/1.1 + JSON on port `8080` (`api.port` in config.json), plus one WebSocket.
- **Version:** everything is under `/v1`. `GET /v1/device` returns `apiVersion` (currently `1`), and so
  does the mDNS TXT record. It only changes for breaking changes.
- **Unknown fields:** ignore fields you don't know; the device does the same.
- **Authentication:** everything except pairing needs `Authorization: Bearer <token>`.

### Discovery (mDNS / DNS-SD)

Devices announce `<name>._sekund._tcp.local` on the API port, with TXT records:

| Key | Example | Meaning |
|---|---|---|
| `id` | `dev_komaxzAJ5tZS` | Permanent device id (also in `GET /v1/device`) |
| `name` | `Kitchen` | `api.deviceName` from config.json |
| `api` | `1` | API version |
| `ver` | `1.2.0` | App version |

Try it with `dns-sd -B _sekund._tcp` (macOS) or `avahi-browse -r _sekund._tcp` (Linux).

### Errors

Every error has an HTTP status and this body:

```json
{ "error": { "code": "not_found", "message": "No instance called 'x'", "details": null } }
```

| `code` | Status | When |
|---|---|---|
| `bad_request` | 400 | Malformed JSON, missing field, impossible request |
| `unauthorized` | 401 | Missing/invalid token, or wrong PIN |
| `not_found` | 404 | No such instance, account, definition… |
| `conflict` | 409 | Duplicate id, or config.json on disk is broken and can't be saved |
| `precondition_failed` | 412 | `If-Match` doesn't match the current config |
| `invalid` | 422 | Validation failed; `details` lists the issues (`[{path, message}]`) |
| `precondition_required` | 428 | `PUT`/`PATCH /v1/config` without `If-Match` |
| `too_many_attempts` | 429 | Too many pairing requests or wrong PINs |
| `unavailable` | 501 | Not supported yet (e.g. custom sign-in handlers) |
| `internal` | 500 | A bug; the device log has details |

## Pairing

Only someone who can see the screen can pair.

1. `POST /v1/pair` with `{"clientName": "Danny's phone"}` → `{"pairingId", "expiresAt"}`.
   The device shows "Pair with Danny's phone? PIN 499 852" at the top of the sidebar.
2. The person types the PIN into the companion.
3. `POST /v1/pair/confirm` with `{"pairingId", "pin": "499852"}` → `{"token", "clientId", "deviceId"}`.

A companion that opens `sekund://pair?client=<name>&id=<pairing id>` on the device itself skips step 1:
it picks the pairing id (16–64 random letters, digits, `-`, `_`) and confirms with it. See
[deep-links.md](../deep-links.md#pairing-links).

A paired client has full access: its token can use every route below, the same as any other paired
client. There are no limited tokens; unpair a client (`DELETE /v1/clients/{id}`) to take its access away.

Store the token securely: it's shown only once (the device keeps only its SHA-256 hash). A pairing lasts
5 minutes and allows 5 wrong PINs; at most 3 can be waiting at once.

| Route | Does |
|---|---|
| `GET /v1/clients` | Paired companions: `[{id, name, pairedAt, lastSeenAt}]` |
| `DELETE /v1/clients/{id}` | Unpair; that token stops working immediately |

```sh
curl -X POST http://sekund.local:8080/v1/pair -H 'content-type: application/json' -d '{"clientName":"curl"}'
curl -X POST http://sekund.local:8080/v1/pair/confirm -H 'content-type: application/json' \
     -d '{"pairingId":"tC_qPXMtX3d2","pin":"499852"}'
export TOKEN=...   # from the answer
curl http://sekund.local:8080/v1/device -H "Authorization: Bearer $TOKEN"
```

## Device and catalog

`GET /v1/device` → `DeviceInfo`:

```json
{ "id": "dev_komaxzAJ5tZS", "name": "Kitchen", "appVersion": "1.2.0", "apiVersion": 1, "platform": "android",
  "capabilities": ["DisplayControl", "Kiosk"], "paths": { "config": "...", "data": "...", "logs": "..." },
  "serverSignIns": ["google"] }
```

`serverSignIns` lists the auth providers the device can sign in to through its Sekund server right now
(empty without one; see "Signing in through the server" below).

Hide features the device lacks: `capabilities` can include `DisplayControl`, `Kiosk`, `SelfUpdate`,
`OpenBrowser`, `VideoPlayback`.

`GET /v1/catalog` → `Catalog`: everything that can be configured, with the forms to configure it. **Render
the whole settings UI from this**, so new plugins and declarative widgets need no companion update.

```jsonc
{
  "plugins": [{ "manifest": { "id": "weather", "name": "Weather", "version": "1.0.0", "requires": { "auth": [...] } },
                "declarative": true,
                "auth": [{ "provider": "openweather", "optional": false, "providerInstalled": true, "accountsConnected": 1 }] }],
  "types": [{ "type": "weather", "pluginId": "weather", "name": "Weather", "extensionPoint": "widget",
              "locations": ["main", "sidebar"], "settings": { "fields": [ /* FieldDescriptor */ ] },
              "unavailable": null }],
  "extensionPoints": [{ "id": "widget", "name": "Widgets" }, { "id": "clockFace", "name": "Clock faces" }, ...],
  "problems": ["widgets/broken.widget.json: view A widget needs a view"],
  "theme": { "general": { "fields": [...] }, "light": { "fields": [...] }, "dark": { "fields": [...] }, "shared": { "fields": [...] } }
}
```

`theme` is the Appearance settings as forms; see [Theme](#theme).

### Settings forms (`SettingsDescriptor`)

`settings.fields` is a list of fields, each with `kind`, `key`, `label`, optional `description`, and `required`.

| `kind` | Extra keys | Value stored in settings |
|---|---|---|
| `text` | `default`, `placeholder`, `multiline` | string |
| `number` | `default`, `min`, `max` | whole number |
| `toggle` | `default` | boolean |
| `choice` | `options: [{value, label}]`, `default` | one option's `value` |
| `duration` | `default`, `min` | string such as `"15m"`, `"1h 30m"` |
| `color` | `default` | `"#RRGGBB"` or `"#AARRGGBB"` |
| `textList` | `default` | list of strings |
| `objectList` | `item` (a nested SettingsDescriptor) | list of objects |
| `account` | `provider` | an account id from `GET /v1/accounts` (or null) |
| `instanceRefs` | `extensionPoint` | list of instance ids whose type has that extension point |

Invalid values never break anything: the device falls back to the default and reports an issue.

## Config

`GET /v1/config` → the whole config.json (`AppConfig`), with an `ETag` header:

```jsonc
{
  "version": 1,
  "orientation": "landscape",            // or "portrait"
  "clock": { "use24Hour": false, "showSeconds": true },
  "clockFace": "clock",                  // instance id of a clock face
  "layout": { "main": ["weather"], "sidebar": ["calendar"] },
  "instances": [{ "id": "weather", "type": "weather", "settings": { ... }, "refreshInterval": "30m" }],
  "api": { "enabled": true, "port": 8080, "deviceName": "Kitchen" },
  "server": { "url": "https://sekund.example.org" },  // the optional Sekund server; null for none
  "theme": { "mode": "light", "darkFrom": "22:00", "darkUntil": "07:00", "overrides": {} }  // see Theme
}
```

Changing it:

| Route | Body | Notes |
|---|---|---|
| `PATCH /v1/config` | JSON Merge Patch (RFC 7386) | **`If-Match` required.** `{"clock": {"use24Hour": true}}` changes only that. `null` removes a key. |
| `PUT /v1/config` | a whole `AppConfig` | **`If-Match` required.** |
| `PUT /v1/layout` | `{"main": [...], "sidebar": [...]}` | `If-Match` optional |

Every change answers `ConfigSaved`: `{"etag", "issues": [{instanceId, path, message}]}` and backs up the
previous config.json (the last 5 are kept). If someone else changed the config since your `GET`, you get
`412` and should fetch it again. Send `If-Match: *` to overwrite regardless. Changes apply live on the
device; nothing restarts except the instances whose settings changed. `api` changes apply after a restart.

### Instances

| Route | Body → answer |
|---|---|
| `GET /v1/instances` | → `[InstanceStatus]`: `{config, running, problem, issues}` |
| `GET /v1/instances/{id}` | → `InstanceStatus` |
| `POST /v1/instances` | `{type, id?, settings?, refreshInterval?, location?}` → `201` + the new `InstanceConfig`. Missing settings take defaults; `location` (`"main"`/`"sidebar"`) places a widget at the end of that zone. |
| `PUT /v1/instances/{id}` | `{settings, refreshInterval?}` → `ConfigSaved` |
| `DELETE /v1/instances/{id}` | → `ConfigSaved`; also removes it from the layout |

### Theme

Light or dark mode, the Auto schedule, and design-token changes live in config.json's `theme`:

```jsonc
"theme": {
  "mode": "auto",                 // "light" (default), "dark", or "auto" = dark from darkFrom until darkUntil
  "darkFrom": "22:00",            // 24-hour "HH:MM"; darkUntil may be earlier (= dark overnight)
  "darkUntil": "07:00",
  "overrides": {
    "light": { "accent": "#0A84FF" },                                   // light mode only
    "dark": { "accent": "#5AC8FA", "calendar.todayColor": "#FF9F0A" },  // dark mode only
    "cardRadius": 20,                                                   // anything else: both modes
    "fontScale": 1.25
  }
}
```

| Route | Body → answer |
|---|---|
| `GET /v1/theme` | → `ThemeState`: `{theme, isDark, issues: [{path, message}]}`, with the config's `ETag` |
| `PUT /v1/theme` | a whole `theme` object → `ThemeSaved`: `{etag, isDark, issues}`. **`If-Match` required** (the same ETag as `/v1/config`). |

Bad values are saved as sent and reported in `issues` (paths inside `theme`, e.g. `"overrides.dark.card"`);
the device uses the built-in value until they're fixed. Mode switches publish no API event of their own;
`configChanged` covers edits, and Auto switches happen on the device's clock.

**Tokens.** The forms in `GET /v1/catalog`'s `theme` list every token with its label and default:
`general` (mode, schedule), `light` and `dark` (`overrides.light` / `overrides.dark`, with each mode's
defaults), `shared` (keys directly in `overrides`). Only write values that differ from the default.

| Token | Kind | Notes |
|---|---|---|
| `background`, `onBackground`, `surfaceTint`, `card`, `cardElevated`, `onCard`, `onCardMuted`, `outline`, `accent`, `onAccent`, `success`, `warning`, `error`, `scrim`, `onPhoto`, `photoScrim`, `focusRing` | colour | `"#RRGGBB"` or `"#AARRGGBB"` |
| `cardRadius`, `cardPadding`, `spacing`, `panelRadius`, `cardShadow` | number (dp) | 0–64 (`panelRadius` 0–96, `cardShadow` 0–32) |
| `clockScale`, `fontScale` | number | 0.5–3; a number or a string like `"1.25"` |
| `<pluginId>.<name>` | colour or whole number | declared by plugins, e.g. `calendar.todayColor`, `slideshow.scrimStrength` (0–200 %) |

Any token can go at any level; a mode's own value wins over one set for both.

## Declarative widgets and auth providers

Both are definition files, sent as the request body (comments and trailing commas allowed). Formats:
[declarative widgets](../plugins/declarative-widgets.md), [auth providers](../plugins/authoring.md).

| Route | Does |
|---|---|
| `GET /v1/declarative-widgets` | `[{id, name, kind, builtIn}]` |
| `GET /v1/declarative-widgets/{id}` | The definition text |
| `PUT /v1/declarative-widgets/{id}` | Install or replace. → `{"saved": true, "issues": []}`, or `422` with the issues in `details`. Takes effect immediately. |
| `DELETE /v1/declarative-widgets/{id}` | Remove the user's file (a built-in one with the same id comes back) |
| `GET /v1/auth-providers` | `[{id, name, kind: "authProvider", builtIn}]` |
| `GET /v1/auth-providers/{id}` | The definition |
| `PUT /v1/auth-providers/{id}` | Install or replace (same answers as above) |
| `DELETE /v1/auth-providers/{id}` | Remove the user's file |

The `id` in the path must match the id inside the definition.

## Accounts

Accounts hold credentials; settings only ever store an account's id. Credentials never leave the device.

| Route | Body → answer |
|---|---|
| `GET /v1/accounts` | → `[{id, provider, label, state, reason?}]`; `state` is `valid`, `refreshing`, `needsReauth` or `notFound` |
| `POST /v1/accounts` | `ConnectAccount` → `AccountFlow` |
| `GET /v1/accounts/flows/{flowId}` | → `AccountFlow` |
| `POST /v1/accounts/flows/{flowId}/code` | `{code, state}` → `AccountFlow` |
| `PUT /v1/accounts/{id}/credential` | `{accessToken?, refreshToken?, expiresInSeconds?, apiKey?}` → `AccountSummary`. Last resort, for providers a companion signs in to itself. |
| `DELETE /v1/accounts/{id}` | Revokes the token with the service (if it can) and forgets the account |

`ConnectAccount`: `{provider, method?, fields?, key?, clientId?, clientSecret?, redirectUri?, reconnect?, viaServer?}`.
`method` is the index into the provider's `methods` (default `0`, the preferred one). `fields` fills the
provider's extra fields (e.g. `instance_url`). `reconnect` updates an existing account instead of adding one.

`AccountFlow` (by `kind`):

| `kind` | Means |
|---|---|
| `connected` | Done: `{account}` |
| `deviceCode` | `{flowId, userCode, verificationUrl, qrUrl}`. The device also shows the code. Watch `accountsChanged` events or poll the flow. |
| `authorizationCode` | `{flowId, authorizeUrl, redirectUri, expiresAt}`. See below. |
| `openUrl` | `{flowId, url, expiresAt}`: signing in through the Sekund server. Open `url` in any browser; the device finishes by itself. |
| `failed` | `{reason}` |

### By method

- **API key / token** (`apiKey`, `bearer`): send `key`; the answer is `connected`.
- **Device code** (`oauth2.deviceCode`, e.g. Trakt): the device polls the service; nothing more to send.
- **Authorization code, companion-assisted** (`oauth2.authorizationCode`, e.g. Google, with no server):
  1. `POST /v1/accounts` with `redirectUri` set to the companion's registered redirect (custom scheme or
     app link). Send `clientId`/`clientSecret` if the provider uses the person's own OAuth client.
  2. The device makes the PKCE verifier and `state` (it keeps the verifier) and returns `authorizeUrl`.
  3. Open `authorizeUrl` in Custom Tabs / ASWebAuthenticationSession.
  4. When the browser comes back to `redirectUri`, send its `code` and `state` to
     `POST /v1/accounts/flows/{flowId}/code`.
  5. The device checks `state`, swaps the code for tokens and answers `connected`. Flows expire after 10 minutes.

  Started on the device's own screen instead (only for providers whose method has a `companion` client:
  `{"clientId", "redirectUri"}`), the device does step 1 itself with that client and shows a QR code of
  `sekundcompanion://auth?device=<id>&flow=<flowId>`. The companion opens it, reads the flow with
  `GET /v1/accounts/flows/{flowId}` and carries on from step 3.
- **Signing in through the server** (`oauth2.authorizationCode` with `"client": {"mode": "byoOrServer"}`, when the
  provider is in `GET /v1/device`'s `serverSignIns`): `POST /v1/accounts` with `"viaServer": true` (no
  `redirectUri` or client needed). The answer is `openUrl`; open its `url` anywhere (the device also shows it
  as a QR code). The server signs in with its own client and delivers the tokens to the device, which answers
  later polls with `connected`. Such accounts are refreshed through the server. `409` if the server can't sign
  in to that provider, `503` if the device isn't connected to it. See [docs/server.md](../server.md).

## Actions

`GET /v1/actions` → `[{name, description}]`. `POST /v1/actions/{name}` → `{name, ok, message?}`. The body
is optional: send a JSON object only to actions that take arguments.

| Name | Does |
|---|---|
| `device.reload` | Restart every widget and source |
| `device.refresh` | Fetch fresh data for everything now |
| `update.check` | Look for a new version of Sekund now (fails with the reason if the check fails) |
| `update.install` | Download and install the new version, if there is one (fails if there's none) |
| `display.on` / `display.off` | Turn the screen on or off. Only listed with the `DisplayControl` capability. On Android, `display.off` fails with a message until display control is enabled on the device (long-press menu → *Enable display control*). On desktop and the Raspberry Pi it needs a `display.json` (see [desktop.md](../desktop.md#turning-the-screen-on-and-off)), and fails with the command's output if the command fails |
| `kiosk.enter` / `kiosk.exit` | Lock the device to Sekund, or unlock it until the app restarts. Only listed with the `Kiosk` capability (Android device owner; on desktop, the full-screen kiosk window) |
| `definitions.installFromUrl` | Body `{"url": "https://…"}`: install a widget, photo source or sign-in provider from that address, **once someone allows it on the device's screen** (see [deep-links.md](../deep-links.md)). Answers at once with `ok: true` and "Waiting for someone to allow it…"; the outcome follows as a second `{name, ok, message}` on the events stream (denied, nobody answered within 2 minutes, a download or definition problem, or installed). 400 without a `url` |
| `<instanceId>.refresh` | Fetch fresh data for one instance now |
| `<instanceId>.<name>` | An action the instance's plugin offers, e.g. `photos.skip` (listed by `GET /v1/actions`) |

## Links

`POST /v1/links` with `{"url": "sekund://…"}` opens a [`sekund://` link](../deep-links.md) as if the
device's own system had: 202 when it's readable (what happens next is up to the person at the screen),
400 when it isn't. The desktop app uses this to pass a link on to its running copy.

## Logs

`GET /v1/logs?tail=200` → `[{at, level, tag, message}]`, oldest first (info and above, at most 500).
The full log is in `<logs>/sekund.log` on the device.

## Diagnostics zip

`GET /v1/diagnostics.zip` → `application/zip` (`Content-Disposition: attachment; filename=sekund-diagnostics.zip`),
the same zip as Settings → About and diagnostics → Export diagnostics: `config.json`, `widgets/`,
`auth-providers/`, `logs/` and `device.json` (what `GET /v1/device` answers). Scrubbed of secrets; see
[diagnostics.md](../diagnostics.md#the-diagnostics-zip).

## Events (`WS /v1/events`)

A WebSocket with one JSON message per event. Authenticate with the `Authorization` header, or (because
browsers can't set headers on WebSockets) `?token=<token>`. On connect you first get the current state
(`configChanged`, `instancesChanged`, `accountsChanged`, and an `alertRaised` per alert), then every
change. Ignore kinds you don't know.

| `kind` | Fields | When |
|---|---|---|
| `configChanged` | `etag` | config.json changed (from anywhere: API, device settings, import) |
| `instancesChanged` | `instances: [InstanceStatus]` | An instance started, failed, was changed or removed |
| `accountsChanged` | `accounts: [AccountSummary]` | An account was added, removed or changed state |
| `alertRaised` | `owner, title, subtitle?` | An alert card appeared (pairing PINs are never sent) |
| `alertCleared` | `owner` | An alert card went away |
| `log` | `line: {at, level, tag, message}` | A log line (info and above) |
| `actionResult` | `result: {name, ok, message?}` | An action finished |

## Importing the old app's config

`POST /v1/import/legacy` with the old Tauri app's config.json as the body → `{instances, accounts, notes, etag}`.

The current config is backed up and replaced. Credentials in the old file (API keys, OAuth tokens) become
accounts; the new config refers to them by id. `notes` lists anything that couldn't be carried over. The
same import happens automatically if an old-format config.json is found when the app starts. If the old
app's `variables.css` is in the device's config folder, the style changes in it (accent and text colours,
card padding and radius, text and clock scale) become `theme.overrides`.

## Companion requirements

What the companion (`SekundCompanion`, Flutter) needs in order to work with this API. The redesign itself
is out of scope here.

1. **Discovery:** browse `_sekund._tcp`; show `name`; remember devices by the TXT `id`. Allow entering an
   address by hand as a fallback.
2. **Pairing:** the PIN flow above; store the token per device in secure storage; handle `401` by offering
   to pair again.
3. **Catalog-driven settings:** render `GET /v1/catalog` types and their `SettingsDescriptor` forms
   generically (all field kinds above); show `issues` next to fields and `unavailable`/`problems` as warnings;
   when adding an instance whose plugin needs an account, walk through connecting one first.
4. **Config editing:** keep the `ETag`; send `If-Match`; on `412`, refetch and reapply. Prefer the targeted
   routes (`/instances`, `/layout`) and `PATCH` over `PUT`.
5. **Accounts:** list and remove; connect with each `AccountFlow` kind, including the companion-assisted
   authorization-code steps. Register a redirect (custom scheme or app link) per provider client, and handle
   the deep link `sekundcompanion://auth?device=<id>&flow=<flowId>`. The device shows it as a QR code when
   someone starts a browser sign-in on its own screen (for providers with a `companion` client): fetch
   `GET /v1/accounts/flows/{flowId}`, open its `authorizeUrl`, then send the redirect's `code` and `state` to
   `POST /v1/accounts/flows/{flowId}/code`.
6. **Events:** keep `WS /v1/events` open while a device screen is visible; refresh views on `configChanged`,
   `instancesChanged` and `accountsChanged`; show `accountsChanged` progress during sign-in.
7. **Definitions:** install declarative widgets (paste, file or URL) and auth providers with `PUT`, showing
   the `422` issues.
8. **Legacy import:** offer to send an old config.json to `POST /v1/import/legacy` and show its `notes`.
9. **Server (optional):** sign up / sign in to a Sekund server, claim devices with the code they show, and
   use the same client with the base URL `https://<server>/v1/devices/{deviceId}` and the server session
   token. Offer `viaServer` sign-ins for providers in `serverSignIns`. A device waiting to be claimed shows
   `sekundcompanion://claim?server=<url>&code=<code>` as a QR code; handle that deep link too. See
   [docs/server.md](../server.md).
