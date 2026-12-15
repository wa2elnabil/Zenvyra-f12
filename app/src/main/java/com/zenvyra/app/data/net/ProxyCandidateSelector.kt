package com.zenvyra.app.data.net

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.ProxyProtocol

/** Shared, protocol-aware shortlist policy for Smart Connect and network-change rechecks. */
object ProxyCandidateSelector {
    private const val TCP_PROTOCOL_SHORTLIST = 3
    private const val PREVIOUS_LEADERS_PER_PROTOCOL = 2

    /**
     * Every Hysteria2 candidate is proxy-tested because TCP cannot screen QUIC/UDP.
     * Each TCP-based protocol gets up to three TCP leaders and two previous proxy leaders,
     * preventing a protocol with many profiles from monopolizing the shortlist.
     */
    fun buildShortlist(current: List<ProxyProfile>): List<ProxyProfile> {
        val selected = LinkedHashMap<String, ProxyProfile>()
        val groups = current.groupBy { it.protocol }

        groups[ProxyProtocol.HYSTERIA2].orEmpty()
            .sortedWith(compareBy<ProxyProfile>({ it.lastHttpLatencyMs ?: Long.MAX_VALUE }, { it.name.lowercase() }))
            .forEach { selected[it.id] = it }

        groups.filterKeys { it != ProxyProtocol.HYSTERIA2 }
            .toSortedMap(compareBy<ProxyProtocol> { it.name })
            .forEach { (_, nodes) ->
                nodes.filter { it.lastTcpLatencyMs != null }
                    .sortedWith(compareBy<ProxyProfile>({ it.lastTcpLatencyMs ?: Long.MAX_VALUE }, { it.name.lowercase() }))
                    .take(TCP_PROTOCOL_SHORTLIST)
                    .forEach { selected[it.id] = it }

                nodes.filter { it.lastHttpLatencyMs != null }
                    .sortedWith(compareBy<ProxyProfile>({ it.lastHttpLatencyMs ?: Long.MAX_VALUE }, { it.name.lowercase() }))
                    .take(PREVIOUS_LEADERS_PER_PROTOCOL)
                    .forEach { selected[it.id] = it }
            }
        return selected.values.toList()
    }
}
