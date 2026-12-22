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
                .take(MAX_HOPS)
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
        private const val MAX_HOPS = 10
        private const val MAX_OCTET_DIGITS = 3
        private const val IPV4_OCTETS = 4
        private const val MAX_OCTET = 255

        // Перший символ — не крапка: рядок на кшталт `.:1` JDK не вважає літералом і віддає в DNS.
        internal val IPV6 = Regex("""^[0-9A-Fa-f:][0-9A-Fa-f:.]{1,44}$""")

        /**
         * Лише IP-літерали, без DNS на недовірених даних. IPv4 розбирається вручну (октети 0..255, `getByAddress`).
         * `InetAddress.getByName` викликається тільки для рядків з `:` (там JDK розбирає літерал або кидає виняток,
         * у резолвер не йде); дозволені лише символи `0-9A-Fa-f:.`, тож scope id (`%eth0`) і імена хостів відсікаються.
         */
        internal fun parseLiteral(value: String): InetAddress? {
            val candidate = value.trim().removeSurrounding("[", "]")
            return when {
                candidate.contains(':') -> parseIpv6(candidate)
                else -> parseIpv4(candidate)
            }
        }

        private fun parseIpv4(candidate: String): InetAddress? {
            val parts = candidate.split('.')
            val octets = parts.map { part -> part.takeIf { it.length in 1..MAX_OCTET_DIGITS && it.all { c -> c in '0'..'9' } }?.toInt() }
            val valid = parts.size == IPV4_OCTETS && octets.all { it != null && it <= MAX_OCTET }
            return if (valid) Inet4Address.getByAddress(octets.map { it!!.toByte() }.toByteArray()) else null
        }

        private fun parseIpv6(candidate: String): InetAddress? =
            if (IPV6.matches(candidate)) runCatching { InetAddress.getByName(candidate) }.getOrNull() else null
    }
}
