package com.dev.client.module.render;

import com.mojang.logging.LogUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

final class StructureData {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static CompletableFuture<StructureData> loading;

	private final RegistryAccess access;
	private final WorldDimensions dimensions;
	private final StructureTemplateManager templates;

	private StructureData() throws Exception {
		MultiPackResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(ServerPacksSource.createVanillaPackSource()));
		LayeredRegistryAccess<RegistryLayer> layers = RegistryLayer.createRegistryAccess();
		List<Registry.PendingTags<?>> tags = TagLoader.loadTagsForExistingRegistries(resources, layers.getLayer(RegistryLayer.STATIC));
		List<HolderLookup.RegistryLookup<?>> context = TagLoader.buildUpdatedLookups(layers.getAccessForLoading(RegistryLayer.WORLDGEN), tags);
		RegistryAccess.Frozen worldgen = RegistryDataLoader.load(resources, context, RegistryDataLoader.WORLDGEN_REGISTRIES);
		this.access = layers.replaceFrom(RegistryLayer.WORLDGEN, worldgen).compositeAccess();
		this.dimensions = worldgen.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).value().createWorldDimensions();
		Path folder = Files.createTempDirectory("frayd-structures");
		LevelStorageSource.LevelStorageAccess storage = LevelStorageSource.createDefault(folder).createAccess("structures");
		this.templates = new StructureTemplateManager(resources, storage, DataFixers.getDataFixer(), this.access.lookupOrThrow(Registries.BLOCK));
	}

	static synchronized CompletableFuture<StructureData> get(Executor executor) {
		if (loading == null || loading.isCompletedExceptionally()) {
			loading = CompletableFuture.supplyAsync(() -> {
				try {
					return new StructureData();
				} catch (Exception e) {
					LOGGER.error("Frayd: StructureESP couldn't load vanilla world generation data", e);
					throw new IllegalStateException(e);
				}
			}, executor);
		}
		return loading;
	}

	RegistryAccess access() {
		return this.access;
	}

	WorldDimensions dimensions() {
		return this.dimensions;
	}

	StructureTemplateManager templates() {
		return this.templates;
	}
}
