package com.roomplannerar.core.data.launch

import org.junit.Assert.assertEquals
import org.junit.Test

class StoreLinksTest {
    private val defaults = listOf(StoreLinks.MARKET, StoreLinks.WEB)

    @Test
    fun appLaunch_updateActionOpensTheStorePage_allowedStoreLinkFormsOnAndroid() {
        assertEquals(listOf(StoreLinks.WEB, StoreLinks.MARKET), StoreLinks.candidates(StoreLinks.WEB))
        assertEquals(defaults, StoreLinks.candidates(StoreLinks.MARKET))
    }

    @Test
    fun appLaunch_updateActionOpensTheStorePage_disallowedStoreLinkIsReplaced() {
        assertEquals(defaults, StoreLinks.candidates("https://evil.example/store"))
        assertEquals(defaults, StoreLinks.candidates(StoreLinks.WEB + "&referrer=x"))
        assertEquals(defaults, StoreLinks.candidates(StoreLinks.WEB + "#frag"))
        assertEquals(defaults, StoreLinks.candidates(null))
    }

    @Test
    fun appLaunch_updateActionOpensTheStorePage_storeLinkToAnotherAppIsReplaced() {
        val other = "https://play.google.com/store/apps/details?id=com.other.app"
        assertEquals(defaults, StoreLinks.candidates(other))
        assertEquals(defaults, StoreLinks.candidates("market://details?id=com.other.app"))
    }
}
