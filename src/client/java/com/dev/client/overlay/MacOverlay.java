package com.dev.client.overlay;

import com.dev.Frayd;
import com.dev.client.config.FraydPaths;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class MacOverlay {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String BINARY_RESOURCE = "/frayd/overlay/FraydOverlay";
	private static final int HEADER_SIZE = 64;
	private static final int MAGIC = 0x46525944;
	private static final int VERSION = 1;
	private static final VarHandle LONGS = MethodHandles.byteBufferViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN);

	private static Process process;
	private static Path framePath;
	private static RandomAccessFile file;
	private static FileChannel channel;
	private static MappedByteBuffer buffer;
	private static long sequence;
	private static boolean shutdownHookAdded;

	private MacOverlay() {
	}

	static boolean isSupported() {
		return MacOverlay.class.getResource(BINARY_RESOURCE) != null;
	}

	static boolean isRunning() {
		return process != null && process.isAlive();
	}

	static synchronized boolean start() {
		if (isRunning()) {
			return true;
		}
		if (!isSupported()) {
			return false;
		}
		try {
			Path binary = extractBinary();
			openFrameFile();
			long pid = ProcessHandle.current().pid();
			process = new ProcessBuilder(binary.toString(), framePath.toString(), String.valueOf(pid))
					.redirectErrorStream(true)
					.redirectOutput(ProcessBuilder.Redirect.DISCARD)
					.start();
			if (!shutdownHookAdded) {
				Runtime.getRuntime().addShutdownHook(new Thread(MacOverlay::stop, "Frayd overlay shutdown"));
				shutdownHookAdded = true;
			}
			return true;
		} catch (IOException e) {
			LOGGER.error("Couldn't start the Stream Bypass overlay", e);
			stop();
			return false;
		}
	}

	static synchronized void stop() {
		if (process != null) {
			process.destroy();
			process = null;
		}
		buffer = null;
		try {
			if (channel != null) {
				channel.close();
			}
			if (file != null) {
				file.close();
			}
			if (framePath != null) {
				Files.deleteIfExists(framePath);
			}
		} catch (IOException e) {
			LOGGER.warn("Couldn't clean up the Stream Bypass overlay file", e);
		}
		channel = null;
		file = null;
		framePath = null;
	}

	static synchronized void writeFrame(ByteBuffer pixels, int width, int height) {
		if (!isRunning() || buffer == null) {
			return;
		}
		int pixelBytes = width * height * 4;
		try {
			ensureCapacity(HEADER_SIZE + pixelBytes);
		} catch (IOException e) {
			LOGGER.error("Couldn't grow the Stream Bypass overlay file", e);
			return;
		}

		long writing = sequence + 1;
		LONGS.setRelease(buffer, 8, writing);
		VarHandle.storeStoreFence();

		buffer.putInt(16, width);
		buffer.putInt(20, height);
		writeWindowState();
		buffer.put(HEADER_SIZE, pixels, 0, pixelBytes);

		VarHandle.releaseFence();
		sequence = writing + 1;
		LONGS.setRelease(buffer, 8, sequence);
	}

	private static void writeWindowState() {
		Minecraft mc = Minecraft.getInstance();
		long handle = mc.getWindow().handle();
		int[] x = new int[1];
		int[] y = new int[1];
		int[] w = new int[1];
		int[] h = new int[1];
		GLFW.glfwGetWindowPos(handle, x, y);
		GLFW.glfwGetWindowSize(handle, w, h);
		boolean focused = GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
		buffer.putInt(24, x[0]);
		buffer.putInt(28, y[0]);
		buffer.putInt(32, w[0]);
		buffer.putInt(36, h[0]);
		buffer.putInt(40, focused && !mc.getWindow().isMinimized() ? 1 : 0);
	}

	private static Path extractBinary() throws IOException {
		Path binary = FraydPaths.folder().resolve("FraydOverlay");
		Files.createDirectories(binary.getParent());
		try (InputStream in = MacOverlay.class.getResourceAsStream(BINARY_RESOURCE)) {
			if (in == null) {
				throw new IOException("Overlay app missing from the jar");
			}
			Files.copy(in, binary, StandardCopyOption.REPLACE_EXISTING);
		}
		if (!binary.toFile().setExecutable(true)) {
			throw new IOException("Couldn't make the overlay app executable");
		}
		return binary;
	}

	private static void openFrameFile() throws IOException {
		framePath = Path.of(System.getProperty("java.io.tmpdir"), "frayd-overlay-" + ProcessHandle.current().pid() + ".bin");
		file = new RandomAccessFile(framePath.toFile(), "rw");
		file.setLength(HEADER_SIZE);
		channel = file.getChannel();
		buffer = channel.map(FileChannel.MapMode.READ_WRITE, 0, HEADER_SIZE);
		buffer.order(ByteOrder.LITTLE_ENDIAN);
		buffer.putInt(0, MAGIC);
		buffer.putInt(4, VERSION);
		sequence = 0;
		LONGS.setRelease(buffer, 8, sequence);
	}

	private static void ensureCapacity(int size) throws IOException {
		if (buffer.capacity() >= size) {
			return;
		}
		file.setLength(size);
		buffer = channel.map(FileChannel.MapMode.READ_WRITE, 0, size);
		buffer.order(ByteOrder.LITTLE_ENDIAN);
	}
}
