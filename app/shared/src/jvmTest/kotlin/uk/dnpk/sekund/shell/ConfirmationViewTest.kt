package uk.dnpk.sekund.shell

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.CompletableDeferred
import uk.dnpk.sekund.runtime.services.PendingConfirmation
import uk.dnpk.sekund.ui.theme.SekundTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/** The Allow/Deny card shown for a sekund:// import or a companion's definitions.installFromUrl. */
@OptIn(ExperimentalTestApi::class)
class ConfirmationViewTest {
    private val answer = CompletableDeferred<Boolean>()
    private val confirmation = PendingConfirmation(
        id = "q1",
        title = "Install widget 'Bin day'?",
        details = listOf("From: example.com", "Contacts: bins.example.com"),
        allowLabel = "Install",
        expiresAt = Clock.System.now() + 2.minutes,
        answer = answer,
    )

    @Test
    fun showsTheSummaryAndAllowAnswersYes() = runComposeUiTest {
        setContent { SekundTheme { ConfirmationView(confirmation) } }

        onNodeWithText("Install widget 'Bin day'?").assertExists()
        onNodeWithText("Contacts: bins.example.com").assertExists()
        onNodeWithText("Denied automatically in 1:", substring = true).assertExists()
        onNodeWithText("Install").performClick()

        assertTrue(answer.isCompleted)
        assertTrue(answer.getCompleted())
    }

    @Test
    fun denyHasTheFocusAndAnswersNo() = runComposeUiTest {
        setContent { SekundTheme { ConfirmationView(confirmation) } }

        waitForIdle()
        onNodeWithText("Deny").assertIsFocused()
        onNodeWithText("Deny").performClick()

        assertFalse(answer.getCompleted())
        assertEquals(true, answer.isCompleted)
    }
}
