package io.github.kurtgeebelen.codekraker.engine

/**
 * A code being put together peg by peg, for a guess or for a secret code. [slots] holds the
 * colour of each peg so far (null: empty); the next colour goes into the [cursor] slot
 * (null: none selected, because every slot is filled).
 */
data class Entry(
    val rules: Rules,
    val slots: List<Int?> = List(rules.pegs) { null },
    val cursor: Int? = 0,
) {
    val isComplete: Boolean get() = slots.all { it != null }

    val isEmpty: Boolean get() = slots.all { it == null }

    /** The code, once every slot is filled; null before. */
    fun toCode(): Code? = if (isComplete) Code(slots.map { it!! }) else null

    /** Whether [color] may go into the selected slot. Without repeats, not if another slot has it. */
    fun canPut(color: Int): Boolean {
        val at = cursor ?: return false
        return color in 0 until rules.colors &&
            (rules.repeats || slots.withIndex().none { (i, c) -> i != at && c == color })
    }

    /** [color] goes into the selected slot, and the cursor moves on to the next empty slot. */
    fun put(color: Int): Entry {
        if (!canPut(color)) return this
        val at = cursor!!
        val filled = slots.toMutableList().also { it[at] = color }
        return copy(slots = filled, cursor = nextEmpty(filled, at))
    }

    /** Selects slot [index]. Tapping the selected slot again empties it. */
    fun tap(index: Int): Entry = when {
        index !in slots.indices -> this
        cursor == index -> copy(slots = slots.toMutableList().also { it[index] = null })
        else -> copy(cursor = index)
    }

    /** Empties the last filled slot and selects it (like backspace). */
    fun erase(): Entry {
        val last = slots.indexOfLast { it != null }
        if (last < 0) return this
        return copy(slots = slots.toMutableList().also { it[last] = null }, cursor = last)
    }

    companion object {
        /** An entry holding [code], with no slot selected. */
        fun of(rules: Rules, code: Code): Entry = Entry(rules, code.pegs, cursor = null)

        /** The first empty slot after [from], going round; null if all are filled. */
        private fun nextEmpty(slots: List<Int?>, from: Int): Int? =
            (1..slots.size).map { (from + it) % slots.size }.firstOrNull { slots[it] == null }
    }
}
