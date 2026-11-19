# Error reports

Release builds of Sekund send crashes and errors to the developer's [Sentry](https://sentry.io) project, so
problems on real devices get noticed and fixed. You can turn this off, and builds without a Sentry project
(anything you build yourself, unless you give it one) never send anything.

## What is sent

- **Crashes**: anything that would stop the app.
- **Errors** the app logs, e.g. "Couldn't read the connected accounts".
- **Widgets and sources that crash**, tagged with the plugin and the instance's type (`plugin: weather`,
  `instance.type: weather`). Never the instance's settings: they can hold addresses, names and keys.
- **Breadcrumbs**: the info and warning lines logged before an error, to show what led up to it.
- The app version (the release) and the platform (`android` or `desktop`, the environment), plus what Sentry
  adds itself: the OS and its version, the device model, memory, and the stack trace.

What is **never** sent:

- query strings: every URL in a report has its `?...` replaced by `?[removed]` (API keys often travel there);
- the `Authorization` and `Cookie` headers;
- your IP address, user name or computer name (`sendDefaultPii` and the server name are off);
- config.json, settings, accounts or their credentials.

The scrubbing happens on the device, in Sentry's `beforeSend`, before anything leaves it
(`runtime/diagnostics` in `:app:runtime`; the rules are in `ReportScrubbing` in `:core:protocol`).

## Turning it off

**Settings → Diagnostics → Send error reports**, or in config.json:

```json
"diagnostics": { "sendErrorReports": false }
```

It applies straight away. On builds without a Sentry project the setting shows "This build doesn't send any".

## Where the Sentry project comes from

The DSN (the address reports go to) is built into the app, in
`app/runtime/src/commonMain/composeResources/files/diagnostics/sentry.json`. The repository's copy is empty:

```json
{ "dsn": "" }
```

Release builds get it from the `SENTRY_DSN` repository secret: `.github/actions/prepare-build` runs
`scripts/write-sentry-config.sh`, which writes the secret into that file before Gradle builds the app
(see [releasing.md](releasing.md)). Don't commit a filled-in copy.

**Building your own**: to send reports to your own Sentry project (sentry.io or self-hosted), write the file
before building:

```sh
SENTRY_DSN=https://<key>@sentry.example.org/<project> scripts/write-sentry-config.sh
./gradlew :app:androidApp:assembleRelease
git checkout app/runtime/src/commonMain/composeResources/files/diagnostics/sentry.json   # back to empty
```

Leave it empty and the build sends nothing.

## The server

The [Sekund server](server.md) reports unexpected errors (anything that would answer "500") when the
`SENTRY_DSN` environment variable is set when it starts, e.g. in Docker:

```sh
docker run -e SENTRY_DSN=https://<key>@sentry.example.org/<project> ... ghcr.io/<owner>/sekund-server
```

Its reports have the environment `server`, the release `sekund.version`, and the route that failed (without
its query string). The same scrubbing applies. Without `SENTRY_DSN` nothing is sent.
