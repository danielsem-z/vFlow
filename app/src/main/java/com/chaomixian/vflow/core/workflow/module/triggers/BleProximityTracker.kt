package com.chaomixian.vflow.core.workflow.module.triggers

class BleProximityTracker {
    data class Sighting(val prefix: String, val name: String, val address: String)

    private data class Entry(val sighting: Sighting, val lastSeenAt: Long)

    private val nearby = mutableMapOf<String, Entry>()

    @Synchronized
    fun onSeen(prefixes: List<String>, name: String, address: String, now: Long): Sighting? {
        val prefix = prefixes.firstOrNull { name.startsWith(it, ignoreCase = true) } ?: return null
        val sighting = Sighting(prefix, name, address)
        val previous = nearby.put(prefix, Entry(sighting, now))
        return sighting.takeIf { previous == null }
    }

    @Synchronized
    fun collectGone(awayMillis: Long, now: Long): List<Sighting> {
        val gone = nearby.values.filter { now - it.lastSeenAt >= awayMillis }.map { it.sighting }
        gone.forEach { nearby.remove(it.prefix) }
        return gone
    }

    companion object {
        fun parsePrefixes(raw: String?): List<String> =
            raw.orEmpty().split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
    }
}
