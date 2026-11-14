package com.dev.inject;

import net.fabricmc.loader.impl.launch.FabricLauncherBase;

import java.lang.instrument.Instrumentation;
import java.nio.file.Path;

public final class FraydAgent {
	public static final String INJECT = "inject";
	public static final String UNINJECT = "uninject";
	private static final String JAR_PROPERTY = "frayd.jar";
	private static final String STATUS_PROPERTY = "frayd.status";
	private static final String INJECTED = "com.dev.client.inject.Injected";

	private FraydAgent() {
	}

	public static void agentmain(String args, Instrumentation inst) {
		String[] parts = args.split("\n", -1);
		try {
			if (parts[0].equals(INJECT)) {
				String jar = parts[2];
				if (!jar.equals(System.getProperty(JAR_PROPERTY))) {
					FabricLauncherBase.getLauncher().addToClassPath(Path.of(jar));
					System.setProperty(JAR_PROPERTY, jar);
				}
				injected().getMethod("inject", Instrumentation.class, String.class, String.class).invoke(null, inst, parts[1], jar);
			} else if (parts[0].equals(UNINJECT)) {
				injected().getMethod("uninject").invoke(null);
			}
		} catch (Throwable e) {
			Throwable cause = e.getCause() != null ? e.getCause() : e;
			System.setProperty(STATUS_PROPERTY, "Failed: " + cause + ", see " + InjectErrors.FILE + " in the Frayd folder.");
			if (parts.length > 1 && !parts[1].isEmpty()) {
				InjectErrors errors = new InjectErrors(Path.of(parts[1]), parts[0].equals(UNINJECT) ? "Uninject" : "Inject");
				errors.add("The agent failed", cause);
				errors.save();
			} else {
				cause.printStackTrace();
			}
		}
	}

	private static Class<?> injected() throws ClassNotFoundException {
		return Class.forName(INJECTED, true, FabricLauncherBase.getLauncher().getTargetClassLoader());
	}
}
