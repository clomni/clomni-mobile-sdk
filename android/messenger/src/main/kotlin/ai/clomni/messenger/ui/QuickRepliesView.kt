package ai.clomni.messenger.ui

import ai.clomni.messenger.R
import ai.clomni.messenger.presentation.ChatItem
import ai.clomni.messenger.presentation.ClomniTheme
import ai.clomni.messenger.presentation.QuickReplyBlock
import ai.clomni.messenger.presentation.ReplyButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * The live step's choices (DESIGN-PASS-3 A3): capsules side by side, wrapping, aligned to the end, 8 apart both ways,
 * 12 under the last message; then a grey "← Geri". New ones come 150 ms after their message, all at once in one 180 ms
 * fade, no stagger (G2). A tap is a light tick; then all of them, the chosen one too, fade out and fold their height away in
 * [CHOICE_FOLD_MS] (only fade with the system's animations off), and the choice comes in as the user's message after
 * that ([folded] already: drawn folded).
 */
@Composable
internal fun QuickRepliesView(block: QuickReplyBlock, theme: ClomniTheme, folded: Boolean = false, tap: (String) -> Unit) {
    var chosen by remember(block.messageId) { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current
    val arriving = LocalArriving.current
    val choose = { id: String ->
        if (chosen == null) {
            chosen = id
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            tap(id)
        }
    }
    val buttons = block.buttons + listOfNotNull(block.back)
    val still = reduceMotion()
    val fold = tween<IntSize>(CHOICE_FOLD_MS, easing = Motion.EmphasizedAccelerate)
    AnimatedVisibility(
        !folded && chosen == null,
        enter = EnterTransition.None,
        exit = if (still) fadeOut(tween(CHOICE_FOLD_MS)) else fadeOut(tween(CHOICE_FOLD_MS)) + shrinkVertically(fold, Alignment.Top),
    ) {
        Choices(buttons, block, theme, arriving, chosen == null, choose)
    }
}

/**
 * «Məkanımı göndər» under the message that asks for the location (SDK 1.0.8): a choice like the others, with the pin
 * before its word. A tap only opens the sheet, so it stays until the location, or anything else, is sent.
 */
@Composable
internal fun LocationAskView(item: ChatItem.LocationAskItem, theme: ClomniTheme, open: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(Modifier.fillMaxWidth().padding(top = 12.dp), Alignment.CenterEnd) {
        Box(Modifier.fillMaxWidth(0.85f).entrance(LocalArriving.current, 0f, 1f, 180, 150), Alignment.CenterEnd) {
            Pill(ReplyButton(item.id, item.title, item.title), false, theme, enabled = true, R.drawable.clomni_ic_location) {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                open()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(
    buttons: List<ReplyButton>,
    block: QuickReplyBlock,
    theme: ClomniTheme,
    arriving: Boolean,
    enabled: Boolean,
    choose: (String) -> Unit,
) {
    Box(Modifier.fillMaxWidth().padding(top = 12.dp), Alignment.CenterEnd) {
        // Side by side, each as wide as its text, wrapping to the next line; a long choice wraps inside 85% of the width.
        FlowRow(
            Modifier.fillMaxWidth(0.85f).entrance(arriving, 0f, 1f, 180, 150),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            buttons.forEach { button -> Pill(button, button === block.back, theme, enabled, choose = choose) }
        }
    }
}

/** How long the choices take to fade and fold away after a tap, before the user's message comes in. */
internal const val CHOICE_FOLD_MS = 120

/**
 * A capsule: at least 44 high, white (surface in dark) with a 1.5 dp border in the text colour at 18% (24% in dark),
 * 20 to its sides and 10 above and below, text 16 regular that wraps and is never cut, an [icon] of 16 before it or
 * none; pressed, the text colour at 6%. Its tap target reaches 48 dp.
 */
@Composable
private fun Pill(
    button: ReplyButton,
    isBack: Boolean,
    theme: ClomniTheme,
    enabled: Boolean,
    icon: Int? = null,
    choose: (String) -> Unit,
) {
    val shape = RoundedCornerShape(50)
    val reach = 2.dp
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val still = reduceMotion()
    val squeeze by animateFloatAsState(if (pressed && !still) 0.96f else 1f, Motion.press(), label = "press")
    val text = theme.colors.textPrimary.color
    val fill = when {
        pressed -> text.copy(alpha = 0.06f)
        theme.isDark -> theme.colors.surface.color
        else -> theme.colors.background.color
    }
    val target = Modifier.bleed(vertical = reach).let {
        if (enabled) {
            it.clickable(interaction, indication = null, role = Role.Button) { choose(button.id) }
                .clearAndSetSemantics { contentDescription = button.accessibilityLabel }
        } else {
            it
        }
    }
    Box(
        target.padding(vertical = reach).graphicsLayer {
            scaleX = squeeze
            scaleY = squeeze
        },
    ) {
        Box(
            Modifier.heightIn(min = 44.dp)
                .clip(shape)
                .background(fill)
                .border(1.5.dp, text.copy(alpha = if (theme.isDark) 0.24f else 0.18f), shape)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                icon?.let { Icon(it, theme.colors.textPrimary, 16.dp) }
                BasicText(
                    button.title,
                    style = clomniText(16f, if (isBack) theme.colors.textSecondary else theme.colors.textPrimary, lineHeight = 1.3f)
                        .copy(textAlign = TextAlign.Start),
                )
            }
        }
    }
}
