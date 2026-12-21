package io.github.kurtgeebelen.codekraker

/** A [Store] in memory: [value] is what was saved last. */
class MemoryStore<T>(var value: T? = null) : Store<T> {
    override fun load(): T? = value
    override fun save(value: T) { this.value = value }
    override fun delete() { value = null }
}

/** 1, 2, 3, ...: fixed seeds, so every test plays the same games. */
fun seeds(): () -> Long {
    var next = 1L
    return { next++ }
}
