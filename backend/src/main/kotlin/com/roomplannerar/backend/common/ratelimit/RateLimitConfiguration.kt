package com.roomplannerar.backend.common.ratelimit

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.web.ServerProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered

@Configuration
@EnableConfigurationProperties(RateLimitProperties::class)
class RateLimitConfiguration {
    private val logger = LoggerFactory.getLogger(RateLimitConfiguration::class.java)

    @Bean
    fun rateLimitFilter(
        properties: RateLimitProperties,
        objectMapper: ObjectMapper,
    ): FilterRegistrationBean<RateLimitFilter> {
        if (properties.trustedProxies.none { it.isNotBlank() }) {
            logger.warn(
                "TRUSTED_PROXIES is empty: X-Forwarded-For is ignored. Behind a load balancer or reverse proxy " +
                    "all clients share one rate limit; set TRUSTED_PROXIES.",
            )
        }
        val limiter = FixedWindowRateLimiter(properties.maxRequests, properties.window, properties.maxTrackedClients)
        val assetsLimiter = FixedWindowRateLimiter(properties.assetsMaxRequests, properties.window, properties.maxTrackedClients)
        val resolver = resolver(properties)
        val filter = RateLimitFilter(limiter, assetsLimiter, resolver, objectMapper)
        return FilterRegistrationBean(filter).apply { order = Ordered.HIGHEST_PRECEDENCE }
    }

    @Bean
    fun downloadConcurrencyLimiter(
        properties: RateLimitProperties,
        server: ServerProperties,
    ): ConcurrencyLimiter {
        val threads = server.tomcat.threads.max
        check(properties.assetsMaxConcurrent * MIN_THREADS_PER_DOWNLOAD <= threads) {
            "api.rate-limit.assets-max-concurrent must be at most half of server.tomcat.threads.max ($threads)"
        }
        return ConcurrencyLimiter(properties.assetsMaxConcurrentPerClient, properties.assetsMaxConcurrent)
    }

    @Bean
    fun downloadConcurrencyFilter(
        properties: RateLimitProperties,
        limiter: ConcurrencyLimiter,
        objectMapper: ObjectMapper,
    ): FilterRegistrationBean<DownloadConcurrencyFilter> {
        val filter = DownloadConcurrencyFilter(limiter, resolver(properties), objectMapper)
        // Після ліміту частоти.
        return FilterRegistrationBean(filter).apply { order = Ordered.HIGHEST_PRECEDENCE + 2 }
    }

    private fun resolver(properties: RateLimitProperties) = ClientAddressResolver(properties.trustedProxies.filter { it.isNotBlank() })

    private companion object {
        /** Половина потоків завжди лишається решті API й health. */
        const val MIN_THREADS_PER_DOWNLOAD = 2
    }
}
