package com.dev.client.inject;

import com.dev.Frayd;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.flag.FeatureFlagSet;

import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

final class FraydResources {
	private static final MethodHandle SOURCES = Names.getter(PackRepository.class, "sources");
	private static final MethodHandle SET_SOURCES = Names.setter(PackRepository.class, "sources");
	private static FileSystem jar;
	private static RepositorySource source;

	private FraydResources() {
	}

	static CompletableFuture<Void> add(Minecraft mc, Path jarPath) throws IOException {
		jar = FileSystems.newFileSystem(jarPath);
		PackLocationInfo info = new PackLocationInfo(Frayd.MOD_ID, Component.literal("Frayd"), PackSource.BUILT_IN, Optional.empty());
		Pack pack = new Pack(info, new PathPackResources.PathResourcesSupplier(jar.getPath("/")),
				new Pack.Metadata(Component.literal("Frayd"), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of()),
				new PackSelectionConfig(true, Pack.Position.TOP, true));
		source = consumer -> consumer.accept(pack);
		PackRepository repository = mc.getResourcePackRepository();
		Set<RepositorySource> sources = new LinkedHashSet<>(sources(repository));
		sources.add(source);
		setSources(repository, sources);
		repository.reload();
		return mc.reloadResourcePacks();
	}

	static CompletableFuture<Void> remove(Minecraft mc) {
		if (source == null) {
			return CompletableFuture.completedFuture(null);
		}
		PackRepository repository = mc.getResourcePackRepository();
		Set<RepositorySource> sources = new LinkedHashSet<>(sources(repository));
		sources.remove(source);
		setSources(repository, sources);
		source = null;
		repository.reload();
		return mc.reloadResourcePacks().whenComplete((result, error) -> {
			try {
				if (jar != null) {
					jar.close();
				}
			} catch (IOException ignored) {
			}
			jar = null;
		});
	}

	@SuppressWarnings("unchecked")
	private static Set<RepositorySource> sources(PackRepository repository) {
		try {
			return (Set<RepositorySource>) SOURCES.invoke(repository);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	private static void setSources(PackRepository repository, Set<RepositorySource> sources) {
		try {
			SET_SOURCES.invoke(repository, sources);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}
}
