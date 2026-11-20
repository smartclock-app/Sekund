package uk.dnpk.sekund.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.ui.components.SekundBackHandler
import uk.dnpk.sekund.ui.components.SekundCard
import uk.dnpk.sekund.ui.components.requestFocusWhenReady
import uk.dnpk.sekund.ui.components.sekundArrowKeys
import uk.dnpk.sekund.ui.components.sekundFocusRing
import uk.dnpk.sekund.ui.components.sekundFocusTrap
import uk.dnpk.sekund.ui.components.sekundFocusable
import uk.dnpk.sekund.ui.icons.SekundIcons
import uk.dnpk.sekund.ui.theme.Sekund

// The building blocks the Settings and Accounts screens are made of, so both look the same:
//
//   ‹  Settings                                  (SettingsTopBar)
//
//   GENERAL                                      (SettingsGroup title)
//   ┌──────────────────────────────────────┐
//   │ 24-hour clock                   [on] │     (SettingsSwitchRow)
//   │──────────────────────────────────────│     (RowDivider)
//   │ Show seconds                   [off] │
//   └──────────────────────────────────────┘
//
// Rows are tall (at least 64dp) so they're easy to hit on a touch screen and easy to see when
// focused with a TV remote. Everything you can press shows the focus ring (see ui Focus.kt), and
// a page keeps D-pad focus inside itself, starting on its first control.

/** The widest the settings content gets, so lines stay readable on a big TV. */
private val MaxContentWidth = 760.dp

/** The smallest height of a row in a group: comfortable for a finger or a D-pad. */
private val MinRowHeight = 64.dp

/**
 * A whole settings-style page: a [SettingsTopBar] that stays put, and [content] scrolling below it,
 * centred and no wider than is comfortable to read.
 *
 * With a remote or keyboard: focus starts on the first control of the content (or on the back
 * arrow if there's none) and comes back there whenever [title] changes, i.e. on every new page.
 * Coming back to a page from one of its [SettingsLinkRow]s (e.g. Back from a sub-page) focuses that
 * row again instead, so you carry on where you were.
 * Focus can't leave the page, and Back / Esc does the same as the back arrow. The scrolling column
 * follows the focus, so a focused row is never off screen.
 *
 * @param onBack what the back arrow does (closing the screen, or going up a page).
 * @param trailing optional content at the right of the top bar.
 */
@Composable
internal fun SettingsPageScaffold(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val pageFocus = remember { FocusRequester() }
    val contentFocus = remember { FocusRequester() }
    val linkRows = remember { LinkRowMemory() }
    LaunchedEffect(title) {
        linkRows.currentPage = title
        // Wait one frame, so the new page's link rows have registered themselves (this effect can
        // start before theirs have run).
        withFrameNanos { }
        // The row we left this page from, if we're coming back to it.
        val returnTo = linkRows.rowToReturnTo(title)
        if (returnTo != null && requestFocusWhenReady(listOf(returnTo))) return@LaunchedEffect
        // Down: the top-most control. (Plain "enter" looks rightwards from the top-left corner, so it
        // can pick a full-width switch row below an indented row of chips, as on Settings → General.)
        requestFocusWhenReady(listOf(contentFocus, pageFocus), direction = FocusDirection.Down)
    }
    SekundBackHandler(onBack = onBack)

    CompositionLocalProvider(LocalLinkRowMemory provides linkRows) {
        PageLayout(title = title, onBack = onBack, trailing = trailing, pageFocus = pageFocus, contentFocus = contentFocus, content = content)
    }
}

/** What [SettingsPageScaffold] draws: the top bar, and the content in a scrolling, centred column. */
@Composable
private fun PageLayout(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)?,
    pageFocus: FocusRequester,
    contentFocus: FocusRequester,
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = Sekund.theme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.colors.background)
            .sekundArrowKeys()
            .sekundFocusTrap(pageFocus),
    ) {
        SettingsTopBar(title = title, onBack = onBack, trailing = trailing)
        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    // A group of its own, so asking it for focus focuses its first control.
                    .focusRequester(contentFocus)
                    .focusGroup()
                    .widthIn(max = MaxContentWidth)
                    .fillMaxWidth()
                    .padding(start = theme.spacing * 2, end = theme.spacing * 2, bottom = theme.spacing * 2),
                verticalArrangement = Arrangement.spacedBy(theme.spacing),
                content = content,
            )
        }
    }
}

/**
 * Remembers which [SettingsLinkRow] was pressed last, and on which page, so that coming back to that
 * page can focus the same row. One per [SettingsPageScaffold].
 */
internal class LinkRowMemory {
    /** The title of the page on screen. */
    var currentPage: String? = null

    /** The page the last pressed link row was on, and that row's title. */
    private var pressedOn: String? = null
    private var pressedRow: String? = null

    /** The link rows on screen now, by title, each with the requester that focuses it. */
    private val onScreen = mutableMapOf<String, FocusRequester>()

    fun pressed(rowTitle: String) {
        pressedOn = currentPage
        pressedRow = rowTitle
    }

    fun register(rowTitle: String, requester: FocusRequester) {
        onScreen[rowTitle] = requester
    }

    fun unregister(rowTitle: String, requester: FocusRequester) {
        // Only if it's still ours: a new row with the same title may have registered meanwhile.
        if (onScreen[rowTitle] === requester) onScreen.remove(rowTitle)
    }

    /** The row to focus when [page] appears, if a link row on it was the way we left it. */
    fun rowToReturnTo(page: String): FocusRequester? {
        if (pressedOn != page) return null
        val row = pressedRow ?: return null
        return onScreen[row]
    }
}

/** The [LinkRowMemory] of the page being drawn; null outside a [SettingsPageScaffold]. */
private val LocalLinkRowMemory = staticCompositionLocalOf<LinkRowMemory?> { null }

/** A back arrow and the page title, in a line across the top of the screen. */
@Composable
internal fun SettingsTopBar(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val theme = Sekund.theme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = theme.spacing, vertical = theme.spacing / 2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(theme.spacing / 2),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.sekundFocusRing(shape = CircleShape).size(56.dp)) {
            Icon(SekundIcons.ChevronLeft, contentDescription = "Back", tint = theme.colors.onBackground, modifier = Modifier.size(32.dp))
        }
        Text(title, style = Sekund.type.headline, color = theme.colors.onBackground, modifier = Modifier.weight(1f))
        if (trailing != null) trailing()
    }
}

/**
 * A titled group of rows on one card, like a section of phone settings. Put [SettingsRow]s (or any
 * content) inside, separated by [RowDivider]s.
 *
 * @param title shown small and upper case above the card; null for none.
 * @param footer an optional muted note under the card.
 */
@Composable
internal fun SettingsGroup(
    title: String?,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Sekund.theme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(
                title.uppercase(),
                style = Sekund.type.label,
                color = colors.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.padding(start = Sekund.theme.cardPadding, top = Sekund.theme.spacing),
            )
        }
        // Not padded: each row brings its own padding, so its tap and focus area reaches the card edges.
        SekundCard(padded = false) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), content = content)
        }
        if (footer != null) {
            Text(
                footer,
                style = Sekund.type.caption,
                color = colors.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = Sekund.theme.cardPadding),
            )
        }
    }
}

/** A thin line between two rows of a [SettingsGroup]. */
@Composable
internal fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = Sekund.theme.cardPadding),
        color = Sekund.theme.colors.outline,
    )
}

/**
 * One roomy row of a [SettingsGroup]: a title, an optional muted line under it, and optional content
 * at the right (a switch, a button, a chevron...).
 *
 * @param subtitleColor the colour of the second line, e.g. the warning colour for a problem.
 * @param onClick makes the whole row tappable. Rows without one can still take D-pad focus (with no
 *   action), so a remote can scroll down to read them.
 * @param focusable false for a row that's just a note (e.g. "Nothing here yet."), so the D-pad skips it.
 * @param modifier added in front of the row's own modifiers, e.g. a `focusRequester`.
 */
@Composable
internal fun SettingsRow(
    title: String,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    focusable: Boolean = true,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val theme = Sekund.theme
    var rowModifier = modifier.fillMaxWidth().heightIn(min = MinRowHeight)
    if (onClick != null) {
        // No zoom: a full-width row would grow over its neighbours.
        rowModifier = rowModifier.sekundFocusable(onClick = onClick, shape = RowFocusShape, zoom = false)
    } else if (!focusable) {
        rowModifier = rowModifier.semantics(mergeDescendants = true) {}
    } else {
        rowModifier = rowModifier
            .sekundFocusRing(shape = RowFocusShape, zoom = false)
            .focusable()
            // Read out as one item (title + subtitle), like a clickable row.
            .semantics(mergeDescendants = true) {}
    }

    Row(
        modifier = rowModifier.padding(horizontal = theme.cardPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(theme.spacing),
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = theme.colors.onCardMuted, modifier = Modifier.size(24.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = Sekund.type.title, color = theme.colors.onCard)
            if (subtitle != null) {
                Text(subtitle, style = Sekund.type.caption, color = subtitleColor ?: theme.colors.onCardMuted)
            }
        }
        if (trailing != null) trailing()
    }
}

/**
 * A [SettingsRow] that opens another page, with a chevron on the right. When you come back from that
 * page, this row gets the focus again (see [LinkRowMemory]); [title] tells the rows of a page apart.
 */
@Composable
internal fun SettingsLinkRow(
    title: String,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val memory = LocalLinkRowMemory.current
    val requester = remember { FocusRequester() }
    if (memory != null) {
        DisposableEffect(memory, title) {
            memory.register(title, requester)
            onDispose { memory.unregister(title, requester) }
        }
    }
    val open = {
        memory?.pressed(title)
        onClick()
    }
    SettingsRow(
        title = title,
        subtitle = subtitle,
        subtitleColor = subtitleColor,
        leadingIcon = leadingIcon,
        onClick = open,
        modifier = Modifier.focusRequester(requester),
    ) {
        Icon(SekundIcons.ChevronRight, contentDescription = null, tint = Sekund.theme.colors.onCardMuted)
    }
}

/** A [SettingsRow] with an on/off switch. Tapping anywhere on the row (or OK on it) flips it. */
@Composable
internal fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onChange: (Boolean) -> Unit,
) {
    SettingsRow(title = title, subtitle = subtitle, onClick = { onChange(!checked) }) {
        SekundSwitch(checked = checked)
    }
}

/**
 * A switch in Sekund's colours: the accent colour when on.
 *
 * It only shows the state: put it in a row that flips it when pressed. That way the row is one D-pad
 * stop instead of two (the row, then the switch), and a tap on the switch reaches the row anyway.
 */
@Composable
internal fun SekundSwitch(checked: Boolean) {
    val colors = Sekund.theme.colors
    Switch(
        checked = checked,
        // null: not clickable or focusable by itself (see above).
        onCheckedChange = null,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onAccent,
            checkedTrackColor = colors.accent,
            uncheckedThumbColor = colors.onCardMuted,
            uncheckedTrackColor = colors.surfaceTint,
            uncheckedBorderColor = colors.outline,
        ),
    )
}

/** A choice chip in Sekund's colours: tinted with the accent colour when selected. */
@Composable
internal fun SekundChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = Sekund.theme.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = Sekund.type.body) },
        shape = RoundedCornerShape(50),
        modifier = Modifier.sekundFocusRing(shape = RoundedCornerShape(50)).heightIn(min = 44.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surfaceTint,
            labelColor = colors.onCard,
            selectedContainerColor = colors.accent.copy(alpha = 0.18f),
            selectedLabelColor = colors.onCard,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.outline,
            selectedBorderColor = colors.accent,
        ),
    )
}

/** The focus ring of a row: slightly rounded, inside the card's own rounded corners. */
private val RowFocusShape = RoundedCornerShape(12.dp)

/** The rounded shape of every text box in the settings screens. */
internal val fieldShape: Shape @Composable get() = RoundedCornerShape(Sekund.theme.cardRadius / 2)

/** Text box colours from the theme: accent outline when focused, card text colours otherwise. */
@Composable
internal fun sekundFieldColors(): TextFieldColors {
    val colors = Sekund.theme.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.onCard,
        unfocusedTextColor = colors.onCard,
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.outline,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.onCardMuted,
        cursorColor = colors.accent,
        focusedPlaceholderColor = colors.onCardMuted,
        unfocusedPlaceholderColor = colors.onCardMuted,
        focusedSupportingTextColor = colors.onCardMuted,
        unfocusedSupportingTextColor = colors.onCardMuted,
        errorBorderColor = colors.error,
        errorLabelColor = colors.error,
        errorSupportingTextColor = colors.error,
        errorCursorColor = colors.error,
    )
}

/** Padding around a form inside a [SettingsGroup], whose card has none of its own. */
@Composable
internal fun FormPadding(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(Sekund.theme.cardPadding)) { content() }
}

/** A row of a settings group with a title and a line of chips to pick one of [options]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipsRow(title: String, options: List<PickOption>, selected: String?, onPick: (String) -> Unit) {
    val theme = Sekund.theme
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = theme.cardPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = Sekund.type.title, color = theme.colors.onCard)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in options) {
                SekundChip(label = option.label, selected = option.id == selected, onClick = { onPick(option.id) })
            }
        }
    }
}
