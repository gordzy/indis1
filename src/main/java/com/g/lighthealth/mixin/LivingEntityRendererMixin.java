package com.g.lighthealth.mixin;

import com.g.lighthealth.HealthHolder;
import com.g.lighthealth.HeartMath;
import com.g.lighthealth.LightHealthConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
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
	private static final Identifier HEART_WHITE = Identifier.fromNamespaceAndPath("lighthealth", "textures/gui/sprites/heart_white.png");

	private static final int HEARTS_PER_ROW = 10;
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final double LINE = 9 * 1.15 * 0.025; // one name-tag line, in blocks

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void lighthealth$extract(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		LightHealthConfig cfg = LightHealthConfig.get();
		boolean show = cfg.enabled
			&& entity != Minecraft.getInstance().player
			&& entity.isAlive()
			&& (entity instanceof Player
				|| (entity instanceof Mob && cfg.isMobShown(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString())));
		if (show && entity.isInvisible()) {
			// Fully invisible: never. Invisible but glowing or wearing armour: only with invisible = true.
			show = cfg.showInvisible && (entity.isCurrentlyGlowing() || lighthealth$wearsArmor(entity));
		}
		((HealthHolder) state).lighthealth$set(entity.getHealth(), entity.getMaxHealth(), entity.getAbsorptionAmount(), show);
	}

	private static boolean lighthealth$wearsArmor(LivingEntity entity) {
		return !entity.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
			|| !entity.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
			|| !entity.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
			|| !entity.getItemBySlot(EquipmentSlot.FEET).isEmpty();
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("TAIL"))
	private void lighthealth$submit(LivingEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		HealthHolder h = (HealthHolder) state;
		if (!h.lighthealth$show()) return;
		LightHealthConfig cfg = LightHealthConfig.get();

		float health = h.lighthealth$health();
		float max = Math.max(1f, h.lighthealth$maxHealth());
		float absorb = HeartMath.absorb(h.lighthealth$absorption());

		boolean hasName = state.nameTag != null && state.nameTagAttachment != null;
		boolean hasScore = state instanceof AvatarRenderState avatar && avatar.scoreText != null;

		poseStack.pushPose();
		if (cfg.mode == LightHealthConfig.Mode.NUMBER) {
			lighthealth$number(state, poseStack, collector, camera, cfg, health, max, absorb, hasName, hasScore);
		} else {
			lighthealth$hearts(state, poseStack, collector, camera, cfg, health, max, absorb, hasName, hasScore);
		}
		poseStack.popPose();
	}

	private static double lighthealth$headY(LivingEntityRenderState state) {
		// Invisible players' heads poke out of the hitbox, so lift a bit more (doesn't change the saved setting).
		return state.boundingBoxHeight + 0.15 + (state.isInvisible ? 0.15 : 0.0);
	}

	private static void lighthealth$hearts(LivingEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
			CameraRenderState camera, LightHealthConfig cfg, float health, float max, float absorb, boolean hasName, boolean hasScore) {
		double baseY;
		if (hasName) {
			baseY = state.nameTagAttachment.y + 0.5 + 0.05 + (hasScore ? LINE : 0.0);
		} else {
			baseY = lighthealth$headY(state);
		}
		poseStack.translate(0.0, baseY + cfg.height, 0.0);
		poseStack.mulPose(camera.orientation);
		float s = 0.025f * cfg.scale;
		poseStack.scale(s, -s, s);

		int total = HeartMath.slots(max, absorb);
		if (total <= 0) return;
		int base = HeartMath.baseSlots(max);
		int perRow = Math.min(total, HEARTS_PER_ROW);
		float step = 8f * cfg.spacing;
		float widthPx = (perRow - 1) * step + 9;

		int tint = cfg.gradientHearts ? HeartMath.gradient(health / max, cfg.gradientStops()) : 0xFFFFFF;
		int absorbTint = cfg.gradientHearts ? cfg.absorptionRgb() : 0xFFFFFF;

		for (int i = 0; i < total; i++) {
			int col = i % HEARTS_PER_ROW;
			int row = i / HEARTS_PER_ROW;
			final float x0 = -widthPx / 2.0f + col * step;
			final float y0 = -(row * 9) - 9;

			// Outlines first (order 0), fills on a later order so they always draw on top.
			collector.submitCustomGeometry(poseStack, RenderTypes.text(HEART_CONTAINER), (pose, buf) ->
				quad(buf, pose, x0, y0, 9f, 1f, 0xFFFFFF));

			float fill = HeartMath.fill(i, health, max, absorb, cfg.exactOthers);
			if (fill <= 0f) continue;
			boolean gold = i >= base;
			Identifier tex;
			int color;
			if (cfg.gradientHearts) {
				tex = HEART_WHITE;
				color = gold ? absorbTint : tint;
			} else {
				color = 0xFFFFFF;
				tex = gold ? HEART_ABSORB_FULL : HEART_FULL;
				if (!cfg.exactOthers && fill == 0.5f) {
					tex = gold ? HEART_ABSORB_HALF : HEART_HALF;
					fill = 1f;
				}
			}
			final float w = HeartMath.cropPixels(fill);
			final int c = color;
			collector.order(1).submitCustomGeometry(poseStack, RenderTypes.text(tex), (pose, buf) ->
				quad(buf, pose, x0, y0, w, w / 9f, c));
		}
	}

	private static void lighthealth$number(LivingEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
			CameraRenderState camera, LightHealthConfig cfg, float health, float max, float absorb, boolean hasName, boolean hasScore) {
		double baseY;
		float textY;
		if (hasName) {
			// Directly below the name (and below the server's score line if that's showing).
			baseY = state.nameTagAttachment.y + 0.5;
			textY = (float) (9 * 1.15) * (hasScore ? 2 : 1) / cfg.scale;
		} else {
			baseY = lighthealth$headY(state);
			textY = -9;
		}
		poseStack.translate(0.0, baseY + cfg.height, 0.0);
		poseStack.mulPose(camera.orientation);
		float s = 0.025f * cfg.scale;
		poseStack.scale(s, -s, s);

		int hpColor = cfg.gradientNumber ? HeartMath.gradient(health / max, cfg.gradientStops()) : 0xFFFFFF;
		MutableComponent text = Component.literal(String.format("%.2f", health)).withColor(hpColor);
		if (absorb > 0f) {
			int ac = cfg.gradientNumber ? cfg.absorptionRgb() : 0xFFFF55;
			text.append(Component.literal(" +" + String.format("%.2f", absorb)).withColor(ac));
		}
		text.append(Component.literal(" ❤").withColor(hpColor));

		Font font = Minecraft.getInstance().font;
		float x = -font.width(text) / 2f;
		int bg = (int) (Minecraft.getInstance().options.getBackgroundOpacity(0.25f) * 255f) << 24;
		collector.submitText(poseStack, x, textY, text.getVisualOrderText(), false, Font.DisplayMode.NORMAL,
			FULL_BRIGHT, 0xFFFFFFFF, bg, 0);
	}

	/** Draws a heart quad, cropped to width w (pixels) from the left with u up to uMax. */
	private static void quad(VertexConsumer b, PoseStack.Pose pose, float x, float y, float w, float uMax, int rgb) {
		int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, bl = rgb & 255;
		float hgt = 9f;
		b.addVertex(pose, x, y + hgt, 0f).setColor(r, g, bl, 255).setUv(0f, 1f).setLight(FULL_BRIGHT);
		b.addVertex(pose, x + w, y + hgt, 0f).setColor(r, g, bl, 255).setUv(uMax, 1f).setLight(FULL_BRIGHT);
		b.addVertex(pose, x + w, y, 0f).setColor(r, g, bl, 255).setUv(uMax, 0f).setLight(FULL_BRIGHT);
		b.addVertex(pose, x, y, 0f).setColor(r, g, bl, 255).setUv(0f, 0f).setLight(FULL_BRIGHT);
	}
}
