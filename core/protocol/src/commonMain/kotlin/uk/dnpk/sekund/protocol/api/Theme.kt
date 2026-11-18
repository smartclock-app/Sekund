package uk.dnpk.sekund.protocol.api

import kotlinx.serialization.Serializable
import uk.dnpk.sekund.protocol.config.ThemeConfig
import uk.dnpk.sekund.protocol.settings.SettingsIssue

/**
 * `GET /v1/theme`: config.json's `theme` section, whether dark mode is showing right now, and any
 * problems with it. Sent with the config's ETag, for `PUT /v1/theme`'s `If-Match`.
 *
 * @property issues bad values (each replaced by the built-in one), with paths inside `theme`, e.g.
 *   `"overrides.dark.accent"`.
 */
@Serializable
data class ThemeState(
    val theme: ThemeConfig,
    val isDark: Boolean,
    val issues: List<SettingsIssue>,
)

/** The answer to `PUT /v1/theme`: the config's new ETag, and the saved theme's mode and problems. */
@Serializable
data class ThemeSaved(
    val etag: String,
    val isDark: Boolean,
    val issues: List<SettingsIssue>,
)
