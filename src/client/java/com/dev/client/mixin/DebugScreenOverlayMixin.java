package com.dev.client.mixin;

import com.dev.client.hook.GuiHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DebugScreenOverlay.class)
public class DebugScreenOverlayMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntry;display(Lnet/minecraft/client/gui/components/debug/DebugScreenDisplayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/chunk/LevelChunk;)V"))
	private void frayd$hideCoordinates(DebugScreenEntry entry, DebugScreenDisplayer displayer, Level level, LevelChunk client, LevelChunk server,
			Operation<Void> original) {
		GuiHooks.debugEntry(entry, displayer, level, client, server);
	}

	@WrapOperation(method = "renderLines", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"))
	private void frayd$blurCoordinates(GuiGraphics graphics, Font font, String text, int x, int y, int color, boolean shadow, Operation<Void> original) {
		GuiHooks.debugLine(graphics, font, text, x, y, color, shadow);
	}
}
