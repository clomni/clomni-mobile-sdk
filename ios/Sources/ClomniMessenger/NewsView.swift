#if canImport(SwiftUI) && canImport(UIKit)
import SwiftUI
#if canImport(ClomniCore)
import ClomniProtocol
import ClomniCore
#endif
#if canImport(ClomniPresentation)
import ClomniPresentation
#endif

/// Home's news card: each item with its 16:9 cover (radius 12) when it has one, the title 16 semibold on two lines
/// and the summary 14 on two lines; a tap opens the item. "Hamısı" under them when the card does not hold them all
/// (SDK 1.0.7). The news list draws all of them in one card.
struct NewsCardView: View {
    let card: HomeScreen.NewsCard
    let theme: ClomniTheme
    let open: (String) -> Void
    var seeAll: () -> Void = {}

    var body: some View {
        VStack(alignment: .leading, spacing: CGFloat(ClomniTheme.Space.xxl)) {
            ForEach(card.items) { item in
                Button {
                    open(item.id)
                } label: {
                    VStack(alignment: .leading, spacing: CGFloat(ClomniTheme.Space.s)) {
                        if let image = item.imageUrl {
                            Color.clear
                                .aspectRatio(16 / 9, contentMode: .fit)
                                .overlay(RemoteImage(url: image, kind: .header, points: 360, theme: theme))
                                .clipShape(RoundedRectangle(cornerRadius: CGFloat(ClomniTheme.Radius.card),
                                                            style: .continuous))
                        }
                        Text(item.title)
                            .clomniFont(16, .semibold, relativeTo: .headline)
                            .foregroundStyle(theme.colors.textPrimary.color)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                        if let summary = item.summary {
                            Text(summary)
                                .clomniFont(ClomniTheme.FontSize.text, relativeTo: .subheadline)
                                .foregroundStyle(theme.colors.textSecondary.color)
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .buttonStyle(SoftPressStyle())
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(Text(item.accessibilityLabel))
                .accessibilityAddTraits(.isButton)
            }
            if let label = card.seeAll {
                SeeAllLink(label: label, theme: theme, action: seeAll)
            }
        }
        .clomniCard(theme)
    }
}

/// "Hamısı" at the bottom of a Home card: 14 semibold in the text colour with a small chevron, its own 44 pt target.
struct SeeAllLink: View {
    let label: String
    let theme: ClomniTheme
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: CGFloat(ClomniTheme.Space.xs)) {
                Text(label)
                    .clomniFont(ClomniTheme.FontSize.text, .semibold, relativeTo: .subheadline)
                    .foregroundStyle(theme.colors.textPrimary.color)
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(theme.colors.textSecondary.color)
                    .accessibilityHidden(true)
                Spacer(minLength: 0)
            }
            .frame(minHeight: CGFloat(ClomniTheme.Size.touchTarget))
            .contentShape(Rectangle())
        }
        .buttonStyle(SoftPressStyle())
        .padding(.vertical, -CGFloat(ClomniTheme.Space.m))
        .accessibilityAddTraits(.isButton)
    }
}

/// Every published news item (SDK 1.0.7), from Home's "Hamısı" or the news tab: the bar with "Xəbərlər", the items as
/// Home's card draws them; a tap opens one.
struct NewsListView: View {
    let screen: NewsListScreen
    let theme: ClomniTheme
    let actions: MessengerActions
    /// The news tab's list: no back, the tab bar under it.
    var isTab = false

    var body: some View {
        VStack(spacing: 0) {
            MessagesTitleBar(title: screen.title, closeLabel: screen.closeLabel, backLabel: screen.backLabel,
                             theme: theme, back: isTab ? nil : actions.back, close: actions.close)
            ScrollView {
                if !screen.items.isEmpty {
                    NewsCardView(card: screen.card, theme: theme, open: actions.openNews)
                        .padding(CGFloat(ClomniTheme.Space.l))
                }
            }
            .entryGate(ready: !screen.loading, background: theme.colors.canvas.color, theme: theme,
                       label: screen.loadingLabel)
        }
        .background(theme.colors.canvas.color.ignoresSafeArea())
        .messengerTabBar(isTab ? screen.tabBar : nil, selected: .news, theme: theme, select: actions.selectTab)
    }
}

/// A news item (DESIGN-PASS-2 "Xəbərlər"): the cover, the title 24 bold, the date 13, the text (contract 1.0.8 B:
/// headings, paragraphs, lists and pictures; `RichTextView`), and the button, whose link goes to the app's `onLink` (the
/// system opens it without one). A picture of the text opens full screen.
struct NewsScreenView: View {
    @ObservedObject var model: MessengerModel
    let id: String
    let coordinator: MessengerCoordinator
    /// An FAQ answer (SDK 1.0.7): the question as the title, the answer as the text; reported as faq_opened.
    var faqAnswer = false
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.clomniThemeOverride) private var themeOverride
    @Environment(\.openURL) private var openURL
    /// A picture of the text, open full screen (SDK 1.0.8), as one in the conversation opens.
    @State private var fullScreenImage: ImageURL?

    private var theme: ClomniTheme {
        ClomniTheme.make(config: model.config, systemIsDark: colorScheme == .dark, override: themeOverride)
    }

    var body: some View {
        let article = faqAnswer ? model.controller.faqAnswer(id) : model.controller.article(id)
        let loading = article == nil && (faqAnswer ? model.faq.loading : model.newsList.loading)
        VStack(spacing: 0) {
            ScreenBar(closeLabel: article?.closeLabel ?? model.home.header.closeLabel, theme: theme,
                      close: { coordinator.dismiss() }) {
                CircleBackButton(label: article?.backLabel ?? "", theme: theme, action: { coordinator.back() })
            }
            .background(theme.colors.background.color.ignoresSafeArea(edges: .top))
            // Behind the entry's spinner while it is not here yet (CM-346 § 5.1).
            ZStack {
                if let article {
                    ScrollView {
                        content(article)
                            .padding(.horizontal, CGFloat(ClomniTheme.Size.barEdge))
                            .padding(.bottom, CGFloat(ClomniTheme.Space.xxxl))
                    }
                    .task {
                        if faqAnswer { await model.controller.faqOpened(id) } else { await model.controller.opened(article) }
                    }
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .entryGate(ready: !loading, background: theme.colors.background.color, theme: theme,
                       label: model.newsList.loadingLabel)
        }
        .background(theme.colors.background.color.ignoresSafeArea())
        .dynamicTypeSize(...DynamicTypeSize.accessibility3)
        .fullScreenCover(item: $fullScreenImage) { image in
            FullScreenImage(url: image.url, closeLabel: article?.closeLabel ?? model.home.header.closeLabel, theme: theme) {
                fullScreenImage = nil
            }
        }
    }

    private func content(_ article: NewsArticle) -> some View {
        VStack(alignment: .leading, spacing: CGFloat(ClomniTheme.Space.l)) {
            if let image = article.imageUrl {
                Color.clear
                    .aspectRatio(16 / 9, contentMode: .fit)
                    .overlay(RemoteImage(url: image, kind: .header, points: 390, theme: theme))
                    .clipShape(RoundedRectangle(cornerRadius: CGFloat(ClomniTheme.Radius.card), style: .continuous))
                    .accessibilityHidden(true)
            }
            VStack(alignment: .leading, spacing: CGFloat(ClomniTheme.Space.xxs)) {
                Text(article.title)
                    .clomniFont(24, .bold, relativeTo: .title)
                    .foregroundStyle(theme.colors.textPrimary.color)
                    .accessibilityAddTraits(.isHeader)
                if !article.date.isEmpty {
                    Text(article.date)
                        .clomniFont(13, relativeTo: .footnote)
                        .foregroundStyle(theme.colors.textSecondary.color)
                }
            }
            RichTextView(blocks: article.blocks, pictureLabel: article.pictureLabel, theme: theme) { url in
                fullScreenImage = ImageURL(url: url)
            }
            if let button = article.button {
                Button {
                    if let link = ClomniShared.state.read({ $0.events.link }) {
                        link(button.url)
                    } else {
                        openURL(button.url)
                    }
                } label: {
                    Text(button.text)
                        .clomniFont(ClomniTheme.FontSize.brand, .semibold, relativeTo: .headline)
                        .foregroundStyle(theme.colors.onPrimary.color)
                        .frame(maxWidth: .infinity, minHeight: 48)
                        .background(RoundedRectangle(cornerRadius: CGFloat(ClomniTheme.Radius.card), style: .continuous)
                            .fill(theme.colors.primary.color))
                }
                .buttonStyle(SoftPressStyle())
                .padding(.top, CGFloat(ClomniTheme.Space.s))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// A news item's text or an FAQ answer, a line a block (contract 1.0.8 B), each `spaceAbove` under the one before: a
/// heading 18 bold, a paragraph 16, a bullet or a number as written before its item, and a picture the text's width
/// (`RichPictureView`). `pictureLabel` is read for a picture the panel gave no description.
struct RichTextView: View {
    let blocks: [RichText.Placed]
    let pictureLabel: String
    let theme: ClomniTheme
    let openPicture: (URL) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(blocks.enumerated()), id: \.offset) { _, placed in
                block(placed.block)
                    .padding(.top, CGFloat(placed.spaceAbove))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder
    private func block(_ block: RichText.Block) -> some View {
        switch block {
        case .paragraph(let runs):
            Text(attributedText(runs))
                .clomniFont(16, relativeTo: .body)
                .foregroundStyle(theme.colors.textPrimary.color)
                .tint(theme.colors.primary.color)
                .fixedSize(horizontal: false, vertical: true)
        case .heading(let runs):
            Text(attributedText(runs))
                .clomniFont(18, .bold, relativeTo: .title3)
                .foregroundStyle(theme.colors.textPrimary.color)
                .tint(theme.colors.primary.color)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
        case .bullet(let runs):
            item(mark: "•", runs: runs, readMark: false)
        case .numbered(let number, let runs):
            item(mark: number, runs: runs, readMark: true)
        case .picture(let url, let alt):
            RichPictureView(url: url, label: alt.isEmpty ? pictureLabel : alt, theme: theme) { openPicture(url) }
        }
    }

    /// A list's item: its mark (the bullet, unread by VoiceOver; or the number as written), 8 pt, the item's text.
    private func item(mark: String, runs: [TextRun], readMark: Bool) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: CGFloat(ClomniTheme.Space.s)) {
            Text(verbatim: mark).accessibilityHidden(!readMark)
            Text(attributedText(runs))
                .fixedSize(horizontal: false, vertical: true)
        }
        .clomniFont(16, relativeTo: .body)
        .foregroundStyle(theme.colors.textPrimary.color)
        .tint(theme.colors.primary.color)
    }
}

/// A picture of the text (contract 1.0.8 B): the text's width, as high as its own ratio makes it (at most 1.5 times
/// the width), radius 12, primary_soft until it is here (16:9 then). A GIF moves. VoiceOver reads its description, and
/// a tap opens it full screen.
struct RichPictureView: View {
    let url: URL
    let label: String
    let theme: ClomniTheme
    let open: () -> Void
    @Environment(\.clomniLoadsRemoteImages) private var loadsImages
    @StateObject private var loader = ImageLoader()

    var body: some View {
        let shown = loader.image ?? (loadsImages ? ImageCache.shared.kept(url) : nil)
        let ratio = RichText.pictureRatio(width: shown.map { Double($0.size.width) }, height: shown.map { Double($0.size.height) })
        Button(action: open) {
            Color.clear
                .aspectRatio(CGFloat(ratio), contentMode: .fit)
                .frame(maxWidth: .infinity)
                .overlay {
                    if let shown { Picture(image: shown) }
                }
                .background(theme.colors.primarySoft.color)
                .clipShape(RoundedRectangle(cornerRadius: CGFloat(ClomniTheme.Radius.card), style: .continuous))
                .contentShape(Rectangle())
        }
        .buttonStyle(SoftPressStyle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(label))
        .accessibilityAddTraits([.isImage, .isButton])
        .task(id: url) {
            guard loadsImages else { return }
            await loader.load(url)
        }
    }
}
#endif
