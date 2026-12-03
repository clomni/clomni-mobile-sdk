package ai.clomni.messenger.ui

import ai.clomni.messenger.presentation.ClomniTheme
import ai.clomni.messenger.presentation.HomeScreen
import ai.clomni.messenger.presentation.ImageSizing
import ai.clomni.messenger.presentation.NewsListScreen
import ai.clomni.messenger.presentation.NewsScreen
import ai.clomni.messenger.presentation.RichText
import ai.clomni.messenger.presentation.TextRun
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter

/**
 * A news item on Home (DESIGN-PASS-2, news): its picture on top at 16:9 (radius 12) when it has one, the title 16
 * semibold and the short text 14 grey, two lines each. A tap opens the item.
 */
@Composable
internal fun NewsCardView(card: HomeScreen.NewsCard, theme: ClomniTheme, open: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clomniCard(theme, card.accessibilityLabel) { open(card.id) }) {
        card.imageUrl?.let { url ->
            RemoteImage(
                url,
                ImageSizing.Kind.HEADER,
                LocalConfiguration.current.screenWidthDp.toFloat(),
                theme.colors.surface.color,
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.height(12.dp))
        }
        BasicText(
            card.title,
            style = clomniText(16f, theme.colors.textPrimary, FontWeight.SemiBold, lineHeight = 1.3f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        card.summary?.let {
            BasicText(
                it,
                Modifier.padding(top = 4.dp),
                style = clomniText(14f, theme.colors.textSecondary, lineHeight = 1.4f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * All the news (Home's "Hamısı", the News tab): the list's bar with "Xəbərlər", then every item as Home's card draws it,
 * 12 apart on the canvas. A tab's own screen ([tab]) has no back arrow.
 */
@Composable
internal fun NewsListView(screen: NewsListScreen, theme: ClomniTheme, actions: MessengerActions, tab: Boolean = false) {
    Column(Modifier.fillMaxSize().background(theme.colors.canvas.color)) {
        val scroll = rememberScrollState()
        TopBar(screen.backLabel, actions.back, screen.closeLabel, actions.close, theme, scrolled = scroll.value > 0, showsBack = !tab) {
            TopBarTitle(screen.title, theme)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(ClomniTheme.Space.l.dp),
            verticalArrangement = Arrangement.spacedBy(ClomniTheme.Space.m.dp),
        ) {
            for (item in screen.items) NewsCardView(item, theme, actions.openNews)
        }
    }
}

/**
 * "Hamısı" (see_all) under a Home card: the brand colour, 14 medium, at the end; a 48 dp target that lays out like
 * its line.
 */
@Composable
internal fun SeeAllLink(label: String, theme: ClomniTheme, open: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), Alignment.CenterEnd) {
        BasicText(
            label,
            Modifier.bleed(vertical = 14.dp).heightIn(min = 48.dp).button(label, RoundedCornerShape(8.dp), onClick = open)
                .padding(horizontal = 8.dp, vertical = 14.dp),
            style = clomniText(ClomniTheme.FontSize.text, theme.colors.primaryText, FontWeight.Medium),
        )
    }
}

/**
 * A news item's own screen: back and ✕ on top, then its picture, the title 24 bold, the date 13, the text (contract
 * 1.0.8 B: headings, paragraphs with bold, italic and links, bullet and numbered lists, pictures; [RichTextView]) and
 * its button. The button's link goes through the app's `Clomni.onLink`; without one the system opens it. A picture of
 * the text opens full screen, as one in the conversation does.
 */
@Composable
internal fun NewsView(screen: NewsScreen, theme: ClomniTheme, back: () -> Unit, close: () -> Unit, openLink: (String) -> Unit) {
    var fullScreen by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(theme.colors.background.color)) {
        val scroll = rememberScrollState()
        TopBar(screen.backLabel, back, screen.closeLabel, close, theme, scrolled = scroll.value > 0)
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        ) {
            screen.imageUrl?.let { url ->
                RemoteImage(
                    url,
                    ImageSizing.Kind.HEADER,
                    LocalConfiguration.current.screenWidthDp.toFloat(),
                    theme.colors.surface.color,
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)),
                )
                Spacer(Modifier.height(20.dp))
            }
            BasicText(
                screen.title,
                Modifier.semantics { heading() },
                style = clomniText(24f, theme.colors.textPrimary, FontWeight.Bold, lineHeight = 1.25f, letterSpacing = -0.2f),
            )
            screen.date?.let {
                BasicText(it, Modifier.padding(top = 8.dp), style = clomniText(13f, theme.colors.textSecondary))
            }
            RichTextView(screen.blocks, screen.pictureLabel, theme, Modifier.padding(top = 16.dp)) { fullScreen = it }
            screen.button?.let { button ->
                Spacer(Modifier.height(24.dp))
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                        .background(theme.colors.primary.color).button(button.text, RoundedCornerShape(24.dp)) { openLink(button.url) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    Alignment.Center,
                ) {
                    BasicText(
                        button.text,
                        style = clomniText(16f, theme.colors.onPrimary, FontWeight.SemiBold).copy(textAlign = TextAlign.Center),
                    )
                }
            }
        }
    }
    fullScreen?.let { url -> FullScreenImage(url, screen.closeLabel) { fullScreen = null } }
}

/**
 * A news item's text or an FAQ answer, a line a block (contract 1.0.8 B), each [RichText.Placed.spaceAbove] under the
 * one before: a heading 18 bold, a paragraph 16, a bullet or a number as written before its item, and a picture the
 * text's width ([RichPicture]). [pictureLabel] is read for a picture the panel gave no description.
 */
@Composable
internal fun RichTextView(
    blocks: List<RichText.Placed>,
    pictureLabel: String,
    theme: ClomniTheme,
    modifier: Modifier = Modifier,
    openPicture: (String) -> Unit,
) {
    val body = clomniText(16f, theme.colors.textPrimary, lineHeight = 1.5f)
    Column(modifier.fillMaxWidth()) {
        for (placed in blocks) {
            val top = Modifier.padding(top = placed.spaceAbove.dp)
            when (val block = placed.block) {
                is RichText.Block.Paragraph -> BasicText(attributedText(block.runs, theme.colors.primaryText), top, style = body)
                is RichText.Block.Heading -> BasicText(
                    attributedText(block.runs, theme.colors.primaryText),
                    top.semantics { heading() },
                    style = clomniText(18f, theme.colors.textPrimary, FontWeight.Bold, lineHeight = 1.35f),
                )
                is RichText.Block.Bullet -> ListItem("•", block.runs, theme, body, top, readMark = false)
                is RichText.Block.Numbered -> ListItem(block.number, block.runs, theme, body, top, readMark = true)
                is RichText.Block.Picture -> RichPicture(block, pictureLabel, theme, top, openPicture)
            }
        }
    }
}

/** A list's item: its mark (the bullet, unread by TalkBack; or the number as written), 8 dp, the item's text. */
@Composable
private fun ListItem(mark: String, runs: List<TextRun>, theme: ClomniTheme, style: TextStyle, modifier: Modifier, readMark: Boolean) {
    Row(modifier) {
        BasicText(mark, if (readMark) Modifier else Modifier.clearAndSetSemantics {}, style = style)
        Spacer(Modifier.width(8.dp))
        BasicText(attributedText(runs, theme.colors.primaryText), style = style)
    }
}

/**
 * A picture of the text (contract 1.0.8 B): the text's width, as high as its own ratio makes it (at most 1.5 times
 * the width), radius 12, primary_soft until it is here (16:9 then). A GIF moves. TalkBack reads its description, and a
 * tap opens it full screen.
 */
@Composable
private fun RichPicture(picture: RichText.Block.Picture, label: String, theme: ClomniTheme, modifier: Modifier, open: (String) -> Unit) {
    val shape = RoundedCornerShape(ClomniTheme.Radius.card.dp)
    val described = picture.alt.ifBlank { label }
    val preview = LocalPreviewImages.current[picture.url]
    // Previews and screenshot tests load nothing (and have no loader to load with).
    val painter = if (preview == null && !LocalInspectionMode.current) {
        rememberAsyncImagePainter(picture.url, ClomniImages.loader(LocalContext.current))
    } else {
        null
    }
    val size = preview?.let { Size(it.width.toFloat(), it.height.toFloat()) }
        ?: (painter?.state as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize
    val ratio = RichText.pictureRatio(size?.width, size?.height)
    Box(
        modifier.fillMaxWidth().aspectRatio(ratio).clip(shape).background(theme.colors.primarySoft.color)
            .clickable(interactionSource = null, indication = ShapedIndication(shape), role = Role.Image) { open(picture.url) }
            .clearAndSetSemantics {
                contentDescription = described
                role = Role.Image
            },
    ) {
        when {
            preview != null -> Image(preview, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            painter != null -> Image(painter, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
