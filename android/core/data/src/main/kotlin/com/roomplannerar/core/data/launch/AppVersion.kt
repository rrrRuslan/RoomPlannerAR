package com.roomplannerar.core.data.launch

/** Version `major.minor.patch` (design.md, section 3). Build/pre-release suffixes after `-` or `+` are ignored. */
data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int =
        compareValuesBy(this, other, AppVersion::major, AppVersion::minor, AppVersion::patch)

    /** Normalized text used for the stored "Later" mark. */
    fun normalized(): String = "$major.$minor.$patch"

    companion object {
        private val pattern = Regex("^[0-9]{1,9}(\\.[0-9]{1,9}){0,2}$")

        /** Null for an invalid value (empty, `abc`, `v2.1.0`, ` 2.1.0`, `2..1`, four components). */
        @Suppress("ReturnCount")
        fun parse(value: String?): AppVersion? {
            if (value == null) return null
            val core = value.substringBefore('-').substringBefore('+')
            if (!pattern.matches(core)) return null
            val parts = core.split('.').map { it.toInt() }
            return AppVersion(parts[0], parts.getOrElse(1) { 0 }, parts.getOrElse(2) { 0 })
        }
    }
}
