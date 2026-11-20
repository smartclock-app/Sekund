package uk.dnpk.sekund.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.runtime.AppGraph
import uk.dnpk.sekund.runtime.instances.RunningInstance
import uk.dnpk.sekund.runtime.theme.ThemePart
import uk.dnpk.sekund.ui.components.ErrorCard
import uk.dnpk.sekund.ui.theme.Sekund

/** Which page of the settings screen is showing. */
private sealed class SettingsPage {
    data object Home : SettingsPage()

    data object Add : SettingsPage()

    data class Edit(val instanceId: String) : SettingsPage()

    /** One part of Appearance: the schedule, a mode's colours, or the sizes. */
    data class Theme(val part: ThemePart) : SettingsPage()

    /** Night dimming and burn-in pixel shift. */
    data object Display : SettingsPage()

    /** Version, platform, folders, error reports and the diagnostics zip. */
    data object About : SettingsPage()

    /** Install a widget or sign-in provider from an address (confirmed on screen first). */
    data object InstallFromLink : SettingsPage()
}

/**
 * Sekund's settings, opened from the long-press menu. Everything here is generated: plugin settings come
 * from their descriptors, so a new plugin needs no settings UI code.
 *
 * Every change is saved to config.json straight away (or when "Save" is pressed in an instance's form),
 * and the screen behind updates live.
 *
 * The back arrow goes up a page, and from the first page closes settings.
 */
@Composable
fun SettingsScreen(graph: AppGraph, onClose: () -> Unit) {
    var page by remember { mutableStateOf<SettingsPage>(SettingsPage.Home) }
    var saveProblem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    /** Applies [change] to the config and saves it. Shows why if it couldn't be saved. */
    val edit: (change: (AppConfig) -> AppConfig) -> Unit = { change ->
        scope.launch {
            try {
                val saved = graph.config.update(change)
                saveProblem = if (saved) null else "Not saved: config.json couldn't be read. Fix or delete the file first."
            } catch (refused: IllegalArgumentException) {
                // ConfigEdits refuses impossible changes (e.g. a duplicate id) with this exception.
                saveProblem = refused.message
            }
        }
    }
    val goHome = { page = SettingsPage.Home }

    val title = when (val current = page) {
        SettingsPage.Home -> "Settings"
        SettingsPage.Add -> "Add"
        is SettingsPage.Edit -> current.instanceId
        is SettingsPage.Theme -> titleOf(current.part)
        SettingsPage.Display -> DISPLAY_PAGE_TITLE
        SettingsPage.About -> "About and diagnostics"
        SettingsPage.InstallFromLink -> "Install from a link"
    }
    val onBack = if (page == SettingsPage.Home) onClose else goHome

    SettingsPageScaffold(title = title, onBack = onBack) {
        val problem = saveProblem
        if (problem != null) ErrorCard(title = "Couldn't save", message = problem)

        when (val current = page) {
            SettingsPage.Home -> SettingsHome(
                graph = graph,
                edit = edit,
                onAdd = { page = SettingsPage.Add },
                onEdit = { instanceId -> page = SettingsPage.Edit(instanceId) },
                onOpenTheme = { part -> page = SettingsPage.Theme(part) },
                onOpenDisplay = { page = SettingsPage.Display },
                onOpenAbout = { page = SettingsPage.About },
                onInstallFromLink = { page = SettingsPage.InstallFromLink },
            )
            SettingsPage.Add -> AddInstancePage(
                graph = graph,
                edit = edit,
                onAdded = { instanceId -> page = SettingsPage.Edit(instanceId) },
            )
            is SettingsPage.Edit -> InstanceEditor(
                graph = graph,
                instanceId = current.instanceId,
                edit = edit,
                onBack = goHome,
            )
            is SettingsPage.Theme -> ThemePartPage(
                graph = graph,
                part = current.part,
                edit = edit,
                onBack = goHome,
            )
            SettingsPage.Display -> DisplayPage(graph = graph, edit = edit, onBack = goHome)
            SettingsPage.About -> AboutPage(graph = graph, edit = edit)
            SettingsPage.InstallFromLink -> InstallFromLinkPage(install = graph.links::installFromUrl)
        }
    }
}

/** The first page: general settings, the layout, and every configured instance. */
@Composable
private fun SettingsHome(
    graph: AppGraph,
    edit: ((AppConfig) -> AppConfig) -> Unit,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenTheme: (ThemePart) -> Unit,
    onOpenDisplay: () -> Unit,
    onOpenAbout: () -> Unit,
    onInstallFromLink: () -> Unit,
) {
    val config by graph.config.config.collectAsState()
    val instances by graph.instances.instances.collectAsState()
    val loadProblem by graph.config.loadProblem.collectAsState()
    val declarativeProblems by graph.declarative.problems.collectAsState()
    val themeIssues by graph.theme.issues.collectAsState()
    val displayIssues by graph.display.issues.collectAsState()

    val problem = loadProblem
    if (problem != null) ErrorCard(title = "config.json has a problem", message = problem)
    for (registryProblem in graph.registry.problems) {
        ErrorCard(title = "Plugin problem", message = registryProblem)
    }
    for (definitionProblem in declarativeProblems) {
        ErrorCard(title = "Widget definition problem", message = definitionProblem)
    }

    GeneralSection(config = config, instances = instances, registry = graph.registry, edit = edit)

    AppearanceSection(
        config = config,
        issues = themeIssues,
        edit = edit,
        onOpen = onOpenTheme,
        displayProblems = displayIssues.size,
        onOpenDisplay = onOpenDisplay,
    )

    val relayStatus by graph.relay.status.collectAsState()
    ServerSection(config = config, status = relayStatus, edit = edit)

    LayoutSection(config = config, instances = instances, registry = graph.registry, edit = edit)

    SettingsGroup(title = "Widgets and sources") {
        for ((index, instance) in instances.values.withIndex()) {
            if (index > 0) RowDivider()
            val typeName = graph.registry.contribution(instance.config.type)?.name ?: instance.config.type
            val (status, statusColor) = instanceStatus(instance)
            SettingsLinkRow(
                title = instance.id,
                subtitle = if (status == null) typeName else "$typeName · $status",
                subtitleColor = statusColor,
                onClick = { onEdit(instance.id) },
            )
        }
        if (instances.isNotEmpty()) RowDivider()
        SettingsLinkRow(title = "Add a widget or source…", onClick = onAdd)
        RowDivider()
        SettingsLinkRow(
            title = "Install from a link…",
            subtitle = "A widget or sign-in provider someone shared",
            onClick = onInstallFromLink,
        )
    }

    SettingsGroup(title = null) {
        SettingsLinkRow(
            title = "About and diagnostics",
            subtitle = "Version ${graph.api.platform.appVersion} · folders · error reports · export",
            onClick = onOpenAbout,
        )
    }
}

/** A short note about an instance that isn't happy, and the colour to show it in; nulls when all is well. */
@Composable
private fun instanceStatus(instance: RunningInstance): Pair<String?, Color?> {
    val colors = Sekund.theme.colors
    return when (instance) {
        is RunningInstance.Failed -> Pair(instance.reason, colors.error)
        is RunningInstance.Ready -> {
            if (instance.issues.isEmpty()) Pair(null, null) else Pair("${instance.issues.size} setting(s) need attention", colors.warning)
        }
    }
}
