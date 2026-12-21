package io.github.kurtgeebelen.codekraker.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * The version of the messages between two phones. Phones with different versions refuse
 * to play together, with a message to update the app. Raise it for any change that an
 * older app would misread.
 */
const val PROTOCOL_VERSION = 1

/** Which phone started the match and offers the game on the network, and which one joined. */
enum class Role { HOST, GUEST }

/** A phone in a match: [id] is random and fixed per installation, [name] is shown to the other player. */
@Serializable
data class Player(val id: String, val name: String)

/**
 * One game of a match, as the host starts it: the rules, whether the host makes the code
 * (otherwise the guest does), and the points of both players before this game.
 */
@Serializable
data class GameInfo(
    val id: String,
    val rules: Rules,
    val hostMakes: Boolean,
    val hostPoints: Int = 0,
    val guestPoints: Int = 0,
)

/**
 * What two phones say to each other, one JSON object per line. Every message about a game
 * carries its [GameInfo.id], so a late message about an earlier game is recognised and ignored.
 */
@Serializable
sealed interface Message {
    /**
     * The first message on every connection, from both sides: the sender's current [game]
     * (the guest follows the host's), and how many [rows] (answered guesses) of it the sender
     * has. With that, the other phone can repeat what got lost when the connection dropped.
     */
    @Serializable
    @SerialName("hello")
    data class Hello(val protocol: Int, val player: Player, val game: GameInfo? = null, val rows: Int = 0) : Message

    /** From the host to a phone that wants to join while it is playing with someone else. */
    @Serializable
    @SerialName("busy")
    data object Busy : Message

    /** From the host: a new game starts. */
    @Serializable
    @SerialName("new")
    data class NewGame(val game: GameInfo) : Message

    /**
     * From the code maker: the code is set. [commitment] is its fingerprint (see
     * [Protocol.commitment]); the code itself stays secret. With [manual], the maker places
     * the pins by hand; otherwise the maker's phone answers by itself.
     */
    @Serializable
    @SerialName("ready")
    data class Ready(val game: String, val commitment: String, val manual: Boolean) : Message

    /** From the code breaker: guess number [n] (counting from 0). */
    @Serializable
    @SerialName("guess")
    data class Guess(val game: String, val n: Int, val code: String) : Message

    /** From the code maker: the answer to guess [n], which was [code]. */
    @Serializable
    @SerialName("answer")
    data class Answer(val game: String, val n: Int, val code: String, val black: Int, val white: Int) : Message

    /** From the code maker, after the game: the code and salt, so the other phone can check every answer. */
    @Serializable
    @SerialName("reveal")
    data class Reveal(val game: String, val code: String, val salt: String) : Message

    /** The sender leaves the match. */
    @Serializable
    @SerialName("bye")
    data object Bye : Message
}

object Protocol {
    private val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    fun encode(message: Message): String = json.encodeToString(Message.serializer(), message)

    /** The message in [line], or null if it is not one (garbage, or from a much newer app). */
    fun decode(line: String): Message? = runCatching { json.decodeFromString(Message.serializer(), line) }.getOrNull()

    /**
     * The fingerprint of [code]: a SHA-256 hash of the code and a random [salt]. Sent before
     * the game, it proves afterwards that the code was not changed during the game, without
     * giving it away (the salt stops the other phone from simply trying every code).
     */
    fun commitment(code: Code, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("codekraker|$salt|$code".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/** The other phone sent something that can't be right: a bug, a different app version, or cheating. */
class ProtocolException(message: String) : Exception(message)
