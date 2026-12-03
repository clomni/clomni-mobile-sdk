package ai.clomni.messenger.presentation

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * A news item's text and an FAQ answer (contract 1.0.8 B): the light markdown of messages ([LimitedMarkdown]), one line
 * a block. `## text` is a heading, `- text` (or `* text`) a bullet, `1. text` (any number, a dot, a space) a numbered
 * item with its number as written, `![alt](https://…)` alone on its line a picture, anything else a paragraph. An
 * empty line is a gap. Unknown syntax is plain text. The same rules as the iOS SDK.
 */
internal object RichText {
    sealed interface Block {
        data class Paragraph(val runs: List<TextRun>) : Block

        /** Bold, 18; a heading for TalkBack. */
        data class Heading(val runs: List<TextRun>) : Block

        data class Bullet(val runs: List<TextRun>) : Block

        /** [number] as written, with its dot: "1.", "12.". */
        data class Numbered(val number: String, val runs: List<TextRun>) : Block

        /** [url] as it is loaded ([pictureUrl]); [alt] is what TalkBack reads, empty when the panel gave none. */
        data class Picture(val url: String, val alt: String) : Block
    }

    /** A block and the room above it, dp. */
    data class Placed(val block: Block, val spaceAbove: Int)

    /** Between two blocks, as between paragraphs before 1.0.8. */
    const val LINE = 12

    /** Between two items of a list. */
    const val LIST = 6

    /** After an empty line, and above a heading. */
    const val GAP = 20

    /** A picture is at most this many times as high as it is wide. */
    const val MAX_PICTURE_RATIO = 1.5f

    /** Until a picture is here: 16:9, as the news cover. */
    const val PLACEHOLDER_RATIO = 16f / 9f

    /** The width our images endpoint is asked for. */
    const val PICTURE_WIDTH = 1080

    private val PICTURE = Regex("""^!\[([^\]\n]*)]\((\S+)\)$""")
    private val NUMBERED = Regex("""^(\d+)\. (.*)$""")

    fun parse(markdown: String): List<Placed> {
        val placed = mutableListOf<Placed>()
        var gap = false
        for (raw in markdown.lines()) {
            val block = block(raw.trim())
            if (block == null) {
                gap = true
                continue
            }
            val previous = placed.lastOrNull()?.block
            val space = when {
                previous == null -> 0
                gap || block is Block.Heading -> GAP
                previous.isListItem && block.isListItem -> LIST
                else -> LINE
            }
            placed += Placed(block, space)
            gap = false
        }
        return placed
    }

    /** The text as the FAQ's search reads it: no pictures, no markers, a line each. */
    fun plainText(markdown: String): String =
        parse(markdown).mapNotNull { placed ->
            when (val block = placed.block) {
                is Block.Paragraph -> block.runs
                is Block.Heading -> block.runs
                is Block.Bullet -> block.runs
                is Block.Numbered -> block.runs
                is Block.Picture -> null
            }?.joinToString("") { it.text }
        }.joinToString("\n")

    /**
     * The address a picture is loaded from: an https one only; ours (`…/images/img_…`, the panel's uploads) at
     * [PICTURE_WIDTH] wide, any other as it is. Null for anything else.
     */
    fun pictureUrl(target: String): String? {
        val url = target.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return null
        val segments = url.pathSegments
        val ours = segments.size >= 2 && segments[segments.size - 2] == "images" && segments.last().startsWith("img_")
        if (!ours) return target
        return url.newBuilder().removeAllQueryParameters("w").addQueryParameter("w", PICTURE_WIDTH.toString()).build().toString()
    }

    /** Width over height for a picture of [width] x [height] px: its own, no higher than [MAX_PICTURE_RATIO]. */
    fun pictureRatio(width: Float?, height: Float?): Float {
        if (width == null || height == null || !(width > 0f) || !(height > 0f) || width.isInfinite() || height.isInfinite()) {
            return PLACEHOLDER_RATIO
        }
        return maxOf(width / height, 1f / MAX_PICTURE_RATIO)
    }

    private val Block.isListItem get() = this is Block.Bullet || this is Block.Numbered

    /** A line's block; null for an empty line, or one that leaves nothing to show. */
    private fun block(line: String): Block? {
        if (line.isEmpty()) return null
        PICTURE.matchEntire(line)?.let { match ->
            return pictureUrl(match.groupValues[2])?.let { Block.Picture(it, match.groupValues[1].trim()) }
        }
        val block = when {
            line.startsWith("## ") -> Block.Heading(LimitedMarkdown.parse(line.drop(3).trim()))
            line.startsWith("- ") || line.startsWith("* ") -> Block.Bullet(LimitedMarkdown.parse(line.drop(2).trim()))
            else -> NUMBERED.matchEntire(line)?.let { Block.Numbered("${it.groupValues[1]}.", LimitedMarkdown.parse(it.groupValues[2].trim())) }
                ?: Block.Paragraph(LimitedMarkdown.parse(line))
        }
        val runs = when (block) {
            is Block.Paragraph -> block.runs
            is Block.Heading -> block.runs
            is Block.Bullet -> block.runs
            is Block.Numbered -> block.runs
            is Block.Picture -> return block
        }
        return block.takeIf { runs.any { it.text.isNotBlank() } }
    }
}
