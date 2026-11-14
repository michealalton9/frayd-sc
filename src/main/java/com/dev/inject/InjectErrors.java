package com.dev.inject;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public final class InjectErrors {
	public static final String FILE = "inject-errors.log";
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private final Path folder;
	private final String action;
	private final StringBuilder text = new StringBuilder();
	private int count;

	public InjectErrors(Path folder, String action) {
		this.folder = folder;
		this.action = action;
	}

	public void add(String problem, Throwable error) {
		this.count++;
		this.text.append(problem).append(System.lineSeparator());
		if (error != null) {
			StringWriter trace = new StringWriter();
			error.printStackTrace(new PrintWriter(trace));
			this.text.append(trace).append(System.lineSeparator());
		}
	}

	public int count() {
		return this.count;
	}

	public void save() {
		if (this.count == 0) {
			return;
		}
		String entry = "=== " + this.action + " " + LocalDateTime.now().format(TIME) + " ===" + System.lineSeparator()
				+ this.text + System.lineSeparator();
		try {
			Files.createDirectories(this.folder);
			Files.writeString(this.folder.resolve(FILE), entry, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			System.err.print(entry);
		}
	}
}
