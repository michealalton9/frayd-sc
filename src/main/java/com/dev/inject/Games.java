package com.dev.inject;

import com.sun.tools.attach.VirtualMachine;
import com.sun.tools.attach.VirtualMachineDescriptor;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class Games {
	private static final String FABRIC_MAIN = "net.fabricmc.loader.impl.launch.knot.KnotClient";
	private static final String STATE_PROPERTY = "frayd.injected";
	private static final String STATUS_PROPERTY = "frayd.status";
	private static final boolean WINDOWS = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
	private static final long CHECK_TIMEOUT_MILLIS = 1500;
	private static final Duration STARTUP_GRACE = Duration.ofSeconds(5);
	private static final ExecutorService ATTACH = Executors.newCachedThreadPool(runnable -> {
		Thread thread = new Thread(runnable, "Frayd attach");
		thread.setDaemon(true);
		return thread;
	});
	private static final Map<Long, Future<Boolean>> CHECKS = new ConcurrentHashMap<>();
	private static final Map<Long, Boolean> INJECTED = new ConcurrentHashMap<>();

	private Games() {
	}

	static List<Game> find() {
		Map<Long, String> commands = new LinkedHashMap<>();
		long self = ProcessHandle.current().pid();
		for (VirtualMachineDescriptor descriptor : VirtualMachine.list()) {
			if (descriptor.displayName().contains(FABRIC_MAIN)) {
				commands.put(Long.parseLong(descriptor.id()), descriptor.displayName());
			}
		}
		if (WINDOWS) {
			WindowsProcesses.commandLines().forEach((pid, command) -> {
				if (command.contains(FABRIC_MAIN) && ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false)) {
					commands.put(pid, command);
				}
			});
		} else {
			ProcessHandle.allProcesses().forEach(process -> {
				Optional<String> command = process.info().commandLine();
				if (command.isPresent() && command.get().contains(FABRIC_MAIN)) {
					commands.putIfAbsent(process.pid(), command.get());
				}
			});
		}
		commands.remove(self);
		CHECKS.keySet().retainAll(commands.keySet());
		INJECTED.keySet().retainAll(commands.keySet());
		List<Game> games = new ArrayList<>();
		commands.forEach((pid, command) -> {
			Optional<String[]> args = ProcessHandle.of(pid).flatMap(process -> process.info().arguments());
			games.add(new Game(pid, argument(args, command, "--username", "Minecraft"), instance(argument(args, command, "--gameDir", "")),
					argument(args, command, "--version", ""), false));
		});
		return games;
	}

	static boolean isInjected(Game game) {
		long pid = game.pid();
		Optional<Instant> start = ProcessHandle.of(pid).flatMap(process -> process.info().startInstant());
		if (start.isPresent() && start.get().plus(STARTUP_GRACE).isAfter(Instant.now())) {
			return false;
		}
		Future<Boolean> check = CHECKS.computeIfAbsent(pid, key -> ATTACH.submit(() -> readInjected(key)));
		try {
			boolean injected = check.get(CHECK_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
			CHECKS.remove(pid, check);
			INJECTED.put(pid, injected);
			return injected;
		} catch (TimeoutException e) {
			return INJECTED.getOrDefault(pid, false);
		} catch (ExecutionException e) {
			CHECKS.remove(pid, check);
			return false;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

	private static boolean readInjected(long pid) throws Exception {
		VirtualMachine vm = VirtualMachine.attach(Long.toString(pid));
		try {
			return Boolean.parseBoolean(vm.getSystemProperties().getProperty(STATE_PROPERTY, "false"));
		} finally {
			vm.detach();
		}
	}

	static String run(Game game, String command, Path folder, Path jar) throws Exception {
		VirtualMachine vm;
		try {
			vm = VirtualMachine.attach(Long.toString(game.pid()));
		} catch (Exception e) {
			throw new Exception(explain(e), e);
		}
		try {
			vm.loadAgent(jar.toString(), command + "\n" + folder + "\n" + jar);
			return vm.getSystemProperties().getProperty(STATUS_PROPERTY, "Done.");
		} finally {
			vm.detach();
		}
	}

	private static String explain(Exception e) {
		String message = String.valueOf(e.getMessage());
		String lower = message.toLowerCase(Locale.ROOT);
		if (lower.contains("access is denied") || lower.contains("insufficient privileges")) {
			return "Windows blocked access to the game. Run the injector the same way as the game (both as administrator, or neither).";
		}
		return message;
	}

	private static String argument(Optional<String[]> args, String command, String name, String fallback) {
		if (args.isPresent()) {
			String[] parts = args.get();
			for (int i = 0; i < parts.length - 1; i++) {
				if (parts[i].equals(name)) {
					return parts[i + 1];
				}
			}
			return fallback;
		}
		String marker = " " + name + " ";
		int start = command.indexOf(marker);
		if (start < 0) {
			return fallback;
		}
		start += marker.length();
		int end = command.indexOf(" --", start);
		String value = (end < 0 ? command.substring(start) : command.substring(start, end)).trim();
		if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
			value = value.substring(1, value.length() - 1);
		}
		return value;
	}

	private static String instance(String gameDir) {
		if (gameDir.isEmpty()) {
			return "";
		}
		try {
			Path name = Path.of(gameDir).getFileName();
			return name == null ? gameDir : name.toString();
		} catch (InvalidPathException e) {
			return gameDir;
		}
	}
}
