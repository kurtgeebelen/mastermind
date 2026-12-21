package io.github.kurtgeebelen.codekraker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kurtgeebelen.codekraker.engine.Code
import io.github.kurtgeebelen.codekraker.engine.Entry
import io.github.kurtgeebelen.codekraker.engine.Match
import io.github.kurtgeebelen.codekraker.engine.MatchEvent
import io.github.kurtgeebelen.codekraker.engine.Message
import io.github.kurtgeebelen.codekraker.engine.PinEntry
import io.github.kurtgeebelen.codekraker.engine.Player
import io.github.kurtgeebelen.codekraker.engine.Protocol
import io.github.kurtgeebelen.codekraker.engine.ProtocolException
import io.github.kurtgeebelen.codekraker.engine.Rng
import io.github.kurtgeebelen.codekraker.engine.Role
import io.github.kurtgeebelen.codekraker.engine.Rules
import io.github.kurtgeebelen.codekraker.engine.Step
import io.github.kurtgeebelen.codekraker.net.Link
import io.github.kurtgeebelen.codekraker.net.Network
import io.github.kurtgeebelen.codekraker.net.Offer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.security.SecureRandom
import java.util.UUID
import kotlin.random.Random

/** Where the player is in two-phone play. */
enum class DuelPhase {
    /** The host waits for a phone to join. */
    HOSTING,

    /** The guest picks a game from the ones found on the network. */
    JOINING,

    /** In a match: making a code, guessing or answering; connected or reconnecting. */
    PLAYING,
}

/** Why two-phone play stopped. */
enum class DuelProblem {
    /** The other phone runs a different version of the game. */
    VERSION_MISMATCH,

    /** The chosen game already has two players. */
    BUSY,

    /** The other player left. */
    OPPONENT_LEFT,

    /** The other phone sent something impossible: a bug, or cheating. */
    BROKEN,

    /** The chosen game could not be reached. */
    CONNECT_FAILED,

    /** This phone can't offer or look for games on the network (e.g. no Wi-Fi). */
    NETWORK_FAILED,
}

/**
 * Two-phone play: runs a [Match] over the network. Every change to the match is saved at
 * once, and the connection is restored by itself when it drops: the host keeps offering the
 * game, the guest keeps looking for it. The engine decides everything about the game; this
 * class only moves messages between the [Match] and the current [Link], and holds what the
 * player is putting together (a code, a guess, pins).
 */
class DuelViewModel(
    private val network: Network,
    private val store: Store<Match>? = null,
    private val me: Player,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val newSalt: () -> String = ::randomSalt,
    private val newSeed: () -> Long = { Random.nextLong() },
    /** Pause between attempts to reach the host again. */
    private val retryMillis: Long = 2_000,
) : ViewModel() {
    /** Null outside two-phone play (the menu or a game alone). */
    var phase by mutableStateOf<DuelPhase?>(null)
        private set

    /** The current match; kept (and saved) until the player leaves it. */
    var match by mutableStateOf(store?.load())
        private set

    /** Whether the other phone is connected right now (its hello arrived on the current link). */
    var connected by mutableStateOf(false)
        private set

    /** The games found on the network, while joining. */
    var offers by mutableStateOf<List<Offer>>(emptyList())
        private set

    /** The code being put together: the secret code (maker, before the game), or a guess (breaker). */
    var entry by mutableStateOf<Entry?>(null)
        private set

    /** The pins being placed by hand (maker, while a guess waits for them). */
    var pins by mutableStateOf<PinEntry?>(null)
        private set

    var problem by mutableStateOf<DuelProblem?>(null)
        private set

    /** The saved match that can be continued from the menu: against whom. */
    val resumable: String? get() = match?.takeIf { phase == null }?.let { it.opponent?.name ?: "" }

    private var networkJob: Job? = null
    private var link: Link? = null
    private var helloReceived = false
    private var entryFor: String? = null
    private var pinsFor: String? = null

    /** Starts a match as the host, with [rules] for every game, and offers it on the network. */
    fun host(rules: Rules) {
        discardMatch()
        begin(Match(Role.HOST, me, rules))
    }

    /** Looks for games on the network, to join one. */
    fun join() {
        discardMatch()
        problem = null
        phase = DuelPhase.JOINING
        offers = emptyList()
        runNetwork {
            try {
                network.browse().collect { offers = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(DuelProblem.NETWORK_FAILED)
            }
        }
    }

    /** Joins the game [offer]. */
    fun choose(offer: Offer) {
        match = Match(Role.GUEST, me)
        phase = DuelPhase.PLAYING
        runNetwork { guestLoop(offer.hostId, firstTry = offer) }
    }

    /** Continues the saved match: the host offers it again, the guest looks for the host. */
    fun resume() {
        val saved = match ?: return
        problem = null
        begin(saved)
    }

    /** Leaves the match for good: tells the other phone, and forgets the match. */
    fun leave() {
        transmit(listOf(Message.Bye))
        stop()
        discardMatch()
    }

    fun dismissProblem() {
        problem = null
    }

    /** Host: starts the next game; this phone makes the code if [hostMakes], otherwise the other one. */
    fun newGame(hostMakes: Boolean) {
        val current = match?.takeIf { it.canStartGame } ?: return
        apply(current.newGame(newId(), hostMakes))
    }

    fun pick(color: Int) {
        entry = entry?.put(color)
    }

    fun tapSlot(slot: Int) {
        entry = entry?.tap(slot)
    }

    fun erase() {
        entry = entry?.erase()
    }

    /** Maker: a random code to start from. */
    fun randomCode() {
        val rules = entry?.rules ?: return
        entry = Entry.of(rules, Code.random(rules, Rng(newSeed())))
    }

    /** Maker: the code is set; the other phone only gets its fingerprint. With [manual], this player places the pins. */
    fun ready(manual: Boolean) {
        val code = entry?.toCode() ?: return
        val current = match ?: return
        apply(current.setCode(code, newSalt(), manual) ?: return)
    }

    /** Breaker: sends the guess being put together. Refused while it is not complete, or not this player's turn. */
    fun guess(): Boolean {
        val code = entry?.toCode() ?: return false
        val current = match ?: return false
        apply(current.guess(code) ?: return false)
        return true
    }

    /** Maker, by hand: a tap on a hole of the answer. */
    fun tapPin(hole: Int) {
        pins = pins?.tap(hole)
    }

    /** Maker, by hand: sends the pins as placed. */
    fun answer() {
        val feedback = pins?.toFeedback() ?: return
        val current = match ?: return
        apply(current.answer(feedback) ?: return)
    }

    override fun onCleared() = stop()

    private fun begin(start: Match) {
        match = start
        save()
        prepareInput()
        phase = if (start.role == Role.HOST && start.opponent == null) DuelPhase.HOSTING else DuelPhase.PLAYING
        runNetwork {
            when (start.role) {
                Role.HOST -> hostLoop()
                Role.GUEST -> guestLoop(start.opponent?.id ?: return@runNetwork, firstTry = null)
            }
        }
    }

    private fun runNetwork(block: suspend () -> Unit) {
        networkJob?.cancel()
        networkJob = viewModelScope.launch { block() }
    }

    /** Host: offers the game, and talks with whichever accepted phone connected last. */
    private suspend fun hostLoop() {
        try {
            coroutineScope {
                network.host(me.name, me.id).collect { incoming -> launch { hostLink(incoming) } }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(DuelProblem.NETWORK_FAILED)
        }
    }

    private suspend fun hostLink(incoming: Link) {
        val current = match ?: return incoming.close()
        incoming.send(Protocol.encode(current.hello()))
        val hello = withTimeoutOrNull(10_000) { incoming.receive() }?.let(Protocol::decode) as? Message.Hello
        if (hello == null) return incoming.close()
        if (!(match ?: return incoming.close()).accepts(hello)) {
            incoming.send(Protocol.encode(Message.Busy))
            return incoming.close()
        }
        link?.close() // The same guest again: its old connection is dead.
        talk(incoming, first = hello)
    }

    /** Guest: (re)connects to the host [hostId] whenever the connection is down, until the match ends. */
    private suspend fun guestLoop(hostId: String, firstTry: Offer?) {
        var offer = firstTry
        while (true) {
            if (offer == null) {
                offer = try {
                    withTimeoutOrNull(retryMillis * 3) {
                        network.browse().first { list -> list.any { it.hostId == hostId } }.first { it.hostId == hostId }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
            val reached = offer?.let { network.connect(it) }
            if (reached == null && firstTry != null && match?.opponent == null) {
                return fail(DuelProblem.CONNECT_FAILED) // The very first try: tell the player.
            }
            if (reached != null) {
                reached.send(Protocol.encode(match!!.hello()))
                talk(reached, first = null)
            }
            if (phase == null) return // The match ended during the talk.
            offer = null
            delay(retryMillis)
        }
    }

    /** Handles the messages on [current] until it closes. [first] was already received. */
    private suspend fun talk(current: Link, first: Message?) {
        link = current
        helloReceived = false
        try {
            if (first != null) handle(first)
            while (link === current) {
                val line = current.receive() ?: break
                handle(Protocol.decode(line) ?: continue)
            }
        } finally {
            current.close()
            if (link === current) {
                link = null
                helloReceived = false
                connected = false
            }
        }
    }

    private fun handle(message: Message) {
        val current = match ?: return
        val step = try {
            current.receive(message)
        } catch (e: ProtocolException) {
            return fail(DuelProblem.BROKEN)
        }
        when (step.event) {
            MatchEvent.VERSION_MISMATCH -> return fail(DuelProblem.VERSION_MISMATCH)
            MatchEvent.BUSY -> return fail(DuelProblem.BUSY)
            MatchEvent.OPPONENT_LEFT -> {
                fail(DuelProblem.OPPONENT_LEFT)
                return discardMatch()
            }
            null -> Unit
        }
        if (message is Message.Hello) {
            helloReceived = true
            connected = true
            if (phase == DuelPhase.HOSTING) phase = DuelPhase.PLAYING
        }
        match = step.match
        save()
        prepareInput()
        transmit(step.send)
    }

    private fun apply(step: Step<Match>) {
        match = step.value
        save()
        prepareInput()
        transmit(step.send)
    }

    /** Sends [messages] if the other phone is connected; otherwise they are repeated after reconnecting. */
    private fun transmit(messages: List<Message>) {
        val current = link ?: return
        if (!helloReceived) return
        messages.forEach { current.send(Protocol.encode(it)) }
    }

    /**
     * A fresh entry for each code to make and each guess, and fresh holes for each answer by
     * hand. Kept while the player is busy with it, so a message from the other phone (or a
     * reconnect) doesn't wipe it.
     */
    private fun prepareInput() {
        val duel = match?.duel
        val entryKey = when {
            duel == null -> null
            duel.isMaker && duel.secret == null -> "code ${duel.info.id}"
            duel.canGuess -> "guess ${duel.info.id} ${duel.board.rows.size}"
            else -> null
        }
        if (entryKey != entryFor) {
            entry = entryKey?.let { Entry(duel!!.rules) }
            entryFor = entryKey
        }
        val pinsKey = duel?.takeIf { it.awaitsAnswer }?.let { "pins ${it.info.id} ${it.board.rows.size}" }
        if (pinsKey != pinsFor) {
            pins = pinsKey?.let { PinEntry(duel.rules) }
            pinsFor = pinsKey
        }
    }

    private fun fail(why: DuelProblem) {
        problem = why
        stop()
    }

    private fun stop() {
        networkJob?.cancel()
        networkJob = null
        link?.close()
        link = null
        helloReceived = false
        connected = false
        offers = emptyList()
        phase = null
    }

    private fun discardMatch() {
        match = null
        entry = null
        entryFor = null
        pins = null
        pinsFor = null
        store?.delete()
    }

    private fun save() {
        match?.let { store?.save(it) }
    }
}

/** 128 random bits for a code's fingerprint, so the other phone can't guess the code from it. */
private fun randomSalt(): String = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
