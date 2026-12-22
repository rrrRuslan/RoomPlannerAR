package com.roomplannerar.backend.common.http

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import jakarta.servlet.http.HttpServletResponse
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.Collections
import java.util.Enumeration

/**
 * Прибирає з запиту невалідний або задовгий `If-None-Match` (контракт: ігнорується, відповідь 200).
 * Без цього умовну відповідь міг би дати сам Spring MVC зі своїм поблажливішим розбором заголовка.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
class IfNoneMatchSanitizingFilter : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val raw = request.getHeaders(HttpHeaders.IF_NONE_MATCH).toList()
        if (raw.isEmpty()) return filterChain.doFilter(request, response)
        val joined = raw.joinToString(", ")
        val valid = IfNoneMatch.sanitize(joined)
        filterChain.doFilter(if (valid == null) WithoutHeader(request) else request, response)
    }

    private class WithoutHeader(
        request: HttpServletRequest,
    ) : HttpServletRequestWrapper(request) {
        override fun getHeader(name: String): String? = if (hidden(name)) null else super.getHeader(name)

        override fun getHeaders(name: String): Enumeration<String> =
            if (hidden(name)) Collections.emptyEnumeration() else super.getHeaders(name)

        override fun getHeaderNames(): Enumeration<String> =
            Collections.enumeration(super.getHeaderNames().toList().filterNot { hidden(it) })

        private fun hidden(name: String) = name.equals(HttpHeaders.IF_NONE_MATCH, ignoreCase = true)
    }
}
