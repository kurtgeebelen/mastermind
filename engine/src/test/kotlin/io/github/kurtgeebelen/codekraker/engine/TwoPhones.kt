package io.github.kurtgeebelen.codekraker.engine

/**
 * Two phones playing a match, and the messages in flight between them, for tests. Every
 * message goes through its JSON encoding, like on the network. A reconnect loses whatever
 * was in flight, as a dropped TCP connection does; within a connection nothing is lost or
 * reordered. Like the app, a phone sends nothing on a new connection before the other
 * phone's hello has arrived (see [Match]).
 */
class TwoPhones(
    rules: Rules = classic,
    var host: Match = Match(Role.HOST, Player("host-id", "Host"), rules),
    var guest: Match = Match(Role.GUEST, Player("guest-id", "Guest")),
) {
    private val toGuest = ArrayDeque<String>()
    private val toHost = ArrayDeque<String>()
    private val helloReceived = mutableSetOf<Role>()
    val events = mutableListOf<Pair<Role, MatchEvent>>()
    private var games = 0

    /** Changes messages on their way, to play a cheating or broken phone. */
    var tamper: (from: Role, message: Message) -> Message = { _, message -> message }

    /** A new connection: both phones say hello. Messages still in flight on the old one are lost. */
    fun connect() {
        toGuest.clear()
        toHost.clear()
        helloReceived.clear()
        send(Role.HOST, listOf(host.hello()))
        send(Role.GUEST, listOf(guest.hello()))
    }

    fun match(role: Role): Match = if (role == Role.HOST) host else guest

    fun send(from: Role, messages: List<Message>) {
        val queue = if (from == Role.HOST) toGuest else toHost
        for (message in messages) {
            if (message !is Message.Hello && from !in helloReceived) continue // Repeated after the hello.
            queue.addLast(Protocol.encode(tamper(from, message)))
        }
    }

    /** Delivers the next message to [to], if any. Returns whether there was one. */
    fun deliverOne(to: Role): Boolean {
        val line = (if (to == Role.HOST) toHost else toGuest).removeFirstOrNull() ?: return false
        val message = checkNotNull(Protocol.decode(line)) { "Undecodable: $line" }
        val step = match(to).receive(message)
        if (message is Message.Hello && step.event == null) helloReceived += to
        if (to == Role.HOST) host = step.match else guest = step.match
        send(to, step.send)
        step.event?.let { events += to to it }
        return true
    }

    /** Delivers everything in flight, in both directions, until nothing is left. */
    fun deliverAll() {
        while (deliverOne(Role.HOST) || deliverOne(Role.GUEST)) Unit
    }

    /** [role] does something that changes its match and sends messages. */
    fun act(role: Role, action: (Match) -> Step<Match>?): Boolean {
        val step = action(match(role)) ?: return false
        if (role == Role.HOST) host = step.value else guest = step.value
        send(role, step.send)
        return true
    }

    /** The host starts a game: "game-1", "game-2", ... */
    fun newGame(hostMakes: Boolean) = act(Role.HOST) { it.newGame("game-${++games}", hostMakes) }

    /** The phone of the code maker, and of the code breaker, in the current game. */
    val maker: Role get() = if (host.duel!!.info.hostMakes) Role.HOST else Role.GUEST
    val breaker: Role get() = if (maker == Role.HOST) Role.GUEST else Role.HOST

    /** The app on [role] is killed and started again: only what it saved survives. */
    fun restart(role: Role) {
        val restored = checkNotNull(Match.fromJson(match(role).toJson())) { "Save of $role didn't load" }
        if (role == Role.HOST) host = restored else guest = restored
    }

    fun inFlight(): Int = toGuest.size + toHost.size
}
