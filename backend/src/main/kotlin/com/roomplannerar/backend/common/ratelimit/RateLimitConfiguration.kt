package com.roomplannerar.backend.common.ratelimit

import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered

@Configuration
@EnableConfigurationProperties(RateLimitProperties::class)
class RateLimitConfiguration {
    @Bean
    fun rateLimitFilter(
        properties: RateLimitProperties,
        objectMapper: ObjectMapper,
    ): FilterRegistrationBean<RateLimitFilter> {
        val limiter = FixedWindowRateLimiter(properties.maxRequests, properties.window, properties.maxTrackedClients)
        val filter = RateLimitFilter(limiter, ClientAddressResolver(properties.trustedProxies.filter { it.isNotBlank() }), objectMapper)
        return FilterRegistrationBean(filter).apply { order = Ordered.HIGHEST_PRECEDENCE }
    }
}
