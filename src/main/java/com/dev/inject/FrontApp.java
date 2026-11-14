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
	private static final Pattern PID = Pattern.compile("\"pid\"\\s*=\\s*(\\d+)");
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

	private FrontApp() {
	}

	static boolean isSupported() {
		return MAC || WINDOWS;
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

	private static String run(String... command) throws IOException, InterruptedException {
		Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
		String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		process.waitFor(2, TimeUnit.SECONDS);
		return output;
	}
}
