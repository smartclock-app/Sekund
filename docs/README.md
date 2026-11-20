# Sekund documentation

**Setting up a display**
- [Android](android.md): tablets and TV boxes, device owner and kiosk mode.
- [Desktop and Raspberry Pi](desktop.md): packages, kiosk with cage, screen on/off commands.
- [Editing config.json](config.md): live changes, mistakes, autocomplete with `config.schema.json`.
- [Updates](updates.md): how devices update themselves.
- [Links](deep-links.md): `sekund://import` and `sekund://pair`, always confirmed on screen.
- [Diagnostics](diagnostics.md): error reports (what is sent to Sentry, how to turn it off) and the diagnostics zip.
- [The Sekund server](server.md) (optional): remote access, webhooks, server-managed sign-ins.

**Extending Sekund**
- [Writing plugins](plugins/authoring.md): a complete example plugin, accounts and webhooks.
- [Design](design.md): tokens, palettes and components, and how plugins theme themselves.
- [Declarative widgets](plugins/declarative-widgets.md): a widget from a JSON file, no Kotlin needed.

**APIs** (for the companion and other clients)
- [Device API](api/device-api.md): the LAN API on each device.
- [Relay protocol](api/relay-protocol.md): how devices and clients talk through the server.

**Maintaining**
- [Releasing](releasing.md): versions, the release workflow, signing keys.
