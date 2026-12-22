package com.roomplannerar.core.data.launch

/** Store links of the native Android client (design.md, section 3, "Посилання на магазин"). */
object StoreLinks {
    const val APPLICATION_ID = "com.roomplannerar.native"
    const val MARKET = "market://details?id=$APPLICATION_ID"
    const val WEB = "https://play.google.com/store/apps/details?id=$APPLICATION_ID"

    /**
     * Links to try, in order: the link from the configuration when it equals an allowed form exactly (no
     * normalisation, extra parameters or fragments), then the default pages. The configured link is untrusted data.
     */
    fun candidates(configured: String?): List<String> {
        val allowed = configured?.takeIf { it == MARKET || it == WEB }
        return listOfNotNull(allowed, MARKET, WEB).distinct()
    }
}
