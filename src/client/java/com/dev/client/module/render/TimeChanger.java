package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.NumberSetting;

public class TimeChanger extends Module {
	private static final int TICKS_PER_DAY = 24000;
	private static final int TICKS_PER_HOUR = 1000;
	private static final double HOURS_AT_TICK_ZERO = 6.0;

	private final NumberSetting time = register(new NumberSetting("Time", 12.0, 0.0, 24.0, 0.25, ""));

	public TimeChanger() {
		super("TimeChanger", Category.RENDER, "Sets your own time of day without changing the server's.");
		this.time.displayAs(hours -> {
			int totalMinutes = (int) Math.round(hours * 60.0);
			return String.format("%d:%02d", totalMinutes / 60, totalMinutes % 60);
		});
	}

	public long dayTime(long realDayTime) {
		long ticks = Math.floorMod(Math.round((this.time.get() - HOURS_AT_TICK_ZERO) * TICKS_PER_HOUR), TICKS_PER_DAY);
		return Math.floorDiv(realDayTime, TICKS_PER_DAY) * TICKS_PER_DAY + ticks;
	}
}
