package io.github.kurtgeebelen.codekraker.engine

val easy = Preset.EASY.rules
val classic = Preset.CLASSIC.rules
val hard = Preset.HARD.rules

/** A code from its digits, e.g. code("1123"). */
fun code(text: String): Code = Code.parse(text)

/** A feedback from its short form, e.g. fb("2b1w"). */
fun fb(text: String): Feedback {
    val match = checkNotNull(Regex("""(\d)b(\d)w""").matchEntire(text)) { "Not a feedback: $text" }
    return Feedback(match.groupValues[1].toInt(), match.groupValues[2].toInt())
}

/** A board with the rows "guess feedback", e.g. board(classic, "1122 1b0w", "1344 0b2w"). */
fun board(rules: Rules, vararg rows: String): Board = rows.fold(Board(rules)) { board, row ->
    val (guess, answer) = row.split(" ")
    board.plus(code(guess), fb(answer))
}

/** The codes that fit every row of [board]: those the code could still be. */
fun stillPossible(board: Board): List<Code> =
    Code.all(board.rules).filter { secret -> board.rows.all { Feedback.of(secret, it.guess) == it.feedback } }.toList()
