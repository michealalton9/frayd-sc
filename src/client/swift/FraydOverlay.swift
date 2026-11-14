import Cocoa
import Darwin

let headerSize = 64
let magic: Int32 = 0x46525944

final class OverlayWindow: NSPanel {
	convenience init() {
		self.init(contentRect: NSRect(x: 0, y: 0, width: 100, height: 100),
		          styleMask: [.borderless, .nonactivatingPanel],
		          backing: .buffered,
		          defer: false)
		isOpaque = false
		backgroundColor = .clear
		hasShadow = false
		level = .floating
		collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary, .stationary, .ignoresCycle]
		ignoresMouseEvents = true
		sharingType = .none
		isReleasedWhenClosed = false

		let view = NSView(frame: NSRect(x: 0, y: 0, width: 100, height: 100))
		view.wantsLayer = true
		view.layer?.contentsGravity = .resize
		view.autoresizingMask = [.width, .height]
		contentView = view
	}

	override var canBecomeKey: Bool { false }
	override var canBecomeMain: Bool { false }
}

final class FrameReader {
	private let path: String
	private var fd: Int32 = -1
	private var mapped: UnsafeMutableRawPointer?
	private var mappedSize = 0
	private var lastSequence: Int64 = -1
	private var pixels: [UInt8] = []

	init(path: String) {
		self.path = path
	}

	struct Frame {
		let image: CGImage?
		let windowRect: NSRect
		let visible: Bool
	}

	func poll() -> Frame? {
		guard remapIfNeeded(), let base = mapped else { return nil }
		guard base.load(fromByteOffset: 0, as: Int32.self) == magic else { return nil }

		let sequence = base.load(fromByteOffset: 8, as: Int64.self)
		if sequence & 1 == 1 || sequence == lastSequence { return nil }
		OSMemoryBarrier()

		let width = Int(base.load(fromByteOffset: 16, as: Int32.self))
		let height = Int(base.load(fromByteOffset: 20, as: Int32.self))
		let rect = NSRect(x: CGFloat(base.load(fromByteOffset: 24, as: Int32.self)),
		                  y: CGFloat(base.load(fromByteOffset: 28, as: Int32.self)),
		                  width: CGFloat(base.load(fromByteOffset: 32, as: Int32.self)),
		                  height: CGFloat(base.load(fromByteOffset: 36, as: Int32.self)))
		let visible = base.load(fromByteOffset: 40, as: Int32.self) == 1
		let rowBytes = width * 4
		let byteCount = rowBytes * height
		guard width > 0, height > 0, headerSize + byteCount <= mappedSize else { return nil }

		if pixels.count != byteCount {
			pixels = [UInt8](repeating: 0, count: byteCount)
		}
		pixels.withUnsafeMutableBytes { destination in
			let source = base.advanced(by: headerSize)
			for row in 0..<height {
				memcpy(destination.baseAddress!.advanced(by: row * rowBytes),
				       source.advanced(by: (height - 1 - row) * rowBytes),
				       rowBytes)
			}
		}

		OSMemoryBarrier()
		if base.load(fromByteOffset: 8, as: Int64.self) != sequence { return nil }
		lastSequence = sequence

		let data = Data(pixels) as CFData
		guard let provider = CGDataProvider(data: data) else { return nil }
		let image = CGImage(width: width, height: height, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: rowBytes,
		                    space: CGColorSpace(name: CGColorSpace.sRGB)!,
		                    bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.premultipliedLast.rawValue),
		                    provider: provider, decode: nil, shouldInterpolate: false, intent: .defaultIntent)
		return Frame(image: image, windowRect: rect, visible: visible)
	}

	private func remapIfNeeded() -> Bool {
		if fd < 0 {
			fd = open(path, O_RDONLY)
			if fd < 0 { return false }
		}
		var info = stat()
		guard fstat(fd, &info) == 0 else { return false }
		let size = Int(info.st_size)
		if size < headerSize { return false }
		if mapped == nil || size > mappedSize {
			if let old = mapped { munmap(old, mappedSize) }
			let pointer = mmap(nil, size, PROT_READ, MAP_SHARED, fd, 0)
			if pointer == MAP_FAILED {
				mapped = nil
				return false
			}
			mapped = pointer
			mappedSize = size
		}
		return true
	}
}

final class AppDelegate: NSObject, NSApplicationDelegate {
	private let reader: FrameReader
	private let parentPid: pid_t
	private var window: OverlayWindow!
	private var timer: Timer?

	init(path: String, parentPid: pid_t) {
		self.reader = FrameReader(path: path)
		self.parentPid = parentPid
	}

	func applicationDidFinishLaunching(_ notification: Notification) {
		NSApp.setActivationPolicy(.accessory)
		window = OverlayWindow()
		timer = Timer.scheduledTimer(withTimeInterval: 1.0 / 120.0, repeats: true) { [weak self] _ in
			self?.tick()
		}
		RunLoop.main.add(timer!, forMode: .common)
	}

	func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool {
		false
	}

	private func tick() {
		if kill(parentPid, 0) != 0 {
			NSApp.terminate(nil)
			return
		}
		guard let frame = reader.poll() else { return }

		let mainHeight = NSScreen.screens.first?.frame.height ?? 0
		let target = NSRect(x: frame.windowRect.minX,
		                    y: mainHeight - frame.windowRect.minY - frame.windowRect.height,
		                    width: frame.windowRect.width,
		                    height: frame.windowRect.height)
		if window.frame != target {
			window.setFrame(target, display: false)
		}

		CATransaction.begin()
		CATransaction.setDisableActions(true)
		window.contentView?.layer?.contents = frame.image
		CATransaction.commit()

		if frame.visible {
			if !window.isVisible { window.orderFrontRegardless() }
		} else if window.isVisible {
			window.orderOut(nil)
		}
	}
}

let arguments = CommandLine.arguments
guard arguments.count >= 3, let parentPid = pid_t(arguments[2]) else {
	FileHandle.standardError.write("Usage: FraydOverlay <frame file> <minecraft pid>\n".data(using: .utf8)!)
	exit(1)
}

let app = NSApplication.shared
let delegate = AppDelegate(path: arguments[1], parentPid: parentPid)
app.delegate = delegate
app.run()
