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
 */
class RateLimitFilter(
    private val limiter: FixedWindowRateLimiter,
    private val resolver: ClientAddressResolver,
    private val objectMapper: ObjectMapper,
) : OncePerRequestFilter() {
    // servletPath, а не requestURI: контейнер уже розкодував його й прибрав `;параметри`, тож `/%61pi/…` ліміту не обходить.
    override fun shouldNotFilter(request: HttpServletRequest): Boolean = !request.servletPath.startsWith(API_PREFIX)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val key = resolver.resolveKey(request.remoteAddr, request.getHeaders(FORWARDED_FOR).toList())
        val decision = limiter.tryAcquire(key)
        if (decision.allowed) {
            filterChain.doFilter(request, response)
            return
        }
        if (decision.firstRejection) logger.info("Rate limit exceeded for $API_PREFIX (first rejection in the window)")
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
        const val FORWARDED_FOR = "X-Forwarded-For"
    }
}
