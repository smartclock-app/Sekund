package uk.dnpk.sekund.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.json.JsonObject
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.DARK_OVERRIDES_KEY
import uk.dnpk.sekund.protocol.config.LIGHT_OVERRIDES_KEY
import uk.dnpk.sekund.protocol.config.ThemeConfig
import uk.dnpk.sekund.protocol.config.ThemeMode
import uk.dnpk.sekund.protocol.settings.SettingsIssue
import uk.dnpk.sekund.runtime.theme.ThemeEdits
import uk.dnpk.sekund.runtime.theme.ThemePart
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * Settings → Appearance: light, dark or auto (switches straight away), and links to the pages that
 * change the schedule, each mode's colours, and the sizes.
 *
 * @param issues problems with `theme` in config.json (ThemeController.issues).
 * @param onOpen opens the page for one part of the theme ([ThemePartPage]).
 * @param displayProblems how many of config.json's `display` settings have problems.
 * @param onOpenDisplay opens night dimming and pixel shift ([DisplayPage]).
 */
@Composable
internal fun AppearanceSection(
    config: AppConfig,
    issues: List<SettingsIssue>,
    edit: ((AppConfig) -> AppConfig) -> Unit,
    onOpen: (ThemePart) -> Unit,
    displayProblems: Int,
    onOpenDisplay: () -> Unit,
) {
    val theme = config.theme
    SettingsGroup(title = "Appearance") {
        ChipsRow(
            title = "Mode",
            options = listOf(
                PickOption("light", "Light"),
                PickOption("dark", "Dark"),
                PickOption("auto", "Auto"),
            ),
            selected = ThemeEdits.modeName(theme.mode),
            onPick = { name ->
                val mode = ThemeEdits.modeOf(name) ?: ThemeMode.Light
                edit { current -> current.copy(theme = current.theme.copy(mode = mode)) }
            },
        )
        RowDivider()
        PartLink(
            title = "Dark mode schedule",
            summary = if (theme.mode == ThemeMode.Auto) "Dark from ${theme.darkFrom} until ${theme.darkUntil}" else "Used in Auto mode",
            problems = problemsIn(issues, ThemePart.General),
            onClick = { onOpen(ThemePart.General) },
        )
        RowDivider()
        PartLink(
            title = "Light mode colours",
            summary = changedSummary(modeObjectSize(theme, LIGHT_OVERRIDES_KEY)),
            problems = problemsIn(issues, ThemePart.Light),
            onClick = { onOpen(ThemePart.Light) },
        )
        RowDivider()
        PartLink(
            title = "Dark mode colours",
            summary = changedSummary(modeObjectSize(theme, DARK_OVERRIDES_KEY)),
            problems = problemsIn(issues, ThemePart.Dark),
            onClick = { onOpen(ThemePart.Dark) },
        )
        RowDivider()
        PartLink(
            title = "Sizes and text",
            summary = changedSummary(theme.overrides.keys.count { key -> key != LIGHT_OVERRIDES_KEY && key != DARK_OVERRIDES_KEY }),
            problems = problemsIn(issues, ThemePart.Shared),
            onClick = { onOpen(ThemePart.Shared) },
        )
        RowDivider()
        PartLink(
            title = DISPLAY_PAGE_TITLE,
            summary = displaySummary(config),
            problems = displayProblems,
            onClick = onOpenDisplay,
        )
    }
}

/** A link row whose subtitle turns into a warning when that part has problems. */
@Composable
private fun PartLink(title: String, summary: String, problems: Int, onClick: () -> Unit) {
    val warning: Color? = if (problems > 0) Sekund.theme.colors.warning else null
    val subtitle = if (problems > 0) "$problems setting(s) need attention" else summary
    SettingsLinkRow(title = title, subtitle = subtitle, subtitleColor = warning, onClick = onClick)
}

private fun changedSummary(count: Int): String = if (count == 0) "Built-in" else "$count changed"

private fun modeObjectSize(theme: ThemeConfig, key: String): Int {
    val value = theme.overrides[key]
    return if (value is JsonObject) value.size else 0
}

/**
 * How many of [issues] belong to [part]. Issues under `overrides.light.` / `overrides.dark.` are that
 * mode's; anything else under `overrides.` is shared; the rest (darkFrom, darkUntil) is General.
 */
internal fun problemsIn(issues: List<SettingsIssue>, part: ThemePart): Int = issuesIn(issues, part).size

/** The [issues] that belong to [part] (see [problemsIn]). */
internal fun issuesIn(issues: List<SettingsIssue>, part: ThemePart): List<SettingsIssue> =
    issues.filter { issue -> partOf(issue) == part }

private fun partOf(issue: SettingsIssue): ThemePart {
    val path = issue.path
    if (isAtOrUnder(path, "overrides.$LIGHT_OVERRIDES_KEY")) return ThemePart.Light
    if (isAtOrUnder(path, "overrides.$DARK_OVERRIDES_KEY")) return ThemePart.Dark
    if (isAtOrUnder(path, "overrides")) return ThemePart.Shared
    return ThemePart.General
}

/** True if [path] is [prefix] itself or something inside it (`"overrides.light"` is not under `"overrides.lig"`). */
private fun isAtOrUnder(path: String, prefix: String): Boolean = path == prefix || path.startsWith("$prefix.")
