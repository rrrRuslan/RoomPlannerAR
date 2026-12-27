package com.roomplannerar.backend.common.ratelimit

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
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
        val resolver = ClientAddressResolver(properties.trustedProxies.filter { it.isNotBlank() })
        val filter = RateLimitFilter(limiter, assetsLimiter, resolver, objectMapper)
        return FilterRegistrationBean(filter).apply { order = Ordered.HIGHEST_PRECEDENCE }
    }
}
