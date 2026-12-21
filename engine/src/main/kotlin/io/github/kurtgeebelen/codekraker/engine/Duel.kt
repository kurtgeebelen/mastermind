package io.github.kurtgeebelen.codekraker.engine

/** Who does what in one game. */
enum class Part { MAKER, BREAKER }

/** What the check of the answers found, once the game is over and the code is known. */
enum class Verdict {
    /** Every answer was right. */
    RIGHT,

    /** The maker placed some pins wrong by hand: see [Duel.wrongRows]. */
    MISTAKES,

    /** The code is not the one set before the game, or the app itself answered wrong: a broken or cheating app. */
    DISHONEST,
}

/** A new duel or match, and the messages to send to the other phone because of the change. */
data class Step<T>(val value: T, val send: List<Message> = emptyList())

/**
 * One game between two phones, seen from one of them. The code maker's phone keeps the code
 * secret and answers the guesses (by itself, or with pins the maker places by hand); only
 * guesses and answers go over the network. After the game it shows the code, and the
 * breaker's phone checks it against the fingerprint it got before the game, and every answer.
 *
 * Immutable: every action returns the new duel plus the messages to send. Messages may get
 * lost when the connection drops; after reconnecting, [resend] repeats whatever the other
 * phone may have missed, and duplicates are recognised and ignored. So both phones always
 * end up with the same game.
 */
data class Duel(
    val info: GameInfo,
    val role: Role,
    val board: Board = Board(info.rules),
    /** Maker: the secret code, once set, and the salt of its fingerprint. */
    val secret: Code? = null,
    val salt: String? = null,
    /** Breaker: the fingerprint of the maker's code, once set. */
    val theirCommitment: String? = null,
    /** Whether the maker places the pins by hand. Both phones know once the code is set. */
    val manual: Boolean = false,
    /** A guess without an answer yet: sent (breaker), or waiting for the maker's pins (maker, by hand). */
    val pending: Code? = null,
    /** Breaker: what the maker showed after the game. */
    val revealedCode: String? = null,
    val revealedSalt: String? = null,
) {
    val rules: Rules get() = info.rules
    val part: Part get() = if ((role == Role.HOST) == info.hostMakes) Part.MAKER else Part.BREAKER
    val isMaker: Boolean get() = part == Part.MAKER

    /** Whether the code is set, so the guessing has started. */
    val isStarted: Boolean get() = secret != null || theirCommitment != null

    val isOver: Boolean get() = board.isOver

    /** Breaker: whether I may guess now. */
    val canGuess: Boolean get() = part == Part.BREAKER && isStarted && pending == null && !isOver

    /** Maker, by hand: whether a guess waits for my pins. */
    val awaitsAnswer: Boolean get() = part == Part.MAKER && pending != null

    /** The code, for showing: the maker's own, or (breaker) what the maker showed after the game. */
    val code: Code?
        get() = secret ?: revealedCode?.let { runCatching { Code.parse(it) }.getOrNull() }?.takeIf { rules.isValid(it) }

    /** Whether the answers were right; known once the game is over and (breaker) the maker showed the code. */
    val verdict: Verdict?
        get() {
            if (!isOver) return null
            val code = if (isMaker) {
                secret ?: return null
            } else {
                revealedCode ?: return null
                val shown = code ?: return Verdict.DISHONEST
                if (Protocol.commitment(shown, revealedSalt.orEmpty()) != theirCommitment) return Verdict.DISHONEST
                shown
            }
            return when {
                board.wrongRows(code).isEmpty() -> Verdict.RIGHT
                manual -> Verdict.MISTAKES
                else -> Verdict.DISHONEST
            }
        }

    /** The rows with a wrong answer (counting from 0), once the game is over and the code known. */
    val wrongRows: List<Int>
        get() {
            val code = code?.takeIf { verdict != null } ?: return emptyList()
            return board.wrongRows(code)
        }

    /** Maker: the code is set; tell the other phone its fingerprint. The guessing can start. */
    fun setCode(code: Code, salt: String, manual: Boolean): Step<Duel> {
        check(isMaker && secret == null) { "Can't set the code now" }
        require(rules.isValid(code)) { "Not a code for these rules: $code" }
        val next = copy(secret = code, salt = salt, manual = manual)
        return Step(next, listOf(next.readyMessage()))
    }

    /** Breaker: guesses [code]; the duel waits for the answer. Null if that guess is not allowed now. */
    fun guess(code: Code): Step<Duel>? {
        if (!canGuess || !rules.isValid(code)) return null
        return Step(copy(pending = code), listOf(Message.Guess(info.id, board.rows.size, code.toString())))
    }

    /** Maker, by hand: answers the waiting guess with [feedback]. Null if no guess waits, or it can't be an answer. */
    fun answer(feedback: Feedback): Step<Duel>? {
        val guess = pending ?: return null
        if (!isMaker || !rules.isValid(feedback)) return null
        return answered(guess, feedback)
    }

    /**
     * Handles a message about this game from the other phone. Throws [ProtocolException] if it
     * can't be right: a guess out of step, an answer to a guess never made, or a changed code.
     */
    fun receive(message: Message): Step<Duel> = when (message) {
        is Message.Ready -> onReady(message)
        is Message.Guess -> onGuess(message)
        is Message.Answer -> onAnswer(message)
        is Message.Reveal -> onReveal(message)
        else -> throw ProtocolException("Not a game message: $message")
    }

    /**
     * After (re)connecting: everything the other phone may have missed, given that it has
     * [theirRows] rows of this game. What it already has, it ignores.
     */
    fun resend(theirRows: Int): List<Message> = buildList {
        if (isMaker) {
            if (secret != null) add(readyMessage())
            for (n in theirRows until board.rows.size) add(answerTo(n))
            if (isOver) add(reveal())
        } else if (pending != null) {
            add(Message.Guess(info.id, board.rows.size, pending.toString()))
        }
    }

    private fun onReady(message: Message.Ready): Step<Duel> {
        if (isMaker) throw ProtocolException("A code from the code breaker")
        return when (theirCommitment) {
            null -> Step(copy(theirCommitment = message.commitment, manual = message.manual))
            message.commitment -> Step(this) // A repeat after a reconnect.
            else -> throw ProtocolException("The other phone changed its code")
        }
    }

    private fun onGuess(message: Message.Guess): Step<Duel> {
        if (!isMaker) throw ProtocolException("A guess from the code maker")
        val secret = secret ?: throw ProtocolException("A guess before the code is set")
        val guess = parseCode(message.code)
        val rows = board.rows
        return when {
            // A guess I already answered: the other phone missed my answer, and asks again.
            message.n < rows.size && message.n >= 0 && rows[message.n].guess == guess -> Step(this, listOf(answerTo(message.n)))
            // The guess that waits for my pins, again.
            message.n == rows.size && pending == guess -> Step(this)
            message.n == rows.size && pending == null && board.canGuess(guess) ->
                if (manual) Step(copy(pending = guess)) else answered(guess, Feedback.of(secret, guess))
            else -> throw ProtocolException("Guess ${message.n} ($guess) out of step: expected guess ${rows.size}")
        }
    }

    private fun onAnswer(message: Message.Answer): Step<Duel> {
        if (isMaker) throw ProtocolException("An answer from the code breaker")
        val rows = board.rows.size
        if (message.n < rows) return Step(this) // A repeat of an answer I already have.
        val guess = pending
        if (guess == null || message.n != rows || message.code != guess.toString()) {
            throw ProtocolException("An answer to a guess I didn't make: ${message.n} (${message.code})")
        }
        val feedback = Feedback(message.black, message.white)
        if (!rules.isValid(feedback)) throw ProtocolException("Not an answer: $feedback")
        return Step(copy(board = board.plus(guess, feedback), pending = null))
    }

    private fun onReveal(message: Message.Reveal): Step<Duel> {
        if (isMaker) throw ProtocolException("A code shown by the code breaker")
        if (!isOver) throw ProtocolException("The code was shown before the game was over")
        return Step(copy(revealedCode = message.code, revealedSalt = message.salt))
    }

    private fun answered(guess: Code, feedback: Feedback): Step<Duel> {
        val answer = Message.Answer(info.id, board.rows.size, guess.toString(), feedback.black, feedback.white)
        val next = copy(board = board.plus(guess, feedback), pending = null)
        return Step(next, if (next.isOver) listOf(answer, next.reveal()) else listOf(answer))
    }

    private fun readyMessage() = Message.Ready(info.id, Protocol.commitment(secret!!, salt!!), manual)

    private fun reveal() = Message.Reveal(info.id, secret.toString(), salt!!)

    /** My answer to guess number [n], as I sent it then. */
    private fun answerTo(n: Int): Message.Answer {
        val row = board.rows[n]
        return Message.Answer(info.id, n, row.guess.toString(), row.feedback.black, row.feedback.white)
    }

    private fun parseCode(text: String): Code =
        runCatching { Code.parse(text) }.getOrNull()?.takeIf { rules.isValid(it) } ?: throw ProtocolException("Not a code: $text")
}
