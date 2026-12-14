package com.dev.client.module.render;

import com.dev.client.module.render.BaseSignals.Category;
import com.dev.client.module.render.BaseSignals.Signal;
import com.dev.client.module.render.BaseSignals.Structure;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class SusScore {
	private static final int MAX_REASONS = 4;
	private static final int GEODE_BUDS = 12;
	private static final float GEODE_GROWN = 0.55F;

	private SusScore() {
	}

	static Verdict judge(BaseScanner.Report report, Set<Structure> nearby, Toggles toggles) {
		List<Part> parts = new ArrayList<>();
		if (toggles.deepslate()) {
			add(parts, report.rotatedDeepslate * 2.0F, 10.0F, report.rotatedDeepslate + " sideways deepslate");
			if (!nearby.contains(Structure.ANCIENT_CITY) && !nearby.contains(Structure.TRIAL_CHAMBER)) {
				add(parts, report.builtDeepslate * 1.0F, 8.0F, report.builtDeepslate + " crafted deepslate");
			}
		}
		if (toggles.leaves()) {
			add(parts, report.placedLeaves * 0.5F, 5.0F, report.placedLeaves + " placed leaves");
		}
		if (toggles.growth()) {
			if (report.kelpPlaced > 0) {
				parts.add(new Part(2.0F, report.kelpPlaced + " planted kelp"));
			}
			if (report.kelpGrown >= 3) {
				parts.add(new Part(2.0F, report.kelpGrown + " grown kelp"));
			}
			if (report.buds >= GEODE_BUDS && report.clusters >= report.buds * GEODE_GROWN) {
				parts.add(new Part(2.0F, "fully grown amethyst"));
			}
		}
		if (toggles.digging()) {
			if (!nearby.contains(Structure.MINESHAFT) && !nearby.contains(Structure.STRONGHOLD)) {
				add(parts, report.shafts * 4.0F, 12.0F, report.shafts + " dug shaft" + plural(report.shafts));
				add(parts, report.tunnels * 4.0F, 12.0F, report.tunnels + " 1x2 tunnel" + plural(report.tunnels));
			}
			add(parts, report.bedrockHoles * 5.0F, 10.0F, report.bedrockHoles + " hole" + plural(report.bedrockHoles) + " in the bedrock floor");
		}
		if (toggles.leaks() && report.hidden) {
			add(parts, report.hiddenBlockEntities * 4.0F, 16.0F, report.hiddenBlockEntities + " block entit"
					+ (report.hiddenBlockEntities == 1 ? "y" : "ies") + " inside the fake layer");
			add(parts, report.entitiesUnderFake * 2.0F, 8.0F, report.entitiesUnderFake + " entit" + (report.entitiesUnderFake == 1 ? "y" : "ies")
					+ " under the fake layer");
			add(parts, report.torchLeaks * 2.0F, 8.0F, report.torchLeaks + " torch-bright light leak" + plural(report.torchLeaks));
		}
		if (toggles.oddities()) {
			add(parts, report.oddSpawners.size() * 5.0F, 10.0F, report.oddSpawners.size() + " unnatural spawner" + plural(report.oddSpawners.size()));
			add(parts, report.oddBeeNests * 2.0F, 4.0F, report.oddBeeNests + " misplaced bee nest" + plural(report.oddBeeNests));
			float farm = 0.0F;
			int farmCount = 0;
			float deep = 0.0F;
			int deepCount = 0;
			for (Object2IntMap.Entry<Block> entry : report.counts.object2IntEntrySet()) {
				Signal signal = BaseSignals.signal(entry.getKey());
				if (signal != null && signal.category() == Category.FARM && !BaseSignals.inPalette(nearby, entry.getKey())
						&& BaseSignals.weight(entry.getKey(), report.dimension) > 0.0F) {
					farm += entry.getIntValue() * 0.25F;
					farmCount += entry.getIntValue();
				}
			}
			for (Object2IntMap.Entry<Block> entry : report.deepCounts.object2IntEntrySet()) {
				Signal signal = BaseSignals.signal(entry.getKey());
				if (signal != null && signal.category() == Category.STORAGE && !BaseSignals.inPalette(nearby, entry.getKey())) {
					deep += entry.getIntValue() * 3.0F;
					deepCount += entry.getIntValue();
				}
			}
			add(parts, farm, 4.0F, farmCount + " farm block" + plural(farmCount));
			add(parts, deep, 9.0F, deepCount + " storage block" + plural(deepCount) + " below Y 0");
		}
		if (toggles.plants()) {
			for (BaseScanner.Plant plant : BaseScanner.Plant.values()) {
				int count = report.oddPlants[plant.ordinal()];
				add(parts, count * 1.5F, 6.0F, count + " " + (count == 1 ? plant.one : plant.many) + " " + plant.where);
			}
		}
		parts.sort((a, b) -> Float.compare(b.score(), a.score()));
		float score = 0.0F;
		List<String> reasons = new ArrayList<>();
		for (Part part : parts) {
			score += part.score();
			if (reasons.size() < MAX_REASONS) {
				reasons.add(part.text());
			}
		}
		return new Verdict(score, reasons, report.geometryY());
	}

	private static void add(List<Part> parts, float score, float cap, String text) {
		if (score > 0.0F) {
			parts.add(new Part(Math.min(cap, score), text));
		}
	}

	private static String plural(int count) {
		return count == 1 ? "" : "s";
	}

	record Toggles(boolean deepslate, boolean leaves, boolean growth, boolean digging, boolean leaks, boolean oddities, boolean plants) {
	}

	record Verdict(float score, List<String> reasons, int y) {
	}

	private record Part(float score, String text) {
	}
}
