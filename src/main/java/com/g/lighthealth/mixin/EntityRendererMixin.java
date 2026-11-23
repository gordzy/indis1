package com.g.lighthealth.mixin;

import com.g.lighthealth.HealthHolder;
import com.g.lighthealth.IndicatorLayout;
import com.g.lighthealth.LightHealthConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * When the number is shown "below name", it takes the name's spot like a scoreboard below-name line,
 * so the name gets pushed up one line. For players with a server below-name line, the server line
 * is drawn first, then this push happens, so the order is: server line, our number, name.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "submitNameTag", at = @At("HEAD"))
	private void lighthealth$pushNameUp(EntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
			CameraRenderState camera, CallbackInfo ci) {
		poseStack.pushPose();
		if (state instanceof HealthHolder h && h.lighthealth$show()) {
			LightHealthConfig c = LightHealthConfig.get();
			if (c.enabled && c.showNumber && c.effectiveNumberPos() == LightHealthConfig.NumberPos.BELOW_NAME) {
				poseStack.translate(0.0, IndicatorLayout.LINE * c.numberScale, 0.0);
			}
		}
	}

	@Inject(method = "submitNameTag", at = @At("RETURN"))
	private void lighthealth$pop(EntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
			CameraRenderState camera, CallbackInfo ci) {
		poseStack.popPose();
	}
}
