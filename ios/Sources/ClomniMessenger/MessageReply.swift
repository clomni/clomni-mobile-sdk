#if canImport(SwiftUI) && canImport(UIKit)
import SwiftUI
import UIKit
#if canImport(ClomniPresentation)
import ClomniPresentation
#endif

// DESIGN-PASS-3 F2: answering a message. A swipe to the right or "Cavabla" in the long-press menu quotes it over the
// field; the bubble shows the server's quote at its top, and a tap on it scrolls to the quoted message.

/// Who wrote the quoted message (semibold) over its excerpt, as one text.
private func quoteText(_ quote: Bubble.Quote, excerpt: Color) -> Text {
    let line = Text(quote.excerpt).foregroundColor(excerpt)
    return quote.author.isEmpty ? line : Text(quote.author).fontWeight(.semibold) + Text(verbatim: "\n") + line
}

/// Inside the bubble, at its top: who wrote the quoted message and two lines of it, on the text colour at 6% (radius
/// 10); a quoted location with its map at the end. On the user's brand-coloured bubble the "text" is the colour on it,
/// so its tint is a little stronger there.
struct QuoteBlock: View {
    static let mapWidth: CGFloat = 72
    let quote: Bubble.Quote
    let ink: Color
    let outgoing: Bool
    let theme: ClomniTheme
    /// As wide as it may be, not as its words are (`quotedOver`).
    var fills = false
    let jump: (String) -> Void

    var body: some View {
        let card = RoundedRectangle(cornerRadius: 10, style: .continuous)
        Button { jump(quote.messageId) } label: {
            quoteText(quote, excerpt: ink.opacity(outgoing ? 0.85 : 0.7))
                .clomniFont(13, relativeTo: .footnote)
                .foregroundStyle(ink)
                .lineLimit(quote.author.isEmpty ? 2 : 3)
                .multilineTextAlignment(.leading)
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .padding(.trailing, quote.place == nil ? 0 : Self.mapWidth)
                .frame(minWidth: 48, maxWidth: fills ? .infinity : nil, minHeight: quote.place == nil ? nil : 52,
                       alignment: .leading)
                .overlay(alignment: .trailing) {
                    if let place = quote.place { PlaceThumb(place: place, theme: theme).frame(width: Self.mapWidth) }
                }
                .background(ink.opacity(outgoing ? 0.16 : 0.06))
                .clipShape(card)
                .contentShape(card)
        }
        .buttonStyle(PlainButtonStyle())
        .accessibilityLabel(Text(verbatim: "\(quote.author): \(quote.excerpt)"))
    }
}

extension View {
    /// This view with the quote it answers over it, the quote as wide as the wider of the two. SwiftUI has no "as wide as
    /// my sibling": a hidden copy of the quote keeps its room, and the one that shows is laid over the whole. `width`
    /// is this view's own when it has one: the quote then wraps to it.
    func quotedOver(_ quote: QuoteBlock, inset: CGFloat = 0, width: CGFloat? = nil) -> some View {
        var wide = quote
        wide.fills = true
        return VStack(alignment: .leading, spacing: 4) {
            quote.padding(inset).frame(maxWidth: width).hidden().accessibilityHidden(true)
            self
        }
        .overlay(alignment: .top) { wide.padding(inset) }
    }
}

/// Over the field while answering: the brand's 3 pt line, who wrote it (13 semibold), one line of it, and ✕.
struct QuoteStrip: View {
    let quote: Bubble.Quote
    let cancelLabel: String
    let theme: ClomniTheme
    let cancel: () -> Void

    var body: some View {
        HStack(spacing: 0) {
            quoteText(quote, excerpt: theme.colors.textSecondary.color)
                .clomniFont(13, relativeTo: .footnote)
                .foregroundStyle(theme.colors.textPrimary.color)
                .lineLimit(2)
                .padding(.leading, 13)
                .frame(maxWidth: .infinity, alignment: .leading)
                .overlay(alignment: .leading) { Rectangle().fill(theme.colors.primary.color).frame(width: 3) }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(Text(verbatim: "\(quote.author): \(quote.excerpt)"))
            if let place = quote.place {
                PlaceThumb(place: place, theme: theme)
                    .frame(width: 56, height: 40)
                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                    .padding(.leading, 8)
            }
            Button(action: cancel) {
                Image(systemName: "xmark")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(theme.colors.textSecondary.color)
                    .frame(width: CGFloat(ClomniTheme.Size.touchTarget), height: CGFloat(ClomniTheme.Size.touchTarget))
            }
            .buttonStyle(PressShapeStyle(shape: Circle()))
            .accessibilityLabel(Text(cancelLabel))
        }
    }
}

/// The reply arrow behind a swiped bubble: it fades and grows in as the drag nears the threshold.
struct ReplyArrow: View {
    let pulled: CGFloat
    /// The user's own message (`ReplySwipe`): its shorter threshold.
    var outgoing = false
    let theme: ClomniTheme

    var body: some View {
        let progress = min(max(pulled / ReplySwipe.threshold(outgoing: outgoing), 0), 1)
        Image(systemName: "arrowshape.turn.up.left.fill")
            .font(.system(size: 12, weight: .semibold))
            .foregroundStyle(theme.colors.textSecondary.color)
            .frame(width: 28, height: 28)
            .background(Circle().fill(theme.colors.surface.color))
            .scaleEffect(0.6 + 0.4 * progress)
            .opacity(progress)
            .accessibilityHidden(true)
    }
}

/// A drag to the right answers the message: the row follows the finger (with some resistance), a light tick at the
/// threshold, and it springs back. A drag that starts vertical stays the list's: on iOS 18+ through UIKit's pan, which
/// fails at once for it (`SidewaysPan`, CM-342); before that SwiftUI's simultaneous drag leaves the list its scrolling.
/// The user's own messages (`outgoing`), at the right edge, answer at a shorter drag (`ReplySwipe`, CM-346 § 5.3).
struct SwipeToReply: ViewModifier {
    let enabled: Bool
    var outgoing = false
    @Binding var pulled: CGFloat
    let reply: () -> Void
    @State private var horizontal: Bool?

    @ViewBuilder
    func body(content: Content) -> some View {
        #if compiler(>=6.0)
        if #available(iOS 18.0, *) {
            content
                .offset(x: pulled)
                .gesture(SidewaysPan(rightOnly: true, enabled: enabled,
                                     changed: { translation, _ in follow(translation) },
                                     ended: { finished in ended(answers: finished) }))
        } else {
            legacy(content)
        }
        #else
        legacy(content)
        #endif
    }

    private func legacy(_ content: Content) -> some View {
        content
            .offset(x: pulled)
            .simultaneousGesture(DragGesture(minimumDistance: 12).onChanged(changed).onEnded { _ in
                ended(answers: horizontal == true)
                horizontal = nil
            }, including: enabled ? .all : .subviews)
    }

    private func changed(_ value: DragGesture.Value) {
        let move = value.translation
        if horizontal == nil { horizontal = move.width > abs(move.height) }
        guard horizontal == true else { return }
        follow(move.width)
    }

    /// The row `translation` to the right of where it was, with resistance.
    private func follow(_ translation: CGFloat) {
        let before = pulled, threshold = ReplySwipe.threshold(outgoing: outgoing)
        pulled = ReplySwipe.pulled(translation, outgoing: outgoing)
        if before < threshold, pulled >= threshold { Haptics.light() }
    }

    private func ended(answers: Bool) {
        if answers, pulled >= ReplySwipe.threshold(outgoing: outgoing) { reply() }
        withAnimation(.spring(response: 0.28, dampingFraction: 0.7)) { pulled = 0 }
    }
}

/// A long press: "Cavabla" (while there is a composer), "Kopyala" (when there is text) and "Sil" (the user's own message
/// while the conversation is open, SDK 1.0.7), which asks first. VoiceOver has the same as actions of the bubble. A
/// deleted message has none of them.
struct MessageMenu: ViewModifier {
    let bubble: Bubble
    let actions: ChatActions

    private var replyId: String? { bubble.replyable ? bubble.messageId : nil }

    @ViewBuilder
    func body(content: Content) -> some View {
        if replyId == nil && bubble.copyText == nil && bubble.deleteId == nil {
            content
        } else {
            content
                .contextMenu {
                    if let replyId { Button(actions.replyLabel) { actions.reply(replyId) } }
                    if let text = bubble.copyText { Button(actions.copyLabel) { UIPasteboard.general.string = text } }
                    if let deleteId = bubble.deleteId {
                        Button(role: .destructive) { actions.delete(deleteId) } label: { Text(actions.deleteLabel) }
                    }
                }
                .modifier(NamedAction(name: actions.replyLabel, run: replyId.map { id in { actions.reply(id) } }))
                .modifier(NamedAction(name: actions.copyLabel,
                                      run: bubble.copyText.map { text in { UIPasteboard.general.string = text } }))
                .modifier(NamedAction(name: actions.deleteLabel, run: bubble.deleteId.map { id in { actions.delete(id) } }))
        }
    }
}

/// A VoiceOver action, when there is one to run.
private struct NamedAction: ViewModifier {
    let name: String
    let run: (() -> Void)?

    @ViewBuilder
    func body(content: Content) -> some View {
        if let run { content.accessibilityAction(named: Text(name), run) } else { content }
    }
}

/// The light tick of a swipe's threshold and of a choice (M5).
enum Haptics {
    @MainActor static func light() {
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
    }
}
#endif
