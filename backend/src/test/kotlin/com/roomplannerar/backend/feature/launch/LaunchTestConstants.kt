package com.roomplannerar.backend.feature.launch

/** Публічний HTTPS-хост API в тестах (збігається з заглушкою `servers` у контракті). */
const val ASSET_BASE = "https://api.roomplannerar.invalid"

/** Test classes with the same settings share one context and one counter; only LaunchRateLimit*IT lower the limit. */
const val NO_RATE_LIMIT = "api.rate-limit.max-requests=100000"
