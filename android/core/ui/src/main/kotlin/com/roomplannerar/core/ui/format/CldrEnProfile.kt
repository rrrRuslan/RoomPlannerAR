package com.roomplannerar.core.ui.format

// CLDR 42, frozen (decision of the tech lead, 2026-12-23): neither the list of regions nor the look depends on the
// ICU version of the device. The same data as flutter_app/lib/core/formats/cldr_en_data.dart, which is generated
// by flutter_app/tool/GenerateEnFormats.java; change both together.

/** What differs between the `en-<region>` locales; the names of days and months are English everywhere. */
internal class CldrEnProfile(
    val date: String,
    val time24: String,
    val time12: String,
    val am: String,
    val pm: String,
    val decimalSeparator: Char,
    val groupingSeparator: Char,
    val numberPattern: String,
    /** The date (`{1}`) joined with the time (`{0}`); the same in every English profile. */
    val dateTimeJoin: String = "{1} 'at' {0}",
)

private val profiles =
    listOf(
        CldrEnProfile("EEEE, d MMMM y", "HH:mm", "h:mm\u202Fa", "am", "pm", '.', ',', "#,##0.###"),
        CldrEnProfile("EEEE, d MMMM y", "HH:mm", "h:mm\u202Fa", "AM", "PM", '.', ',', "#,##0.###"),
        CldrEnProfile("EEEE, MMMM d, y", "HH:mm", "h:mm\u202Fa", "AM", "PM", '.', ',', "#,##0.###"),
        CldrEnProfile("EEEE, d MMMM y", "HH:mm", "h:mm\u202Fa", "am", "pm", ',', '.', "#,##0.###"),
        CldrEnProfile("EEEE, dd MMMM y", "HH:mm", "h:mm\u202Fa", "am", "pm", '.', ',', "#,##0.###"),
        CldrEnProfile("EEEE, MMMM d, y", "HH:mm", "h:mm\u202Fa", "a.m.", "p.m.", '.', ',', "#,##0.###"),
        CldrEnProfile("EEEE, d MMMM y", "HH:mm", "h:mm\u202Fa", "am", "pm", '.', '\u2019', "#,##0.###"),
        CldrEnProfile("EEEE, d MMMM y", "HH.mm", "h.mm\u202Fa", "am", "pm", ',', '.', "#,##0.###"),
        CldrEnProfile("EEEE, d MMMM y", "H.mm", "h.mm\u202Fa", "am", "pm", ',', '\u00A0', "#,##0.###"),
        CldrEnProfile("EEEE d MMMM y", "HH:mm", "h:mm\u202Fa", "a.m.", "p.m.", '.', ',', "#,##0.###"),
        CldrEnProfile("EEEE, d MMMM y", "H:mm", "h:mm\u202Fa", "am", "pm", '.', ',', "#,##0.###"),
        CldrEnProfile("EEEE, d MMMM, y", "HH:mm", "h:mm\u202Fa", "am", "pm", '.', ',', "#,##,##0.###"),
        CldrEnProfile("EEEE d MMMM y", "HH:mm", "h:mm\u202Fa", "am", "pm", '.', ',', "#,##0.###"),
        CldrEnProfile("EEEE, d MMMM y", "HH:mm", "h:mm\u202Fa", "am", "pm", ',', '\u00A0', "#,##0.###"),
        CldrEnProfile("EEEE, dd MMMM y", "HH:mm", "h:mm\u202Fa", "am", "pm", ',', '\u00A0', "#,##0.###"),
    )

/** The regions of each profile, in the order of [profiles]. */
private val profileRegions =
    listOf(
        "001 150 AG AI AU BB BM BS CC CK CM CX CY DG DM ER FJ FK FM GB GD GG GH GI GM GY HK IM IO " +
            "JE JM KE KI KN KY LC LR LS MG MO MS MT MU MW MY NA NF NG NR NU NZ PG PK PN PW RW SB SC SD " +
            "SG SH SL SS SX SZ TC TK TO TT TV TZ UG VC VG VU WS ZM",
        "AE",
        "AS BI GU MH MP PH PR UM US VI",
        "AT BE DE NL SI",
        "BW BZ ZW",
        "CA",
        "CH",
        "DK",
        "FI",
        "IE",
        "IL",
        "IN",
        "MV",
        "SE",
        "ZA",
    )

internal val cldrEnRegions: Map<String, CldrEnProfile> =
    profileRegions
        .flatMapIndexed { index, regions -> regions.split(' ').map { it to profiles[index] } }
        .toMap()
