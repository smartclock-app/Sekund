package uk.dnpk.sekund.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import uk.dnpk.sekund.protocol.api.CompanionLinks
import uk.dnpk.sekund.protocol.auth.AuthMethodDefinition
import uk.dnpk.sekund.protocol.auth.AuthProviderDefinition
import uk.dnpk.sekund.protocol.auth.ClientMode
import uk.dnpk.sekund.runtime.auth.AuthCodeRequest
import uk.dnpk.sekund.runtime.auth.AuthCodeSignIns
import uk.dnpk.sekund.runtime.auth.AuthCodeStatus
import uk.dnpk.sekund.runtime.auth.AuthRegistry
import uk.dnpk.sekund.runtime.auth.ConnectedAccount
import uk.dnpk.sekund.runtime.auth.DeviceSignIn
import uk.dnpk.sekund.runtime.auth.DeviceSignInStatus
import uk.dnpk.sekund.runtime.relay.ServerSignIn
import uk.dnpk.sekund.runtime.relay.ServerSignInStatus
import uk.dnpk.sekund.runtime.relay.ServerSignIns
import uk.dnpk.sekund.runtime.services.AlertCenter
import uk.dnpk.sekund.settings.SekundChip
import uk.dnpk.sekund.settings.fieldShape
import uk.dnpk.sekund.settings.sekundFieldColors
import uk.dnpk.sekund.ui.components.sekundTextField
import uk.dnpk.sekund.ui.components.QrCode
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.SekundButtonStyle
import uk.dnpk.sekund.ui.components.SekundCard
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * Connects (or reconnects) one account of [definition].
 *
 * Shows the provider's extra fields (e.g. server address), then what its sign-in method needs:
 * - API key / token: a box to paste it in,
 * - device code: the user's own client id/secret if the provider needs them, then the code to enter,
 * - browser sign-in: a link (and QR code) from the Sekund server when it can sign in to the provider;
 *   and/or, when the provider has a companion client, a QR code the companion app scans to do the
 *   browser part on the phone; otherwise a note that it's done from the companion app.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectForm(
    auth: AuthRegistry,
    alerts: AlertCenter,
    serverSignIns: ServerSignIns,
    authCodes: AuthCodeSignIns,
    deviceId: String,
    definition: AuthProviderDefinition,
    reconnect: ConnectedAccount?,
    onDone: () -> Unit,
) {
    val colors = Sekund.theme.colors
    val scope = rememberCoroutineScope()
    var methodIndex by remember { mutableStateOf(reconnect?.methodIndex ?: 0) }
    // Field values typed so far, keyed by field key. Pre-filled when reconnecting.
    val fieldValues = remember { startingFields(reconnect) }
    var secret by remember { mutableStateOf("") }
    var clientId by remember { mutableStateOf("") }
    var clientSecret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var deviceSignIn by remember { mutableStateOf<DeviceSignIn?>(null) }
    var serverSignIn by remember { mutableStateOf<ServerSignIn?>(null) }
    var companionSignIn by remember { mutableStateOf<AuthCodeRequest?>(null) }
    val serverProviders by serverSignIns.providers.collectAsState()

    // Leaving the form cancels a device sign-in that's still waiting.
    DisposableEffect(Unit) {
        onDispose { deviceSignIn?.cancel() }
    }

    /** Runs [action], showing its error message instead of crashing. */
    fun attempt(action: suspend () -> Unit) {
        scope.launch {
            busy = true
            error = null
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "Something went wrong"
            } finally {
                busy = false
            }
        }
    }

    // The title ("Connect …") is in the screen's top bar, and its back arrow leaves the form.
    // With more than one way to sign in, the choice comes first, above the card.
    if (definition.methods.size > 1) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((index, method) in definition.methods.withIndex()) {
                SekundChip(label = methodName(method), selected = index == methodIndex, onClick = { methodIndex = index })
            }
        }
    }

    SekundCard {
        Column(verticalArrangement = Arrangement.spacedBy(Sekund.theme.spacing)) {
            for (field in definition.fields) {
                OutlinedTextField(
                    value = fieldValues[field.key] ?: "",
                    onValueChange = { value -> fieldValues[field.key] = value },
                    label = { Text(field.label) },
                    placeholder = { Text(field.placeholder ?: "") },
                    singleLine = true,
                    shape = fieldShape,
                    colors = sekundFieldColors(),
                    modifier = Modifier.sekundTextField().fillMaxWidth(),
                )
            }

            val method = definition.methods[methodIndex]
            when (method) {
                is AuthMethodDefinition.ApiKey, is AuthMethodDefinition.Bearer, is AuthMethodDefinition.Custom -> {
                    val help = keyHelp(method)
                    if (help != null) Text(help, style = Sekund.type.body, color = colors.onCardMuted)
                    OutlinedTextField(
                        value = secret,
                        onValueChange = { value -> secret = value },
                        label = { Text(methodName(method)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = fieldShape,
                        colors = sekundFieldColors(),
                        modifier = Modifier.sekundTextField().fillMaxWidth(),
                    )
                    SekundButton(text = "Connect", enabled = !busy && secret.isNotBlank(), onClick = {
                        attempt {
                            auth.connectWithKey(definition.id, methodIndex, fieldValues.toMap(), secret, reconnect?.id)
                            onDone()
                        }
                    })
                }

                is AuthMethodDefinition.OAuthDeviceCode -> {
                    val current = deviceSignIn
                    if (current == null) {
                        if (method.client.mode != ClientMode.Fixed) {
                            Text(
                                "Create an app in your ${definition.name} developer settings and enter its details.",
                                style = Sekund.type.body,
                                color = colors.onCardMuted,
                            )
                            OutlinedTextField(
                                value = clientId,
                                onValueChange = { value -> clientId = value },
                                label = { Text("Client ID") },
                                singleLine = true,
                                shape = fieldShape,
                                colors = sekundFieldColors(),
                                modifier = Modifier.sekundTextField().fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = clientSecret,
                                onValueChange = { value -> clientSecret = value },
                                label = { Text("Client secret") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                shape = fieldShape,
                                colors = sekundFieldColors(),
                                modifier = Modifier.sekundTextField().fillMaxWidth(),
                            )
                        }
                        SekundButton(text = "Get a sign-in code", enabled = !busy, onClick = {
                            attempt {
                                deviceSignIn = DeviceSignIn.start(
                                    registry = auth,
                                    alerts = alerts,
                                    providerId = definition.id,
                                    methodIndex = methodIndex,
                                    fields = fieldValues.toMap(),
                                    clientId = clientId.ifBlank { null },
                                    clientSecret = clientSecret.ifBlank { null },
                                    reconnect = reconnect?.id,
                                )
                            }
                        })
                    } else {
                        DeviceCodeStatus(current, onDone = onDone)
                    }
                }

                is AuthMethodDefinition.OAuthAuthorizationCode -> {
                    val throughServer = serverSignIn
                    val throughCompanion = companionSignIn
                    // serverProviders is read so this updates when the server connects or goes away.
                    val serverCanDoIt = definition.id in serverProviders && serverSignIns.canSignIn(definition.id, methodIndex)
                    val companionCanDoIt = method.companion != null
                    if (throughServer != null) {
                        ServerSignInProgress(throughServer, onDone = onDone)
                    } else if (throughCompanion != null) {
                        CompanionSignInProgress(throughCompanion, deviceId, onDone = onDone)
                    } else if (serverCanDoIt || companionCanDoIt) {
                        if (serverCanDoIt) {
                            Text("Sign in on your phone, through your Sekund server.", style = Sekund.type.body, color = colors.onCard)
                            SekundButton(text = "Get a sign-in link", enabled = !busy, onClick = {
                                attempt { serverSignIn = serverSignIns.start(definition.id, methodIndex, fieldValues.toMap(), reconnect?.id) }
                            })
                        }
                        if (companionCanDoIt) {
                            Text("Sign in on your phone, with the Sekund companion app.", style = Sekund.type.body, color = colors.onCard)
                            SekundButton(
                                text = "Show a code for the companion app",
                                // The server's link is the simpler way, so it gets the main button.
                                style = if (serverCanDoIt) SekundButtonStyle.Tonal else SekundButtonStyle.Primary,
                                enabled = !busy,
                                onClick = {
                                    attempt { companionSignIn = authCodes.startForCompanion(definition.id, methodIndex, fieldValues.toMap(), reconnect?.id) }
                                },
                            )
                        }
                    } else {
                        Text(
                            "${definition.name} needs a web browser to sign in. Connect it from the Sekund companion app on your phone.",
                            style = Sekund.type.body,
                            color = colors.onCard,
                        )
                    }
                }
            }

            val shownError = error
            if (shownError != null) Text(shownError, style = Sekund.type.body, color = colors.error)
        }
    }
}

/** The code to type in and where, until the sign-in finishes. */
@Composable
private fun DeviceCodeStatus(signIn: DeviceSignIn, onDone: () -> Unit) {
    val status by signIn.status.collectAsState()
    val colors = Sekund.theme.colors
    when (val current = status) {
        is DeviceSignInStatus.Waiting -> {
            Text("On your phone or computer, go to", style = Sekund.type.body, color = colors.onCardMuted)
            Text(current.verificationUrl, style = Sekund.type.title, color = colors.accent)
            Text("and enter", style = Sekund.type.body, color = colors.onCardMuted)
            Text(current.userCode, style = Sekund.type.display, color = colors.onCard)
        }
        is DeviceSignInStatus.Connected -> {
            Text("Connected ${current.account.label}.", style = Sekund.type.body, color = colors.onCard)
            SekundButton(text = "Done", onClick = onDone)
        }
        is DeviceSignInStatus.Failed -> Text(current.reason, style = Sekund.type.body, color = colors.error)
    }
}

/** The link to open until the sign-in through the server finishes (it's also shown as a QR code in the alerts). */
@Composable
private fun ServerSignInProgress(signIn: ServerSignIn, onDone: () -> Unit) {
    val status by signIn.status.collectAsState()
    val colors = Sekund.theme.colors
    when (val current = status) {
        is ServerSignInStatus.Waiting -> {
            Text("On your phone or computer, open", style = Sekund.type.body, color = colors.onCardMuted)
            Text(current.url, style = Sekund.type.title, color = colors.accent)
        }
        is ServerSignInStatus.Connected -> {
            Text("Connected ${current.account.label}.", style = Sekund.type.body, color = colors.onCard)
            SekundButton(text = "Done", onClick = onDone)
        }
        is ServerSignInStatus.Failed -> Text(current.reason, style = Sekund.type.body, color = colors.error)
    }
}

/** The QR code for the companion app, until it finishes the sign-in on the phone. */
@Composable
private fun CompanionSignInProgress(request: AuthCodeRequest, deviceId: String, onDone: () -> Unit) {
    val status by request.status.collectAsState()
    val colors = Sekund.theme.colors
    when (val current = status) {
        AuthCodeStatus.Waiting -> {
            Text("Scan this with your phone's camera or the Sekund companion app.", style = Sekund.type.body, color = colors.onCardMuted)
            QrCode(CompanionLinks.auth(deviceId, request.flowId), size = 200.dp)
        }
        is AuthCodeStatus.Connected -> {
            Text("Connected ${current.account.label}.", style = Sekund.type.body, color = colors.onCard)
            SekundButton(text = "Done", onClick = onDone)
        }
        is AuthCodeStatus.Failed -> Text(current.reason, style = Sekund.type.body, color = colors.error)
    }
}

/** The fields typed into the form, starting with the account's current values when reconnecting. */
private fun startingFields(reconnect: ConnectedAccount?): SnapshotStateMap<String, String> {
    val values = mutableStateMapOf<String, String>()
    if (reconnect != null) values.putAll(reconnect.fields)
    return values
}

private fun keyHelp(method: AuthMethodDefinition): String? = when (method) {
    is AuthMethodDefinition.ApiKey -> method.help
    is AuthMethodDefinition.Bearer -> method.help
    is AuthMethodDefinition.Custom -> method.help
    else -> null
}

private fun methodName(method: AuthMethodDefinition): String = when (method) {
    is AuthMethodDefinition.ApiKey -> method.label
    is AuthMethodDefinition.Bearer -> method.label
    is AuthMethodDefinition.OAuthDeviceCode -> "Sign in with a code"
    is AuthMethodDefinition.OAuthAuthorizationCode -> "Sign in with a browser"
    is AuthMethodDefinition.Custom -> method.label
}
