package com.dev.inject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.function.Consumer;

final class PowerShell {
	private PowerShell() {
	}

	static boolean watch(String name, String script, Consumer<String> lines) {
		String full = String.join("\n",
				"[Console]::OutputEncoding = [System.Text.Encoding]::UTF8",
				"$parent = Get-Process -Id " + ProcessHandle.current().pid(),
				script);
		String encoded = Base64.getEncoder().encodeToString(full.getBytes(StandardCharsets.UTF_16LE));
		Process process;
		try {
			process = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded)
					.redirectError(ProcessBuilder.Redirect.DISCARD)
					.start();
			process.getOutputStream().close();
		} catch (IOException e) {
			return false;
		}
		Runtime.getRuntime().addShutdownHook(new Thread(process::destroy));
		Thread reader = new Thread(() -> {
			try (BufferedReader output = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = output.readLine()) != null) {
					lines.accept(line);
				}
			} catch (IOException ignored) {
			}
		}, name);
		reader.setDaemon(true);
		reader.start();
		return true;
	}
}
