package com.dev.client.module.render;

import com.dev.client.module.render.BaseSignals.Category;
import com.dev.client.module.render.BaseSignals.Signal;
import com.dev.client.module.render.BaseSignals.Structure;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BaseScore {
	private static final int MAX_REASONS = 4;
	private static final int CAST_WITH_FLOW = 200;
	private static final int CAST_ALONE = 500;
	private static final float CAST_FACTOR = 0.2F;
	private static final int WORLDEDIT_REMOVED = 1500;
	private static final int WORLDEDIT_FLOATING = 15;
	private static final int KELP_GROWN = 3;
	private static final int GEODE_BUDS = 12;
	private static final float GEODE_GROWN = 0.55F;
	private static final Set<Category> DEEP_CATEGORIES = EnumSet.of(Category.STORAGE, Category.UTILITY, Category.BED, Category.REDSTONE,
			Category.FARM, Category.VALUABLE);

	private BaseScore() {
	}

	static Verdict judge(BaseScanner.Report report, Set<Structure> nearby, Options options, BaseSeeded.Result seeded, int playersUnder) {
		List<Part> parts = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		Map<Category, float[]> categories = new EnumMap<>(Category.class);
		for (Object2IntMap.Entry<Block> entry : report.counts.object2IntEntrySet()) {
			Block block = entry.getKey();
			Signal signal = BaseSignals.signal(block);
			float weight = BaseSignals.weight(block, report.dimension);
			if (signal == null || weight <= 0.0F || BaseSignals.inPalette(nearby, block)) {
				continue;
			}
			int count = entry.getIntValue();
			float[] sum = categories.computeIfAbsent(signal.category(), category -> new float[2]);
			sum[0] += Math.min(signal.cap(), weight * count);
			sum[1] += count;
		}
		float storage = 0.0F;
		float valuable = 0.0F;
		boolean beds = false;
		for (Map.Entry<Category, float[]> entry : categories.entrySet()) {
			float[] sum = entry.getValue();
			parts.add(new Part(sum[0], Math.round(sum[1]) + " " + entry.getKey().label));
			switch (entry.getKey()) {
				case STORAGE -> storage = sum[0];
				case VALUABLE -> valuable = sum[0];
				case BED -> beds = true;
				default -> {
				}
			}
		}
		float deep = 0.0F;
		int deepCount = 0;
		for (Object2IntMap.Entry<Block> entry : report.deepCounts.object2IntEntrySet()) {
			Block block = entry.getKey();
			Signal signal = BaseSignals.signal(block);
			if (signal == null || !DEEP_CATEGORIES.contains(signal.category()) || BaseSignals.inPalette(nearby, block)) {
				continue;
			}
			deep += Math.min(signal.cap(), BaseSignals.weight(block, report.dimension) * entry.getIntValue()) * 0.5F;
			deepCount += entry.getIntValue();
		}
		add(parts, deep, 10.0F, deepCount + " player block" + plural(deepCount) + " below Y 0");
		if (!nearby.contains(Structure.ANCIENT_CITY) && !nearby.contains(Structure.TRIAL_CHAMBER)) {
			add(parts, report.builtDeepslate * 0.5F, 8.0F, report.builtDeepslate + " crafted deepslate block" + plural(report.builtDeepslate));
		}
		add(parts, report.placedLeaves * 0.3F, 4.0F, report.placedLeaves + " placed lea" + (report.placedLeaves == 1 ? "f" : "ves"));
		add(parts, report.rotatedDeepslate * 1.5F, 12.0F, report.rotatedDeepslate + " sideways deepslate");
		for (String spawner : report.oddSpawners) {
			parts.add(new Part(15.0F, "unnatural spawner (" + spawner + ")"));
		}
		add(parts, report.oddBeeNests * 4.0F, 8.0F, report.oddBeeNests + " bee nest" + plural(report.oddBeeNests) + " where none generate");
		add(parts, report.decorEntities * 2.0F, 10.0F, report.decorEntities + " item frame" + plural(report.decorEntities) + ", stands or crystals");
		if (!nearby.contains(Structure.MINESHAFT)) {
			add(parts, report.carts * 1.5F, 6.0F, report.carts + " storage minecart" + plural(report.carts));
		}
		add(parts, report.pets * 2.0F, 8.0F, report.pets + " tamed pet" + plural(report.pets));
		if (report.villagers >= 4 && !nearby.contains(Structure.VILLAGE)) {
			add(parts, report.villagers, 8.0F, report.villagers + " villagers away from a village");
		}
		if (report.farmAnimals >= 12) {
			parts.add(new Part(4.0F, "animal farm (" + report.farmAnimals + ")"));
		}
		if (report.kelpPlaced >= 3) {
			parts.add(new Part(2.0F, report.kelpPlaced + " planted kelp"));
		}
		boolean hiddenHits = false;
		if (options.hiddenUnderground() && report.hidden) {
			add(parts, report.hiddenBlockEntities * 5.0F, 25.0F, report.hiddenBlockEntities + " block entit"
					+ (report.hiddenBlockEntities == 1 ? "y" : "ies") + " inside the fake layer");
			hiddenHits = report.hiddenBlockEntities > 0 || playersUnder > 0 || report.entitiesUnderFake >= 2;
			add(parts, report.entitiesUnderFake * 2.0F, 10.0F, report.entitiesUnderFake + " entit" + (report.entitiesUnderFake == 1 ? "y" : "ies")
					+ " under the fake layer");
			add(parts, playersUnder * 5.0F, 15.0F, playersUnder + " player" + plural(playersUnder) + " seen under the fake layer");
		}
		if (options.lightLeaks() && report.hidden) {
			hiddenHits |= report.torchLeaks >= 2;
			add(parts, report.torchLeaks * 2.0F, 12.0F, report.torchLeaks + " torch-bright light leak" + plural(report.torchLeaks));
			add(parts, report.brightLeaks * 0.3F, 3.0F, report.brightLeaks + " bright light leak" + plural(report.brightLeaks));
		}
		int y = report.evidenceY();
		if (seeded != null) {
			if (seeded.removed() >= WORLDEDIT_REMOVED && seeded.floating() >= WORLDEDIT_FLOATING) {
				notes.add("WorldEdit-style clearing, not counted");
			} else {
				add(parts, seeded.removed() / 30.0F, 10.0F, seeded.removed() + " blocks dug out");
				add(parts, seeded.placed() * 0.3F, 6.0F, seeded.placed() + " filler blocks in caves");
				if (seeded.y() != Integer.MIN_VALUE && seeded.removed() >= 60 && report.yCount == 0) {
					y = seeded.y();
				}
			}
		}
		List<String> activity = new ArrayList<>();
		if (report.kelpGrown >= KELP_GROWN) {
			activity.add("grown kelp");
		}
		if (report.buds >= GEODE_BUDS && report.clusters >= report.buds * GEODE_GROWN) {
			activity.add("fully grown amethyst");
		}
		for (String reason : activity) {
			parts.add(new Part(1.0F, reason));
		}
		parts.sort((a, b) -> Float.compare(b.score(), a.score()));
		float score = 0.0F;
		for (Part part : parts) {
			score += part.score();
		}
		boolean cast = report.castBlocks >= CAST_WITH_FLOW && report.flowingFluid >= 5 || report.castBlocks >= CAST_ALONE;
		if (cast && storage <= 0.0F && !beds) {
			score *= CAST_FACTOR;
			notes.add("looks like a lava/water cast");
		}
		if (!nearby.isEmpty()) {
			List<String> names = new ArrayList<>();
			for (Structure structure : nearby) {
				names.add(structure.label);
			}
			notes.add("next to " + String.join(", ", names) + " (its blocks ignored)");
		}
		boolean anchored = storage > 0.0F || beds || valuable >= 5.0F || !report.oddSpawners.isEmpty() || hiddenHits
				|| seeded != null && seeded.removed() >= 60;
		int kinds = parts.size() - activity.size();
		List<String> reasons = new ArrayList<>();
		for (Part part : parts) {
			if (reasons.size() >= MAX_REASONS) {
				break;
			}
			reasons.add(part.text());
		}
		return new Verdict(score, reasons, notes, !activity.isEmpty(), String.join(", ", activity), y, anchored, kinds);
	}

	private static void add(List<Part> parts, float score, float cap, String text) {
		if (score > 0.0F) {
			parts.add(new Part(Math.min(cap, score), text));
		}
	}

	private static String plural(int count) {
		return count == 1 ? "" : "s";
	}

	record Options(boolean hiddenUnderground, boolean lightLeaks) {
	}

	record Verdict(float score, List<String> reasons, List<String> notes, boolean activity, String activityText, int y,
			boolean anchored, int kinds) {
		boolean qualifies(double minScore) {
			return this.score >= minScore && (this.anchored || this.kinds >= 3);
		}
	}

	private record Part(float score, String text) {
	}
}
