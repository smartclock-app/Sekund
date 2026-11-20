# plugins/google

Google services. For now one contribution: **Google Calendar** (`google-calendar`), a calendar source that
the calendar widget can show.

| File | What it does |
|---|---|
| `GooglePlugin.kt` | Registers the source and declares the `google` sign-in (calendar.readonly scope). |
| `GoogleCalendarSettings.kt` | Account, which calendars (by name; empty = all), events per calendar, show repeats once. |
| `GoogleCalendarApi.kt` | The few Calendar API v3 calls used, with typed answers. |
| `GoogleEventMapper.kt` | Pure conversion to `CalendarEvent`: time zones, all-day events, colours, repeats. |
| `GoogleCalendarSource.kt` | Polls every 5 minutes, syncing all calendars in parallel. |
| `GoogleCalendarSync.kt` | Incremental sync: per calendar, a sync token and the events, kept in instance storage. |
| `GoogleCalendarPush.kt` | With a Sekund server that relays webhooks: Google watch channels on `context.webhooks`, renewed an hour before they expire (at most a week); a change notification refreshes straight away. |

## Signing in

Sign-in, token refresh and saving new tokens are done by the auth registry (`google.auth.json`), not here. With
a server that has a Google OAuth client, the account can also be signed in through the server (see docs/server.md).

**No device-code sign-in.** Google's device flow ("OAuth 2.0 for TV and Limited-Input Device Applications") only
allows `openid`, `email`, `profile`, `drive.appdata`, `drive.file`, `youtube` and `youtube.readonly`
([allowed scopes](https://developers.google.com/identity/protocols/oauth2/limited-input-device#allowedscopes),
checked 2026-11-20). `calendar.readonly` isn't one of them, so `google.auth.json` offers only the
authorization-code flow, finished in a browser by the companion app or a Sekund server. If Google ever adds
Calendar to that list, add an `oauth2.deviceCode` method first in the definition.

The definition sends `include_granted_scopes=true`, so when a reconnect asks for more scopes (a new Google
plugin that needs more than `calendar.readonly`) Google keeps the ones already granted.

## Incremental sync

Every refresh (polled, pushed, or asked for) syncs incrementally with Google's
[sync tokens](https://developers.google.com/workspace/calendar/api/guides/sync):

- A calendar's first sync is a full one: every event in the next 365 days, repeats expanded
  (`singleEvents=true`). Its events and `nextSyncToken` are saved in the instance's storage (key `sync`), so a
  restart carries on incrementally.
- Later syncs pass the token and get only what changed, which is merged in; `status: cancelled` removes an event
  (and, for a repeating event, its occurrences).
- `410 Gone` means the token has expired: it's dropped and the calendar synced in full.
- Once a day a calendar is synced in full anyway, so the 365-day window moves on.
- A sync token can't be combined with a time range or `orderBy`, so sorting, dropping ended events and the
  "events per calendar" limit happen on the device.

Without a server (or if a notification is lost) polling carries on as before.
