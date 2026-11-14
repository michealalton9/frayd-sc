package com.dev.client.inject;

import com.dev.Frayd;
import com.dev.client.FraydClient;
import com.dev.client.config.FraydConfig;
import com.dev.client.config.FraydPaths;
import com.dev.client.hook.Access;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.inject.InjectErrors;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public final class Injected {
	public static final String STATE_PROPERTY = "frayd.injected";
	public static final String STATUS_PROPERTY = "frayd.status";
	private static final long WAIT_SECONDS = 30;
	private static volatile boolean active;
	private static Instrumentation instrumentation;
	private static Patcher patcher;

	private Injected() {
	}

	public static boolean isActive() {
		return active;
	}

	public static String inject(Instrumentation inst, String folder, String jar) {
		if (FabricLoader.getInstance().isModLoaded(Frayd.MOD_ID)) {
			return report("Frayd is installed as a mod in this game, remove it from the mods folder to inject.");
		}
		InjectErrors errors = new InjectErrors(Path.of(folder), "Inject");
		return onRenderThread(() -> start(inst, Path.of(folder), Path.of(jar), errors), errors);
	}

	public static String uninject() {
		InjectErrors errors = new InjectErrors(FraydPaths.folder(), "Uninject");
		return onRenderThread(() -> stop(errors), errors);
	}

	private static String onRenderThread(Supplier<String> task, InjectErrors errors) {
		try {
			return Minecraft.getInstance().submit(task).get(WAIT_SECONDS, TimeUnit.SECONDS);
		} catch (Exception e) {
			errors.add("Frayd didn't finish on the render thread", e);
			errors.save();
			return report("Failed: " + e + seeFile());
		}
	}

	private static String start(Instrumentation inst, Path folder, Path jar, InjectErrors errors) {
		if (active) {
			return report("Already injected.");
		}
		try {
			MethodHandles.lookup().ensureInitialized(Access.class);
		} catch (Throwable e) {
			errors.add("Frayd couldn't find the game's methods", e);
			errors.save();
			Throwable cause = e.getCause() != null ? e.getCause() : e;
			return report("Failed: couldn't find the game's methods (" + cause + "), restart the game before trying again" + seeFile());
		}
		instrumentation = inst;
		FraydPaths.useFolder(folder);
		patcher = new Patcher(Patches.all());
		inst.addTransformer(patcher, true);
		retransform(errors);
		for (String missing : patcher.missing()) {
			errors.add("Patch matched nothing: " + missing, null);
		}
		FraydClient.start();
		active = true;
		try {
			FraydResources.add(Minecraft.getInstance(), jar);
		} catch (Exception e) {
			errors.add("Frayd couldn't add its resources", e);
		}
		Frayd.LOGGER.info("jindected WOAH WOAH WOAH");
		errors.save();
		return report(errors.count() == 0 ? "Injected." : "Injected with " + errors.count() + " problem(s)" + seeFile());
	}

	private static String stop(InjectErrors errors) {
		if (!active) {
			return report("Not injected.");
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen != null && mc.screen.getClass().getName().startsWith("com.dev.")) {
			mc.setScreen(null);
		}
		FraydConfig.save();
		for (Module module : ModuleManager.all()) {
			module.setEnabled(false);
		}
		FraydClient.stop();
		active = false;
		instrumentation.removeTransformer(patcher);
		retransform(errors);
		HudElementRegistry.removeElement(Frayd.id("hud"));
		removePipelines(errors);
		FraydResources.remove(mc);
		errors.save();
		return report(errors.count() == 0 ? "Uninjected." : "Uninjected with " + errors.count() + " problem(s)" + seeFile());
	}

	private static void retransform(InjectErrors errors) {
		for (Class<?> target : patcher.targets()) {
			try {
				instrumentation.retransformClasses(target);
			} catch (Throwable e) {
				errors.add("Frayd couldn't retransform " + target.getName(), e);
			}
		}
		patcher.takeFailures().forEach((className, e) -> errors.add("Frayd couldn't patch " + className, e));
	}

	private static String seeFile() {
		return ", see " + InjectErrors.FILE + " in the Frayd folder.";
	}

	@SuppressWarnings("unchecked")
	private static void removePipelines(InjectErrors errors) {
		try {
			MethodHandle getter = Names.getter(RenderPipelines.class, "PIPELINES_BY_LOCATION");
			Map<Identifier, RenderPipeline> pipelines = (Map<Identifier, RenderPipeline>) getter.invoke();
			pipelines.keySet().removeIf(id -> id.getNamespace().equals(Frayd.MOD_ID));
		} catch (Throwable e) {
			errors.add("Frayd couldn't remove its render pipelines", e);
		}
	}

	private static String report(String status) {
		System.setProperty(STATE_PROPERTY, Boolean.toString(active));
		System.setProperty(STATUS_PROPERTY, status);
		return status;
	}
}
