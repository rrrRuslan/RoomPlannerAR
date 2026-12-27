package com.roomplannerar.backend.common.ratelimit

import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.common.error.ProblemCodes
import com.roomplannerar.backend.common.error.Problems
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.filter.OncePerRequestFilter

/**
 * Ліміт частоти за адресою клієнта для публічного API (`/api/v1/`): понад ліміт — 429 `rate_limited`
 * з `Retry-After` (контракт, відповідь `TooManyRequests`). Адреси в логи не пишуться.
 *
 * Лічильники незалежні: запит під `/api/v1/assets/` рахує лише [assetsLimiter], решту `/api/v1/` — лише [limiter].
 * Кожен памʼятає до `max-tracked-clients` адрес, тож памʼяті потрібно вдвічі більше, ніж на один.
 */
class RateLimitFilter(
    private val limiter: FixedWindowRateLimiter,
    private val assetsLimiter: FixedWindowRateLimiter,
    private val resolver: ClientAddressResolver,
    private val objectMapper: ObjectMapper,
) : OncePerRequestFilter() {
    // servletPath, а не requestURI: контейнер уже розкодував його й прибрав `;параметри`, тож `/%61pi/…` ліміту не обходить.
    // Сам `/api/v1` теж рахується: так нормалізується `/api/v1/assets/..`, а Spring віддає такий запит у `getAsset`.
    override fun shouldNotFilter(request: HttpServletRequest): Boolean = !"${request.servletPath}/".startsWith(API_PREFIX)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val key = resolver.resolveKey(request.remoteAddr, request.getHeaders(FORWARDED_FOR).toList())
        // Той самий нормалізований servletPath: `assets/../catalog` сюди приходить уже як `catalog`.
        val bucket = if (request.servletPath.startsWith(ASSETS_PREFIX)) assetsLimiter else limiter
        val decision = bucket.tryAcquire(key)
        if (decision.allowed) {
            filterChain.doFilter(request, response)
            return
        }
        if (decision.firstRejection) {
            val scope = if (bucket === assetsLimiter) ASSETS_PREFIX else API_PREFIX
            logger.info("Rate limit exceeded for $scope (first rejection in the window)")
        }
        val seconds = decision.retryAfterSeconds
        val body =
            Problems.detail(
                HttpStatus.TOO_MANY_REQUESTS,
                ProblemCodes.RATE_LIMITED,
                "Request rate limit exceeded. Retry after $seconds seconds.",
            )
        response.status = HttpStatus.TOO_MANY_REQUESTS.value()
        response.setHeader(HttpHeaders.RETRY_AFTER, seconds.toString())
        response.setHeader(Problems.HEADER_NOSNIFF, Problems.NOSNIFF)
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        response.outputStream.write(objectMapper.writeValueAsBytes(body))
    }

    private companion object {
        const val API_PREFIX = "/api/v1/"
        const val ASSETS_PREFIX = "/api/v1/assets/"
        const val FORWARDED_FOR = "X-Forwarded-For"
    }
}
