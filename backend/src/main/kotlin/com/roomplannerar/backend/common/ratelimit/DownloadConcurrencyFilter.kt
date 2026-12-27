package com.roomplannerar.backend.common.ratelimit

import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.common.error.ProblemCodes
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.web.filter.OncePerRequestFilter

/**
 * Обмежує одночасні запити до файлів (`/api/v1/assets/`): тіло пишеться синхронно в потоці Tomcat, тож клієнти,
 * які повільно читають, без межі зайняли б усі потоки разом з рештою API і health. Понад межу клієнта — 429
 * `rate_limited`, понад спільну — 503 `service_unavailable`, обидві з `Retry-After`.
 */
class DownloadConcurrencyFilter(
    private val limiter: ConcurrencyLimiter,
    private val resolver: ClientAddressResolver,
    private val objectMapper: ObjectMapper,
) : OncePerRequestFilter() {
    override fun shouldNotFilter(request: HttpServletRequest): Boolean = !request.servletPath.startsWith(ASSETS_PREFIX)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val key = resolver.resolveKey(request.remoteAddr, request.getHeaders(FORWARDED_FOR).toList())
        when (limiter.tryAcquire(key)) {
            ConcurrencyLimiter.Outcome.ACQUIRED ->
                try {
                    filterChain.doFilter(request, response)
                } finally {
                    limiter.release(key)
                }

            ConcurrencyLimiter.Outcome.KEY_LIMIT ->
                response.writeRetryableProblem(
                    objectMapper,
                    HttpStatus.TOO_MANY_REQUESTS,
                    ProblemCodes.RATE_LIMITED,
                    "Too many concurrent downloads. Retry after $RETRY_AFTER_SECONDS seconds.",
                    RETRY_AFTER_SECONDS,
                )

            ConcurrencyLimiter.Outcome.TOTAL_LIMIT ->
                response.writeRetryableProblem(
                    objectMapper,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    ProblemCodes.SERVICE_UNAVAILABLE,
                    "The service is temporarily unavailable. Retry after $RETRY_AFTER_SECONDS seconds.",
                    RETRY_AFTER_SECONDS,
                )
        }
    }

    private companion object {
        const val RETRY_AFTER_SECONDS = 5L
    }
}
