package com.dev.inject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class FrontApp {
	private static final String OS = System.getProperty("os.name").toLowerCase(Locale.ROOT);
	private static final boolean MAC = OS.contains("mac");
	private static final boolean WINDOWS = OS.contains("win");
	private static final boolean LINUX = OS.contains("linux");
	private static final Pattern PID = Pattern.compile("\"pid\"\\s*=\\s*(\\d+)");
	private static final Pattern ACTIVE_WINDOW = Pattern.compile("window id # (0x[0-9a-fA-F]+)");
	private static final Pattern WM_PID = Pattern.compile("_NET_WM_PID\\(CARDINAL\\) = (\\d+)");
	private static final String WATCHER = String.join("\n",
			"Add-Type -Namespace Frayd -Name Front -MemberDefinition '[DllImport(\"user32.dll\")] public static extern IntPtr GetForegroundWindow(); [DllImport(\"user32.dll\")] public static extern uint GetWindowThreadProcessId(IntPtr window, out uint pid);'",
			"$last = 0",
			"while (-not $parent.HasExited) {",
			"  $front = 0",
			"  [void][Frayd.Front]::GetWindowThreadProcessId([Frayd.Front]::GetForegroundWindow(), [ref]$front)",
			"  if ($front -ne $last) { [Console]::Out.WriteLine($front); [Console]::Out.Flush(); $last = $front }",
			"  Start-Sleep -Milliseconds 150",
			"}");
	private static volatile long windowsFront = -1;
	private static boolean started;
	private static Boolean xprop;

	private FrontApp() {
	}

	static boolean isSupported() {
		return MAC || WINDOWS || (LINUX && hasXprop());
	}

	private static synchronized boolean hasXprop() {
		if (xprop == null) {
			xprop = activeWindow() != null;
		}
		return xprop;
	}

	static synchronized void start() {
		if (!WINDOWS || started) {
			return;
		}
		started = true;
		long self = ProcessHandle.current().pid();
		PowerShell.watch("Frayd front window", WATCHER, line -> {
			try {
				long pid = Long.parseLong(line.trim());
				if (pid > 0 && pid != self) {
					windowsFront = pid;
				}
			} catch (NumberFormatException ignored) {
			}
		});
	}

	static long pid() {
		if (WINDOWS) {
			return windowsFront;
		}
		if (LINUX) {
			return hasXprop() ? linuxPid() : -1;
		}
		if (!MAC) {
			return -1;
		}
		try {
			String front = run("lsappinfo", "front").trim();
			if (front.isEmpty()) {
				return -1;
			}
			Matcher matcher = PID.matcher(run("lsappinfo", "info", "-only", "pid", front));
			return matcher.find() ? Long.parseLong(matcher.group(1)) : -1;
		} catch (IOException | InterruptedException e) {
			return -1;
		}
	}

	private static String activeWindow() {
		try {
			Matcher matcher = ACTIVE_WINDOW.matcher(run("xprop", "-root", "_NET_ACTIVE_WINDOW"));
			return matcher.find() ? matcher.group(1) : null;
		} catch (IOException | InterruptedException e) {
			return null;
		}
	}

	private static long linuxPid() {
		String window = activeWindow();
		if (window == null || Long.decode(window) == 0) {
			return -1;
		}
		try {
			Matcher matcher = WM_PID.matcher(run("xprop", "-id", window, "_NET_WM_PID"));
			return matcher.find() ? Long.parseLong(matcher.group(1)) : -1;
		} catch (IOException | InterruptedException | NumberFormatException e) {
			return -1;
		}
	}

	private static String run(String... command) throws IOException, InterruptedException {
		Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
		String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		process.waitFor(2, TimeUnit.SECONDS);
		return output;
	}
}
