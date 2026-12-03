#if canImport(SwiftUI) && canImport(UIKit)
import SwiftUI
import UIKit
import ImageIO
#if canImport(ClomniCore)
import ClomniProtocol
import ClomniCore
#endif
#if canImport(ClomniPresentation)
import ClomniPresentation
#endif

/// A picture of the panel's (logo, avatars, header picture) at the width this screen needs and as WebP, cached in
/// memory and on disk; `fallback` until it is here, and instead of it when it cannot come (`primary_soft`, or the
/// `placeholder` colour, unless a view is given). Never both: a logo with transparent parts shows what is behind it,
/// not a grey disc and an initial (CM-087). A kept picture is there in the first frame, offline too; only one that
/// came over the network fades in (DESIGN-PASS-3 C2).
struct RemoteImage<Fallback: View>: View {
    let url: URL
    let kind: ImageSizing.Kind
    let points: Double
    let theme: ClomniTheme
    var fit = false
    let fallback: Fallback
    @Environment(\.displayScale) private var scale
    @Environment(\.clomniLoadsRemoteImages) private var loadsImages
    @StateObject private var loader = ImageLoader()

    private var sized: URL {
        ImageSizing.url(url, kind: kind, points: points, scale: Double(scale))
    }

    var body: some View {
        let shown = loader.image ?? (loadsImages ? ImageCache.shared.kept(sized) : nil)
        ZStack {
            if let image = shown {
                Picture(image: image, fill: !fit)
                    .transition(.opacity)
            } else {
                fallback
            }
        }
        .animation(loader.fromNetwork ? .easeOut(duration: 0.2) : nil, value: shown != nil)
        .task(id: sized) {
            guard loadsImages else { return }
            await loader.load(sized)
        }
    }
}

extension RemoteImage where Fallback == Color {
    init(url: URL, kind: ImageSizing.Kind, points: Double, theme: ClomniTheme, fit: Bool = false,
         placeholder: Color? = nil) {
        self.init(url: url, kind: kind, points: points, theme: theme, fit: fit,
                  fallback: placeholder ?? theme.colors.primarySoft.color)
    }
}

@MainActor
final class ImageLoader: ObservableObject {
    @Published private(set) var image: UIImage?
    /// It did not load (no network, not found): the caller may show something else.
    @Published private(set) var failed = false
    /// It came over the network just now, so it fades in; a kept one is simply there.
    private(set) var fromNetwork = false

    func load(_ url: URL) async {
        if let kept = ImageCache.shared.kept(url) {
            image = kept
            failed = false
            return
        }
        let loaded = await ImageCache.shared.image(url)
        fromNetwork = loaded != nil
        image = loaded
        failed = loaded == nil
    }
}

/// A decoded picture, resizable: SwiftUI's `Image` for a still one, `AnimatedImage` for a GIF, which SwiftUI's
/// `Image` would show as its first frame only (SDK 1.0.8). `fill` crops it to its frame, else it fits inside.
struct Picture: View {
    let image: UIImage
    var fill = true

    var body: some View {
        if image.images != nil {
            AnimatedImage(image: image, contentMode: fill ? .scaleAspectFill : .scaleAspectFit)
        } else {
            Image(uiImage: image)
                .resizable()
                .aspectRatio(contentMode: fill ? .fill : .fit)
        }
    }
}

/// An animated `UIImage` (a GIF's frames, `ImageDecoding`) in a `UIImageView`, which plays it. It takes the frame
/// SwiftUI gives it, whatever the picture's own size.
struct AnimatedImage: UIViewRepresentable {
    let image: UIImage
    var contentMode: UIView.ContentMode = .scaleAspectFill

    func makeUIView(context: Context) -> UIImageView {
        let view = FlexibleImageView()
        view.clipsToBounds = true
        view.isAccessibilityElement = false
        for axis in [NSLayoutConstraint.Axis.horizontal, .vertical] {
            view.setContentHuggingPriority(.defaultLow, for: axis)
            view.setContentCompressionResistancePriority(.defaultLow, for: axis)
        }
        return view
    }

    func updateUIView(_ view: UIImageView, context: Context) {
        view.contentMode = contentMode
        if view.image !== image { view.image = image }
        if !view.isAnimating { view.startAnimating() }
    }

    /// No size of its own: the picture's would push SwiftUI's layout.
    final class FlexibleImageView: UIImageView {
        override var intrinsicContentSize: CGSize {
            CGSize(width: UIView.noIntrinsicMetric, height: UIView.noIntrinsicMetric)
        }
    }
}

/// Bytes to a picture (SDK 1.0.8): a GIF (its data starts with "GIF8") of more than one frame becomes an animated
/// `UIImage`, its frames and their delays read with ImageIO; anything else is `UIImage(data:)`, as before.
enum ImageDecoding {
    /// A browser's rule: a frame delay under 20 ms is played as 100 ms.
    static let shortestDelay = 0.02
    static let defaultDelay = 0.1

    static func image(_ data: Data) -> UIImage? {
        if isGIF(data), let animated = animatedGIF(data) { return animated }
        return UIImage(data: data)
    }

    static func isGIF(_ data: Data) -> Bool {
        data.prefix(4).elementsEqual("GIF8".utf8)
    }

    /// nil for a GIF of one frame (a still picture) or one ImageIO cannot read.
    static func animatedGIF(_ data: Data) -> UIImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        let count = CGImageSourceGetCount(source)
        guard count > 1 else { return nil }
        var frames: [UIImage] = []
        var duration = 0.0
        for index in 0..<count {
            guard let frame = CGImageSourceCreateImageAtIndex(source, index, nil) else { continue }
            frames.append(UIImage(cgImage: frame))
            duration += delay(source, index)
        }
        guard frames.count > 1 else { return frames.first }
        return UIImage.animatedImage(with: frames, duration: duration)
    }

    /// The frame's delay in seconds: the unclamped one when there is one, else the clamped one; `defaultDelay` when it
    /// is missing or shorter than `shortestDelay`.
    static func delay(_ source: CGImageSource, _ index: Int) -> Double {
        let properties = CGImageSourceCopyPropertiesAtIndex(source, index, nil) as? [CFString: Any]
        let gif = properties?[kCGImagePropertyGIFDictionary] as? [CFString: Any]
        let delay = (gif?[kCGImagePropertyGIFUnclampedDelayTime] as? Double) ?? (gif?[kCGImagePropertyGIFDelayTime] as? Double)
        guard let delay, delay >= shortestDelay else { return defaultDelay }
        return delay
    }

    /// Bytes a decoded picture holds in memory, every frame of an animated one: the memory cache's cost.
    static func cost(_ image: UIImage) -> Int {
        let frames = max(image.images?.count ?? 1, 1)
        let pixels = image.size.width * image.scale * image.size.height * image.scale
        return frames * Int(pixels) * 4
    }
}

/// Decoded pictures in memory, their files in a disk cache of their own (not the app's URLCache). A panel picture's
/// URL changes with its version, so a kept copy is the picture: it is shown without asking the server, offline too,
/// whatever the response's cache headers said. A GIF is kept as its bytes on disk and its frames in memory
/// (`ImageDecoding`), so it moves wherever it is shown: the conversation, the viewer, the news, a picture in a text.
final class ImageCache: @unchecked Sendable {
    static let shared = ImageCache()

    private let memory = NSCache<NSURL, UIImage>()
    private let disk: URLCache
    private let session: URLSession

    private init() {
        let directory = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first?
            .appendingPathComponent("ClomniImages", isDirectory: true)
        disk = URLCache(memoryCapacity: 4 * 1024 * 1024, diskCapacity: 50 * 1024 * 1024, directory: directory)
        let configuration = URLSessionConfiguration.default
        configuration.urlCache = disk
        configuration.requestCachePolicy = .returnCacheDataElseLoad
        session = URLSession(configuration: configuration)
        memory.countLimit = 100
        // A GIF's frames weigh a lot more than one picture: memory is bounded by bytes too.
        memory.totalCostLimit = 96 * 1024 * 1024
    }

    /// Keeps a picture for its URL (the tests' pictures, with no network).
    func keep(_ image: UIImage, for url: URL) {
        memory.setObject(image, forKey: url as NSURL, cost: ImageDecoding.cost(image))
    }

    /// The picture if it is kept, in memory or on disk; nothing is asked of the network.
    func kept(_ url: URL) -> UIImage? {
        if let image = memory.object(forKey: url as NSURL) { return image }
        guard let data = disk.cachedResponse(for: URLRequest(url: url))?.data, let image = ImageDecoding.image(data) else {
            return nil
        }
        memory.setObject(image, forKey: url as NSURL, cost: ImageDecoding.cost(image))
        return image
    }

    func image(_ url: URL) async -> UIImage? {
        if let image = kept(url) { return image }
        guard let (data, response) = try? await session.data(from: url),
              (response as? HTTPURLResponse)?.statusCode ?? 200 < 400,
              let image = ImageDecoding.image(data) else { return nil }
        disk.storeCachedResponse(CachedURLResponse(response: response, data: data, storagePolicy: .allowed),
                                 for: URLRequest(url: url))
        memory.setObject(image, forKey: url as NSURL, cost: ImageDecoding.cost(image))
        return image
    }
}
#endif
