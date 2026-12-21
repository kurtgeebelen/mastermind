package io.github.kurtgeebelen.codekraker.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Something about the match itself that the app must show. */
enum class MatchEvent {
    /** The other phone runs a different version of the game: one of them needs an update. */
    VERSION_MISMATCH,

    /** The host already plays with another phone. */
    BUSY,

    /** The other player left the match. */
    OPPONENT_LEFT,
}

/** A match, the messages to send, and possibly an event to show. */
data class MatchStep(val match: Match, val send: List<Message> = emptyList(), val event: MatchEvent? = null)

/** Points in a match, seen from one phone. */
data class Score(val mine: Int, val theirs: Int)

/**
 * A series of games between this phone ([me]) and one [opponent] on another phone. The host
 * chooses the [rules], and starts each game, deciding who makes the code; the guest follows.
 * Immutable, like [Duel].
 *
 * How to use it on a connection: send [hello] first. Until the other phone's hello has
 * arrived, send nothing else: drop those messages. The reply to its hello repeats all that
 * the other phone may lack, in the right order. (Sending earlier could let a new message
 * overtake a repeated one it depends on.)
 */
data class Match(
    val role: Role,
    val me: Player,
    /** Host: the rules of every game in the match. */
    val rules: Rules? = null,
    val opponent: Player? = null,
    /** The current game, once the host started one. */
    val duel: Duel? = null,
) {
    /** The first message on every new connection. */
    fun hello(): Message.Hello = Message.Hello(PROTOCOL_VERSION, me, duel?.info, duel?.board?.rows?.size ?: 0)

    /** Host: whether the phone that sent [hello] may play here: the first one to join, or the same one again. */
    fun accepts(hello: Message.Hello): Boolean = opponent == null || opponent.id == hello.player.id

    /** The points so far, including the current game once it is over. */
    val score: Score
        get() {
            val info = duel?.info ?: return Score(0, 0)
            val points = duel.board.makerPoints.takeIf { duel.isOver } ?: 0
            val host = info.hostPoints + if (info.hostMakes) points else 0
            val guest = info.guestPoints + if (info.hostMakes) 0 else points
            return if (role == Role.HOST) Score(host, guest) else Score(guest, host)
        }

    /** Host: whether a new game may start: someone joined, and no game runs. */
    val canStartGame: Boolean get() = role == Role.HOST && opponent != null && (duel == null || duel.isOver)

    /** Host: who should make the code next if the players take turns: the host first. */
    val hostMakesNext: Boolean get() = duel?.info?.hostMakes?.not() ?: true

    /**
     * Handles a message from the other phone. Messages about an earlier game are ignored.
     * Throws [ProtocolException] (from [Duel.receive]) if a message can't be right.
     */
    fun receive(message: Message): MatchStep = when (message) {
        is Message.Hello -> onHello(message)
        is Message.NewGame -> if (role == Role.GUEST && duel?.info?.id != message.game.id) {
            MatchStep(copy(duel = Duel(message.game, Role.GUEST)))
        } else {
            MatchStep(this)
        }
        Message.Busy -> MatchStep(this, event = MatchEvent.BUSY)
        Message.Bye -> MatchStep(this, event = MatchEvent.OPPONENT_LEFT)
        is Message.Ready -> forGame(message.game, message)
        is Message.Guess -> forGame(message.game, message)
        is Message.Answer -> forGame(message.game, message)
        is Message.Reveal -> forGame(message.game, message)
    }

    /** Host: starts the next game; the host makes the code if [hostMakes], otherwise the guest. */
    fun newGame(id: String, hostMakes: Boolean): Step<Match> {
        check(role == Role.HOST) { "Only the host starts a game" }
        check(duel == null || duel.isOver) { "A game is still running" }
        val score = score
        val info = GameInfo(id, rules!!, hostMakes, hostPoints = score.mine, guestPoints = score.theirs)
        return Step(copy(duel = Duel(info, Role.HOST)), listOf(Message.NewGame(info)))
    }

    fun setCode(code: Code, salt: String, manual: Boolean): Step<Match>? =
        duel?.takeIf { it.isMaker && it.secret == null && it.rules.isValid(code) }?.setCode(code, salt, manual)?.let(::withDuel)

    fun guess(code: Code): Step<Match>? = duel?.guess(code)?.let(::withDuel)

    fun answer(feedback: Feedback): Step<Match>? = duel?.answer(feedback)?.let(::withDuel)

    private fun withDuel(step: Step<Duel>) = Step(copy(duel = step.value), step.send)

    private fun onHello(hello: Message.Hello): MatchStep {
        if (hello.protocol != PROTOCOL_VERSION) return MatchStep(this, event = MatchEvent.VERSION_MISMATCH)
        val withOpponent = copy(opponent = hello.player)
        val theirRows = if (hello.game != null && hello.game.id == duel?.info?.id) hello.rows else 0
        return when (role) {
            Role.HOST -> MatchStep(withOpponent, duel?.resend(theirRows).orEmpty())
            Role.GUEST -> {
                val game = hello.game ?: return MatchStep(withOpponent)
                if (duel?.info?.id == game.id) {
                    MatchStep(withOpponent, duel.resend(theirRows))
                } else {
                    // The host started a new game while we were apart, or this is the first one.
                    MatchStep(withOpponent.copy(duel = Duel(game, Role.GUEST)))
                }
            }
        }
    }

    private fun forGame(game: String, message: Message): MatchStep {
        val duel = duel?.takeIf { it.info.id == game } ?: return MatchStep(this)
        val step = duel.receive(message)
        return MatchStep(copy(duel = step.value), step.send)
    }

    fun toJson(): String = json.encodeToString(SavedMatch.serializer(), SavedMatch.of(this))

    companion object {
        /** Rebuilds a match saved with [toJson], replaying the current game. Null if the data is unusable. */
        fun fromJson(text: String): Match? = runCatching { json.decodeFromString(SavedMatch.serializer(), text).toMatch() }.getOrNull()

        private val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private data class SavedRow(val guess: String, val black: Int, val white: Int)

@Serializable
private data class SavedMatch(
    val version: Int,
    val role: Role,
    val me: Player,
    val rules: Rules? = null,
    val opponent: Player? = null,
    val game: GameInfo? = null,
    val secret: String? = null,
    val salt: String? = null,
    val theirCommitment: String? = null,
    val manual: Boolean = false,
    val rows: List<SavedRow> = emptyList(),
    val pending: String? = null,
    val revealedCode: String? = null,
    val revealedSalt: String? = null,
) {
    fun toMatch(): Match? {
        if (version != VERSION) return null
        if (role == Role.HOST && rules == null) return null
        val duel = game?.let { replay(Duel(it, role)) }
        if (game != null && duel == null) return null
        return Match(role, me, rules, opponent, duel)
    }

    /** The game, rebuilt through the same steps as when it was played, so a bad save can't load. */
    private fun replay(start: Duel): Duel? {
        val id = start.info.id
        var duel = start
        if (start.isMaker) {
            if (secret != null) duel = duel.setCode(Code.parse(secret), salt!!, manual).value
            for ((n, row) in rows.withIndex()) {
                duel = duel.receive(Message.Guess(id, n, row.guess)).value
                if (manual) duel = duel.answer(Feedback(row.black, row.white))?.value ?: return null
                if (duel.board.rows.size != n + 1 || duel.board.rows[n].feedback != Feedback(row.black, row.white)) return null
            }
            if (pending != null) duel = duel.receive(Message.Guess(id, rows.size, pending)).value
        } else {
            if (theirCommitment != null) duel = duel.receive(Message.Ready(id, theirCommitment, manual)).value
            for ((n, row) in rows.withIndex()) {
                duel = duel.guess(Code.parse(row.guess))?.value ?: return null
                duel = duel.receive(Message.Answer(id, n, row.guess, row.black, row.white)).value
            }
            if (pending != null) duel = duel.guess(Code.parse(pending))?.value ?: return null
            duel = duel.copy(revealedCode = revealedCode, revealedSalt = revealedSalt)
        }
        return duel
    }

    companion object {
        const val VERSION = 1

        fun of(match: Match): SavedMatch {
            val duel = match.duel
            return SavedMatch(
                VERSION, match.role, match.me, match.rules, match.opponent, duel?.info,
                duel?.secret?.toString(), duel?.salt, duel?.theirCommitment, duel?.manual ?: false,
                duel?.board?.rows.orEmpty().map { SavedRow(it.guess.toString(), it.feedback.black, it.feedback.white) },
                duel?.pending?.toString(), duel?.revealedCode, duel?.revealedSalt,
            )
        }
    }
}
