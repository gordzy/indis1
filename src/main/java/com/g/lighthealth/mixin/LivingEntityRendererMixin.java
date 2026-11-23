package com.g.lighthealth.mixin;

import com.g.lighthealth.HealthHolder;
import com.g.lighthealth.LightHealthConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	private static final Identifier HEART_CONTAINER = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/container.png");
	private static final Identifier HEART_FULL = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/full.png");
	private static final Identifier HEART_HALF = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/half.png");
	private static final Identifier HEART_ABSORB_FULL = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/absorbing_full.png");
	private static final Identifier HEART_ABSORB_HALF = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/absorbing_half.png");

	private static final int HEARTS_PER_ROW = 10;
	private static final int FULL_BRIGHT = 0xF000F0;

	/** Copy what we need from the entity into the render state. */
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void lighthealth$extract(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		LightHealthConfig cfg = LightHealthConfig.get();
		boolean show = cfg.enabled
			&& entity != Minecraft.getInstance().player
			&& entity.isAlive()
			&& (entity instanceof Player
				|| (entity instanceof Mob && cfg.isMobShown(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString())));
		if (show && entity.isInvisible()) {
			// Fully invisible: never. Invisible but glowing or wearing armour: only with /indicator invisible true.
			show = cfg.showInvisible && (entity.isCurrentlyGlowing() || lighthealth$wearsArmor(entity));
		}
		((HealthHolder) state).lighthealth$set(entity.getHealth(), entity.getMaxHealth(), entity.getAbsorptionAmount(), show);
	}

	/** True if any armour slot is filled, meaning the armour is visible even when the player is invisible. */
	private static boolean lighthealth$wearsArmor(LivingEntity entity) {
		return !entity.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
			|| !entity.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
			|| !entity.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
			|| !entity.getItemBySlot(EquipmentSlot.FEET).isEmpty();
	}

	/** Draw the hearts after the entity itself has been submitted. */
	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("TAIL"))
	private void lighthealth$submit(LivingEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		HealthHolder h = (HealthHolder) state;
		if (!h.lighthealth$show()) return;

		LightHealthConfig cfg = LightHealthConfig.get();
		int max0 = Mth.ceil(h.lighthealth$maxHealth());
		int red = Math.min(Mth.ceil(h.lighthealth$health()), max0);
		int max = Mth.ceil(h.lighthealth$maxHealth());
		float absorb = h.lighthealth$absorption();
		int gold = absorb < 0.5f ? 0 : Mth.ceil(absorb);

		int redHearts = Mth.ceil(red / 2.0f);
		boolean redHalf = (red & 1) == 1;
		int baseHearts = Mth.ceil(max / 2.0f);
		int goldHearts = Mth.ceil(gold / 2.0f);
		boolean goldHalf = (gold & 1) == 1;
		int total = baseHearts + goldHearts;
		if (total <= 0) return;

		int perRow = Math.min(total, HEARTS_PER_ROW);
		int rows = Mth.ceil(total / (float) HEARTS_PER_ROW);
		float step = 8f * cfg.spacing;
		float widthPx = (perRow - 1) * step + 9;

		poseStack.pushPose();
		// Auto-align: above the name tag (and below-name score) if shown, otherwise just above the head.
		double baseY;
		Vec3 attach = state.nameTagAttachment;
		if (state.nameTag != null && attach != null) {
			baseY = attach.y + 0.5 + 0.05;
			if (state instanceof AvatarRenderState avatar && avatar.scoreText != null) {
				baseY += 9 * 1.15 * 0.025; // one extra line, same as vanilla
			}
		} else {
			baseY = state.boundingBoxHeight + 0.15;
		}
		poseStack.translate(0.0, baseY + cfg.height, 0.0);
		// Face the camera (same approach vanilla uses for name tags).
		poseStack.mulPose(camera.orientation);
		float s = 0.025f * cfg.scale;
		poseStack.scale(s, -s, s);

		final int totalF = total;
		final int redHeartsF = redHearts, baseHeartsF = baseHearts;
		final boolean redHalfF = redHalf, goldHalfF = goldHalf;
		final int goldTotalEnd = total;

		for (int pass = 0; pass < 2; pass++) {
			final boolean containerPass = pass == 0;
			for (int i = 0; i < totalF; i++) {
				Identifier tex;
				if (containerPass) {
					tex = HEART_CONTAINER; // every heart, including absorption, gets an outline
				} else if (i < redHeartsF) {
					tex = (i == redHeartsF - 1 && redHalfF) ? HEART_HALF : HEART_FULL;
				} else if (i < baseHeartsF) {
					continue; // empty slot, container already drawn
				} else {
					tex = (i == goldTotalEnd - 1 && goldHalfF) ? HEART_ABSORB_HALF : HEART_ABSORB_FULL;
				}

				int col = i % HEARTS_PER_ROW;
				int row = i / HEARTS_PER_ROW;
				// Centre the row; extra rows stack upward (y is flipped by the -s above).
				float x0 = -widthPx / 2.0f + col * step; // fill left to right
				float y0 = -(row * 9) - 9;
				final Identifier texF = tex;

				collector.submitCustomGeometry(poseStack, RenderTypes.text(texF), (pose, buffer) ->
					quad(buffer, pose, x0, y0));
			}
		}
		poseStack.popPose();
	}

	private static void quad(VertexConsumer b, PoseStack.Pose pose, float x, float y) {
		float w = 9f;
		b.addVertex(pose, x, y + w, 0f).setColor(255, 255, 255, 255).setUv(0f, 1f).setLight(FULL_BRIGHT);
		b.addVertex(pose, x + w, y + w, 0f).setColor(255, 255, 255, 255).setUv(1f, 1f).setLight(FULL_BRIGHT);
		b.addVertex(pose, x + w, y, 0f).setColor(255, 255, 255, 255).setUv(1f, 0f).setLight(FULL_BRIGHT);
		b.addVertex(pose, x, y, 0f).setColor(255, 255, 255, 255).setUv(0f, 0f).setLight(FULL_BRIGHT);
	}
}
