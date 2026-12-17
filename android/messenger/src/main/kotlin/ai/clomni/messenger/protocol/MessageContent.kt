package ai.clomni.messenger.protocol

import kotlinx.serialization.json.JsonElement

/**
 * The `content` of a [Message], by its type (brief 8·5.2). The payload types are nested here, as on iOS, so that
 * `Button`, `Image` and the like do not clash with Compose's in an app that uses the SDK.
 */
internal sealed interface MessageContent {

    /** Limited markdown: **bold**, *italic*, [text](https://…), line breaks, emoji. */
    data class Text(val text: String) : MessageContent

    /** Flow buttons. Titles are kept whole, however long; the UI wraps a long one to two lines. */
    data class QuickReplies(
        val text: String?,
        val buttons: List<Button>,
        val layout: QuickRepliesLayout,
        /**
         * true: the composer is hidden while this message waits for a button. false: while the flow waits on it the user
         * may type too (the step's builder switch, SDK 1.0.4).
         */
        val inputDisabled: Boolean,
        /** A back button follows the others; it sends [ClientMessage.back]. */
        val allowBack: Boolean,
    ) : MessageContent

    /** [width] and [height] are null when unknown; otherwise the bubble reserves their ratio before loading. */
    data class Image(
        val url: String,
        val thumbUrl: String?,
        val width: Int?,
        val height: Int?,
        val caption: String?,
    ) : MessageContent

    data class File(
        val url: String,
        val name: String,
        /** Bytes. */
        val size: Long,
        val mime: String,
    ) : MessageContent

    /**
     * A voice message, or another recording both platforms play (AAC in MP4, MP3, WAV). Without [durationMs] the player
     * reads the length from the file; without [waveform] plain bars stand in for it.
     */
    data class Audio(
        val url: String,
        val mime: String,
        /** Bytes. */
        val size: Long,
        val durationMs: Long?,
        /** Loudness over the recording, 0–100 each, as the app that recorded it measured it (64 from the SDKs). */
        val waveform: List<Int>?,
        val caption: String?,
    ) : MessageContent

    /**
     * A place (SDK 1.0.8): the user's own, or one an operator sent from the panel, with the [label] of what they picked.
     * [mapUrl] is our server's picture of it, the point in the middle; null when there is none.
     */
    data class Location(
        val lat: Double,
        val lng: Double,
        /** Whole metres; null for a place picked on a map. */
        val accuracyM: Int?,
        val label: String?,
        val mapUrl: String?,
    ) : MessageContent

    /**
     * The bot or the AI asks where the user is (SDK 1.0.8): [text] like any other, with a button under it that opens the
     * sheet which sends the location.
     */
    data class LocationRequest(val text: String) : MessageContent

    /** [submitted] holds the sent values once the form is read-only, otherwise null. */
    data class Form(
        val text: String?,
        val formId: String,
        val fields: List<FormField>,
        val submitTitle: String,
        val submitted: Map<String, JsonElement>?,
    ) : MessageContent

    /** Centred grey text without a bubble. */
    data class System(
        val event: SystemEvent,
        val text: String,
        /** Queue position, for [SystemEvent.WaitingInQueue]. */
        val position: Int?,
    ) : MessageContent

    /** One card, or a carousel of several. */
    data class Card(val cards: List<CardItem>) : MessageContent

    data class Rating(
        val text: String,
        val scale: RatingScale,
        val comment: RatingComment,
        val submitted: Map<String, JsonElement>?,
    ) : MessageContent

    /**
     * A message deleted by the user or an operator (`content: {"type": "deleted"}`, SDK 1.0.7): its bubble says so, and
     * nothing can be done with it. The text and files are gone from the server too.
     */
    data object Deleted : MessageContent

    /**
     * A type this SDK does not know, or a known type whose content is broken. Shown with [Message.fallbackText];
     * [raw] is the `content` as received.
     */
    data class Unknown(val type: String, val raw: JsonElement) : MessageContent

    data class Button(
        val id: String,
        val title: String,
        /** Shown before the title, e.g. a flag emoji. */
        val icon: String?,
        /** Opaque: sent back as is in the button reply. */
        val payload: String,
    )

    enum class QuickRepliesLayout {
        /** Full-width buttons, one per row (the default). */
        VERTICAL,

        /** Short buttons side by side. */
        CHIPS,
    }

    data class FormField(
        val key: String,
        val type: FormFieldType,
        val label: String,
        val required: Boolean,
        val maxLength: Int?,
        /** ISO 3166 code for a phone field, e.g. "AZ". */
        val defaultCountry: String?,
        val placeholder: String?,
        /** The choices of a select field; empty for the other types. */
        val options: List<Option>,
    ) {
        data class Option(val value: String, val label: String)
    }

    /** A field type added after this SDK was built reads as [TEXT]. */
    enum class FormFieldType(internal val wire: String) {
        TEXT("text"),
        TEXTAREA("textarea"),
        PHONE("phone"),
        EMAIL("email"),
        NUMBER("number"),
        SELECT("select"),
        DATE("date"),
        ;

        internal companion object {
            fun from(wire: String): FormFieldType = entries.firstOrNull { it.wire == wire } ?: TEXT
        }
    }

    /** An event this SDK does not know is [Unknown] and is shown by its text alone. */
    sealed interface SystemEvent {
        data object OperatorJoined : SystemEvent
        data object AssignedToTeam : SystemEvent
        data object ConversationClosed : SystemEvent
        data object ConversationReopened : SystemEvent
        data object WaitingInQueue : SystemEvent
        data class Unknown(val raw: String) : SystemEvent
    }

    data class CardItem(
        val imageUrl: String?,
        val title: String,
        val subtitle: String?,
        val buttons: List<CardButton>,
    )

    /** Sends [payload] back as a button reply, or opens [url]; at least one is set. */
    data class CardButton(
        val id: String,
        val title: String,
        val payload: String?,
        val url: String?,
    )

    /** An unknown scale cannot be drawn, so it turns the whole content into [Unknown]. */
    enum class RatingScale(internal val wire: String) {
        EMOJI_5("emoji_5"),
        STAR_5("star_5"),
        ;

        internal companion object {
            fun from(wire: String): RatingScale? = entries.firstOrNull { it.wire == wire }
        }
    }

    /** Whether the rating asks for a comment: absent reads as [HIDDEN], an unknown value as [OPTIONAL]. */
    enum class RatingComment(internal val wire: String) {
        HIDDEN("none"),
        OPTIONAL("optional"),
        REQUIRED("required"),
        ;

        internal companion object {
            fun from(wire: String?): RatingComment =
                if (wire == null) HIDDEN else entries.firstOrNull { it.wire == wire } ?: OPTIONAL
        }
    }
}
