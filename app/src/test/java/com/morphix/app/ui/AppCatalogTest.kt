package com.morphix.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AppCatalogTest {

    @Test
    fun listsOnlyInstalledAppsWithoutDuplicates() {
        val installed = setOf("com.whatsapp", "com.example.chosen", "com.example.seen")
        val list = AppCatalog.selectPackages(
            chosen = setOf("com.example.chosen", "com.whatsapp", "com.example.removed"),
            seen = listOf("com.example.seen", "com.whatsapp"),
            isInstalled = installed::contains
        )
        assertEquals(listOf("com.whatsapp", "com.example.chosen", "com.example.seen"), list)
    }

    @Test
    fun recentAppsOnlyFillTheRemainingRoomButChosenAppsAlwaysShow() {
        val chosen = (1..9).map { "chosen.$it" }.toSet()
        val list = AppCatalog.selectPackages(
            chosen = chosen,
            seen = listOf("seen.app"),
            isInstalled = { it.startsWith("chosen.") || it == "seen.app" }
        )
        assertEquals(9, list.size)
        assertFalse("seen.app" in list)
    }
}
