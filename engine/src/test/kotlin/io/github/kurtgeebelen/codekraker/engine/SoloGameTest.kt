package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SoloGameTest {
    @Test
    fun `the phone makes a code from the seed and answers every guess`() {
        val game = SoloGame.new(classic, seed = 1)
        assertEquals(Code.random(classic, Rng(1)), game.secret)
        val after = game.guess(code("1122"))!!
        assertEquals(Feedback.of(game.secret, code("1122")), after.board.rows.single().feedback)
        assertNull(game.guess(code("1127")), "not a code for these rules")
    }

    @Test
    fun `guessing the code wins, and then the game is over`() {
        val game = SoloGame.new(hard, seed = 5)
        val won = game.guess(code("11111"))!!.guess(game.secret)!!
        assertTrue(won.isCracked && won.isOver)
        assertNull(won.guess(code("11111")))
    }

    @Test
    fun `a saved game loads the same`() {
        for (preset in Preset.entries) {
            var game = SoloGame.new(preset.rules, seed = 42)
            val rng = Rng(7)
            repeat(4) { game = game.guess(Code.random(preset.rules, rng))!! }
            val loaded = SoloGame.fromJson(game.toJson())
            assertEquals(game, loaded, "$preset")
        }
    }

    @Test
    fun `the save is the rules, the seed and the guesses`() {
        val game = SoloGame.new(easy, seed = 3).guess(code("1234"))!!
        assertEquals(
            """{"version":1,"rules":{"pegs":4,"colors":6,"repeats":false,"rows":10},"seed":3,"guesses":["1234"]}""",
            game.toJson(),
        )
    }

    @Test
    fun `broken saves don't load`() {
        assertNull(SoloGame.fromJson("not json"))
        assertNull(SoloGame.fromJson("""{"version":2,"rules":{"pegs":4,"colors":6,"repeats":false,"rows":10},"seed":3,"guesses":[]}"""))
        assertNull(SoloGame.fromJson("""{"version":1,"rules":{"pegs":4,"colors":6,"repeats":false,"rows":10},"seed":3,"guesses":["1123"]}"""))
        assertNull(SoloGame.fromJson("""{"version":1,"rules":{"pegs":4,"colors":1,"repeats":true,"rows":10},"seed":3,"guesses":[]}"""))
        assertNotNull(SoloGame.fromJson("""{"version":1,"rules":{"pegs":4,"colors":6,"repeats":true,"rows":10},"seed":3,"guesses":["1123"],"later":1}"""))
    }
}
