package uk.dnpk.sekund.accounts

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import uk.dnpk.sekund.runtime.auth.AuthCodeSignIns
import uk.dnpk.sekund.runtime.auth.AuthRegistry
import uk.dnpk.sekund.runtime.auth.ConnectedAccount
import uk.dnpk.sekund.runtime.relay.ServerSignIns
import uk.dnpk.sekund.runtime.services.AlertCenter
import uk.dnpk.sekund.sdk.auth.AuthState
import uk.dnpk.sekund.settings.RowDivider
import uk.dnpk.sekund.settings.SettingsGroup
import uk.dnpk.sekund.settings.SettingsLinkRow
import uk.dnpk.sekund.settings.SettingsPageScaffold
import uk.dnpk.sekund.settings.SettingsRow
import uk.dnpk.sekund.ui.components.MessageCard
import uk.dnpk.sekund.ui.components.MessageKind
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.SekundButtonStyle
import uk.dnpk.sekund.ui.icons.SekundIcons
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * Lists connected accounts (with their state) and the providers they can be added from.
 * Opened from the long-press menu.
 *
 * Tapping a provider (or "Reconnect" on an account that needs it) swaps the list for a [ConnectForm];
 * the back arrow then returns to the list, and from the list closes the screen.
 *
 * @param problems broken auth provider files, so a typo in a user's `*.auth.json` is visible somewhere.
 * @param deviceId this device's id, put in the QR code a companion scans to finish a browser sign-in.
 */
@Composable
fun AccountsScreen(
    auth: AuthRegistry,
    alerts: AlertCenter,
    serverSignIns: ServerSignIns,
    authCodes: AuthCodeSignIns,
    deviceId: String,
    problems: List<String>,
    onClose: () -> Unit,
) {
    val accounts by auth.accounts.collectAsState()
    val providers by auth.providers.collectAsState()
    // Which form is open: null = the list. `reconnect` is set when fixing an existing account.
    var connecting by remember { mutableStateOf<ConnectTarget?>(null) }
    val scope = rememberCoroutineScope()

    val target = connecting
    val targetProvider = if (target == null) null else providers[target.providerId]

    if (target != null && targetProvider != null) {
        val reconnect = target.reconnect
        val title = if (reconnect == null) "Connect ${targetProvider.name}" else "Reconnect ${reconnect.label}"
        SettingsPageScaffold(title = title, onBack = { connecting = null }) {
            ConnectForm(
                auth = auth,
                alerts = alerts,
                serverSignIns = serverSignIns,
                authCodes = authCodes,
                deviceId = deviceId,
                definition = targetProvider,
                reconnect = reconnect,
                onDone = { connecting = null },
            )
        }
        return
    }

    SettingsPageScaffold(title = "Accounts", onBack = onClose) {
        for (problem in problems) {
            MessageCard(title = "Account provider problem", message = problem, kind = MessageKind.Warning)
        }

        SettingsGroup(title = "Connected") {
            if (accounts.isEmpty()) {
                SettingsRow(title = "No accounts connected yet.", subtitle = "Add one below.")
            }
            for ((index, account) in accounts.withIndex()) {
                if (index > 0) RowDivider()
                AccountRow(
                    auth = auth,
                    account = account,
                    providerName = providers[account.provider]?.name ?: account.provider,
                    onReconnect = { connecting = ConnectTarget(account.provider, account) },
                    onRemove = { scope.launch { auth.remove(account.id) } },
                )
            }
        }

        SettingsGroup(title = "Add an account") {
            for ((index, definition) in providers.values.withIndex()) {
                if (index > 0) RowDivider()
                SettingsLinkRow(
                    title = definition.name,
                    leadingIcon = SekundIcons.Account,
                    onClick = { connecting = ConnectTarget(definition.id, null) },
                )
            }
        }
    }
}

/** What the connect form is for: a new account of [providerId], or reconnecting [reconnect]. */
private data class ConnectTarget(val providerId: String, val reconnect: ConnectedAccount?)

@Composable
private fun AccountRow(
    auth: AuthRegistry,
    account: ConnectedAccount,
    providerName: String,
    onReconnect: () -> Unit,
    onRemove: () -> Unit,
) {
    val state by remember(account.id) { auth.state(account.id) }.collectAsState(AuthState.Valid)
    val colors = Sekund.theme.colors

    SettingsRow(
        title = account.label,
        subtitle = "$providerName · ${describe(state)}",
        subtitleColor = if (state is AuthState.NeedsReauth) colors.error else null,
        leadingIcon = SekundIcons.Account,
    ) {
        Row {
            if (state is AuthState.NeedsReauth) {
                SekundButton(text = "Reconnect", onClick = onReconnect, style = SekundButtonStyle.Tonal)
            }
            SekundButton(text = "Remove", onClick = onRemove, style = SekundButtonStyle.Text)
        }
    }
}

private fun describe(state: AuthState): String = when (state) {
    AuthState.Valid -> "Connected"
    AuthState.Refreshing -> "Refreshing…"
    is AuthState.NeedsReauth -> state.reason
    AuthState.NotFound -> "Missing"
}
