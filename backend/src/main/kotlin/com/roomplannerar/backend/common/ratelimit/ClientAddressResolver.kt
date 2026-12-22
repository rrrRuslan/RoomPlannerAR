package com.roomplannerar.backend.common.ratelimit

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Визначає адресу клієнта для ліміту частоти.
 *
 * `X-Forwarded-For` довіряють лише тоді, коли TCP-зʼєднання прийшло від довіреного проксі ([trustedProxies], CIDR).
 * Інакше заголовок підробляється клієнтом і дозволив би обійти ліміт, тому береться адреса зʼєднання.
 * Ланцюжок читається справа наліво: адреси довірених проксі пропускаються, перша недовірена — клієнт. Невалідний
 * елемент зупиняє розбір на найближчому відомому вузлі (безпечно: ліміт діє на проксі, а не обходиться).
 *
 * Ключ ліміту: IPv4 як є, IPv6 — префікс /64 (один абонент має цілу підмережу).
 */
class ClientAddressResolver(
    trustedProxies: List<String>,
) {
    private val trusted: List<Cidr> = trustedProxies.map { Cidr.parse(it) }

    fun resolveKey(
        remoteAddr: String?,
        forwardedFor: List<String>,
    ): String {
        val peer = parseLiteral(remoteAddr.orEmpty())
        val client = peer?.let { if (isTrusted(it)) behindProxy(it, forwardedFor) else it }
        return client?.let(::keyOf) ?: remoteAddr.orEmpty().take(MAX_RAW_KEY)
    }

    /** Ланцюжок справа наліво до першого невалідного елемента: перша недовірена адреса, інакше найглибша довірена. */
    private fun behindProxy(
        peer: InetAddress,
        forwardedFor: List<String>,
    ): InetAddress {
        val hops = forwardedFor.flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }
        val chain =
            hops
                .asReversed()
                .map { parseLiteral(it) }
                .takeWhile { it != null }
                .filterNotNull()
        return chain.firstOrNull { !isTrusted(it) } ?: chain.lastOrNull() ?: peer
    }

    private fun isTrusted(address: InetAddress) = trusted.any { it.contains(address) }

    private fun keyOf(address: InetAddress): String =
        when (address) {
            is Inet6Address -> address.address.take(IPV6_PREFIX_BYTES).joinToString("") { "%02x".format(it) } + "::/64"
            else -> address.hostAddress
        }

    private class Cidr(
        private val network: ByteArray,
        private val prefix: Int,
    ) {
        fun contains(address: InetAddress): Boolean {
            val bytes = address.address
            val fullBytes = prefix / BITS
            val rest = prefix % BITS
            val mask = (BYTE_MASK shl (BITS - rest)) and BYTE_MASK
            return bytes.size == network.size &&
                bytes.take(fullBytes) == network.take(fullBytes) &&
                (rest == 0 || (bytes[fullBytes].toInt() and mask) == (network[fullBytes].toInt() and mask))
        }

        companion object {
            fun parse(value: String): Cidr {
                val trimmed = value.trim()
                val address =
                    requireNotNull(parseLiteral(trimmed.substringBefore('/'))) { "Invalid trusted proxy address" }
                val max = address.address.size * BITS
                val prefix = trimmed.substringAfter('/', max.toString()).toIntOrNull()
                require(prefix != null && prefix in 0..max) { "Invalid trusted proxy prefix length" }
                return Cidr(address.address, prefix)
            }
        }
    }

    companion object {
        private const val BITS = 8
        private const val BYTE_MASK = 0xFF
        private const val IPV6_PREFIX_BYTES = 8
        private const val MAX_RAW_KEY = 64
        private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        private val IPV6 = Regex("""^[0-9A-Fa-f:.]{2,45}$""")

        /** Лише IP-літерали: імена хостів не розвʼязуються (без DNS-запитів на недовірених даних). */
        internal fun parseLiteral(value: String): InetAddress? {
            val candidate = value.trim().removeSurrounding("[", "]")
            val literal = IPV4.matches(candidate) || (candidate.contains(':') && IPV6.matches(candidate))
            val parsed = if (literal) runCatching { InetAddress.getByName(candidate) }.getOrNull() else null
            return parsed?.takeIf { it is Inet4Address || it is Inet6Address }
        }
    }
}
