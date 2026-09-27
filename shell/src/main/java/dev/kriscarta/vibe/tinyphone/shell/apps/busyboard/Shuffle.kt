package dev.kriscarta.vibe.tinyphone.shell.apps.busyboard

import kotlin.random.Random

/**
 * Hands out items in shuffled rounds (SPEC §2 door animals): no repeat until every item
 * has come up, and never the same item twice in a row across rounds.
 */
class Shuffle<T>(private val items: List<T>, private val random: Random = Random.Default) {

    init {
        require(items.isNotEmpty())
    }

    private val order = ArrayList<T>()
    private var last: T? = null

    fun next(): T {
        if (order.isEmpty()) {
            order.addAll(items.shuffled(random))
            if (order.size > 1 && order[0] == last) {
                order[0] = order[1].also { order[1] = order[0] }
            }
        }
        return order.removeAt(0).also { last = it }
    }
}
