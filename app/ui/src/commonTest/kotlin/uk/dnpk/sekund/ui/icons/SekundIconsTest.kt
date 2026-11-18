package uk.dnpk.sekund.ui.icons

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SekundIconsTest {
    @Test
    fun looksUpIconsByMaterialSymbolsName() {
        assertNotNull(SekundIcons.resourceFor("rainy"))
        assertNotNull(SekundIcons.resourceFor("skip_next"))
    }

    @Test
    fun ignoresCaseAndSurroundingSpaces() {
        assertEquals(SekundIcons.resourceFor("rainy"), SekundIcons.resourceFor("  Rainy "))
    }

    @Test
    fun unknownNamesGiveNull() {
        assertNull(SekundIcons.resourceFor("not_an_icon"))
        assertNull(SekundIcons.resourceFor(""))
    }

    @Test
    fun everyNameHasItsOwnIcon() {
        // Catches copy-paste slips in the name table, e.g. two names pointing at one file.
        val resources = SekundIcons.names.map { SekundIcons.resourceFor(it) }
        assertEquals(SekundIcons.names.size, resources.toSet().size)
    }
}
