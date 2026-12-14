package com.dev.client.module.render;

import com.dev.client.FraydClient;
import com.dev.client.module.ModuleManager;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

public class CosmeticLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	public CosmeticLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		Minecraft mc = Minecraft.getInstance();
		if (!FraydClient.isRunning() || mc.player == null || state.id != mc.player.getId() || state.isInvisible) {
			return;
		}
		Cosmetics cosmetics = ModuleManager.get(Cosmetics.class);
		if (!cosmetics.isEnabled()) {
			return;
		}
		FullPlayerModels.submit(this.getParentModel(), poseStack, collector, light, state);
		if (!mc.gameRenderer.getMainCamera().isDetached()) {
			return;
		}
		for (CosmeticSlot slot : CosmeticSlot.values()) {
			Cosmetic cosmetic = cosmetics.worn(slot);
			if (cosmetic == null) {
				continue;
			}
			CosmeticModel model = CosmeticModel.get(mc, cosmetic);
			if (model == null) {
				continue;
			}
			poseStack.pushPose();
			if (slot == CosmeticSlot.BACK || slot == CosmeticSlot.SHOULDERS || slot == CosmeticSlot.GEAR) {
				this.getParentModel().body.translateAndRotate(poseStack);
			} else if (slot == CosmeticSlot.HEAD) {
				this.getParentModel().head.translateAndRotate(poseStack);
			}
			model.submit(collector, poseStack, light, cosmetics.flashStrength());
			poseStack.popPose();
		}
	}
}
