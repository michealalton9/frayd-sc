package com.dev.inject;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

final class WindowsProcesses {
	private static final String END = "END";
	private static final long FIRST_WAIT_SECONDS = 5;
	private static final String SCRIPT = String.join("\n",
			"while (-not $parent.HasExited) {",
			"  Get-CimInstance Win32_Process -Filter \"Name = 'java.exe' or Name = 'javaw.exe'\" | ForEach-Object { [Console]::Out.WriteLine([string]$_.ProcessId + \"`t\" + $_.CommandLine) }",
			"  [Console]::Out.WriteLine('" + END + "')",
			"  [Console]::Out.Flush()",
			"  Start-Sleep -Seconds 2",
			"}");
	private static final CountDownLatch FIRST = new CountDownLatch(1);
	private static volatile Map<Long, String> latest = Map.of();
	private static Map<Long, String> building = new HashMap<>();
	private static boolean started;

	private WindowsProcesses() {
	}

	static synchronized void start() {
		if (started) {
			return;
		}
		started = true;
		if (!PowerShell.watch("Frayd processes", SCRIPT, WindowsProcesses::line)) {
			FIRST.countDown();
		}
	}

	static Map<Long, String> commandLines() {
		start();
		try {
			FIRST.await(FIRST_WAIT_SECONDS, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return latest;
	}

	private static void line(String line) {
		if (line.equals(END)) {
			latest = Map.copyOf(building);
			building = new HashMap<>();
			FIRST.countDown();
			return;
		}
		int tab = line.indexOf('\t');
		if (tab <= 0 || tab == line.length() - 1) {
			return;
		}
		try {
			building.put(Long.parseLong(line.substring(0, tab).trim()), line.substring(tab + 1));
		} catch (NumberFormatException ignored) {
		}
	}
}
