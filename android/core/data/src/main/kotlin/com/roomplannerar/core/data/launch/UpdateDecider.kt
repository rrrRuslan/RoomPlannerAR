package com.roomplannerar.core.data.launch

sealed interface UpdateDecision {
    data object None : UpdateDecision

    /** Installed version is below the minimum (fresh or cached configuration). */
    data object Forced : UpdateDecision

    data class Soft(
        val recommended: AppVersion,
    ) : UpdateDecision
}

/** Version rules of design.md, section 3 ("Рішення"). */
object UpdateDecider {
    /**
     * @param policy the client's record, null when the part or the record is missing or unreadable
     * @param configFresh `clientConfig` was received or confirmed in this session
     * @param duringLaunch the soft dialog exists only at a cold start, never mid-session
     */
    fun decide(
        policy: ClientPolicy?,
        installed: AppVersion?,
        configFresh: Boolean,
        duringLaunch: Boolean,
        later: LaterRecord?,
        nowMillis: Long,
    ): UpdateDecision {
        if (policy == null || installed == null) return UpdateDecision.None
        val minimum = policy.minVersion
        val recommended = policy.recommendedVersion
        return when {
            minimum != null && installed < minimum -> UpdateDecision.Forced

            recommended != null && installed < recommended && configFresh && duringLaunch &&
                !LaterRule.isPostponed(later, recommended, nowMillis) -> UpdateDecision.Soft(recommended)

            else -> UpdateDecision.None
        }
    }
}
