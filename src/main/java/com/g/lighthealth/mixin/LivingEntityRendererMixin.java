package com.g.lighthealth.mixin;

import com.g.lighthealth.HealthHolder;
import com.g.lighthealth.HeartMath;
import com.g.lighthealth.IndicatorLayout;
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

	private static final int HEARTS_PER_ROW = 10;
	private static final int FULL_BRIGHT = 0xF000F0;

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void lighthealth$extract(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		LightHealthConfig cfg = LightHealthConfig.get();
		boolean show = cfg.enabled
			&& !(entity instanceof com.g.lighthealth.PreviewPlayer)
			&& entity != Minecraft.getInstance().player
			&& entity.isAlive()
			&& (entity instanceof Player
				|| (entity instanceof Mob && cfg.isMobShown(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString())));
		if (show && entity.isInvisible()) {
			// Fully invisible: never. Invisible but glowing or wearing armour: only with invisible = true.
			show = cfg.showInvisible && (entity.isCurrentlyGlowing() || lighthealth$wearsArmor(entity));
		}
		((HealthHolder) state).lighthealth$set(
			com.g.lighthealth.PredictiveHealth.health(entity, entity.getHealth()),
			com.g.lighthealth.PredictiveHealth.max(entity, entity.getMaxHealth()),
			com.g.lighthealth.PredictiveHealth.absorption(entity, entity.getAbsorptionAmount()), show,
			entity instanceof Mob);
		((HealthHolder) state).lighthealth$setId(entity.getId());
		((HealthHolder) state).lighthealth$setReal(entity.getHealth(), entity.getMaxHealth(), entity.getAbsorptionAmount());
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
		LightHealthConfig cfg = LightHealthConfig.get();
		if (!h.lighthealth$show()) return;
		boolean mob = h.lighthealth$mob();
		boolean hearts = cfg.showHearts && (!mob || cfg.mobHearts);
		boolean number = cfg.showNumber && (!mob || cfg.mobNumber);
		if (!hearts && !number) return;

		float health = h.lighthealth$health();
		float max = Math.max(1f, h.lighthealth$maxHealth());
		float absorb = HeartMath.absorb(h.lighthealth$absorption());
		// Dual bar (testing): the normal indicator shows the server's real health, with the prediction above it.
		boolean dual = cfg.predictDual && com.g.lighthealth.PredictiveHealth.active() && !mob;
		float pHealth = health, pMax = max, pAbsorb = absorb;
		if (dual) {
			float[] r = h.lighthealth$real();
			health = r[0]; max = Math.max(1f, r[1]); absorb = HeartMath.absorb(r[2]);
		}

		boolean hasName = state.nameTag != null && state.nameTagAttachment != null;
		boolean hasScore = hasName && state instanceof AvatarRenderState avatar && avatar.scoreText != null;

		Font font = Minecraft.getInstance().font;
		Component text = Component.literal(LightHealthConfig.format(health, absorb));
		int total = HeartMath.slots(max, absorb);
		int nameW = hasName ? font.width(state.nameTag) : 0;
		IndicatorLayout l = IndicatorLayout.compute(cfg, hearts, number, hasName, hasScore, font.width(text), nameW, total);

		// Anchor: where vanilla draws the name from, or just above the head when there's no name tag.
		// Invisible players' heads poke out of the hitbox, so lift a bit more there.
		double anchorY = hasName ? state.nameTagAttachment.y + 0.5
			: state.boundingBoxHeight + 0.15 + (state.isInvisible ? 0.15 : 0.0);

		if (l.showNumber) {
			float ns = cfg.numberScale;
			poseStack.pushPose();
			poseStack.translate(0.0, anchorY + l.numberTop, 0.0);
			poseStack.mulPose(camera.orientation);
			poseStack.scale(0.025f * ns, -0.025f * ns, 0.025f * ns);
			float x = (float) (l.numberLeft / (0.025 * ns));
			lighthealth$number(state, poseStack, collector, cfg, text, x, health, max, absorb);
			poseStack.popPose();
		}

		if (dual) {
			// Predicted hearts (with a ~number) sit just above everything else.
			double topOfStack = Math.max(l.nameTop, l.showNumber ? l.numberTop : 0);
			if (l.showHearts) {
				int rows = Math.max(1, (total + cfg.heartsPerRow - 1) / cfg.heartsPerRow);
				topOfStack = Math.max(topOfStack, l.heartsBottom + rows * 10 * 0.025 * cfg.scale);
			}
			double predBottom = (hasName || topOfStack > 0 ? topOfStack + 0.08 : 0) + (l.showHearts ? 0 : cfg.height);
			lighthealth$predicted(poseStack, collector, camera, cfg, state, anchorY + predBottom, pHealth, pMax, pAbsorb);
		}

		if (l.showHearts) {
			poseStack.pushPose();
			poseStack.translate(0.0, anchorY + l.heartsBottom, 0.0);
			poseStack.mulPose(camera.orientation);
			poseStack.translate(l.heartsCentreX, 0.0, 0.0);
			float s = 0.025f * cfg.scale;
			poseStack.scale(s, -s, s);
			lighthealth$hearts(poseStack, collector, cfg, health, max, absorb);
			poseStack.popPose();
		}
	}

	private static void lighthealth$hearts(PoseStack poseStack, SubmitNodeCollector collector, LightHealthConfig cfg,
			float health, float max, float absorb) {
		int total = HeartMath.slots(max, absorb);
		if (total <= 0) return;
		int base = HeartMath.baseSlots(max);
		int perRowCfg = cfg.heartsPerRow;
		int perRow = Math.min(total, perRowCfg);
		float step = 8f * cfg.spacing;
		float widthPx = (perRow - 1) * step + 9;

		// Each heart gets its own draw order (outline, then fill) so overlapping hearts never fight
		// over which is in front. That fighting was the flicker. Hearts drawn later end up on top.
		for (int k = 0; k < total; k++) {
			int i = cfg.leftOnTop ? total - 1 - k : k;
			int col = i % perRowCfg;
			int row = i / perRowCfg;
			final float x0 = -widthPx / 2.0f + col * step;
			final float y0 = -(row * 10) - 9;
			int order = 2 + k * 2;

			// Also nudge each layer slightly toward the camera: same-depth overlaps were what flickered.
			final float zC = k * 2 * 0.03f, zF = zC + 0.03f;
			collector.order(order).submitCustomGeometry(poseStack, RenderTypes.text(HEART_CONTAINER), (pose, buf) ->
				quad(buf, pose, x0, y0, zC, 9f, 1f, 0xFFFFFF));

			float fill = HeartMath.fill(i, health, max, absorb, cfg.exactOthers);
			if (fill <= 0f) continue;
			boolean gold = i >= base;
			Identifier tex = gold ? HEART_ABSORB_FULL : HEART_FULL;
			if (!cfg.exactOthers && fill == 0.5f) {
				tex = gold ? HEART_ABSORB_HALF : HEART_HALF;
				fill = 1f;
			}
			final float w = HeartMath.cropPixels(fill);
			final Identifier texF = tex;
			collector.order(order + 1).submitCustomGeometry(poseStack, RenderTypes.text(texF), (pose, buf) ->
				quad(buf, pose, x0, y0, zF, w, w / 9f, 0xFFFFFF));
		}
	}

	/** The predicted hearts row for dual-bar mode, with "~12.50" to its right. */
	private static void lighthealth$predicted(PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera,
			LightHealthConfig cfg, LivingEntityRenderState state, double y, float health, float max, float absorb) {
		int total = HeartMath.slots(max, absorb);
		int perRow = Math.min(total, cfg.heartsPerRow);
		float widthPx = (perRow - 1) * 8f * cfg.spacing + 9;
		poseStack.pushPose();
		poseStack.translate(0.0, y, 0.0);
		poseStack.mulPose(camera.orientation);
		float s = 0.025f * cfg.scale;
		poseStack.scale(s, -s, s);
		lighthealth$hearts(poseStack, collector, cfg, health, max, absorb);
		Font font = Minecraft.getInstance().font;
		Component txt = Component.literal("~" + LightHealthConfig.format(health, absorb));
		int rgb = cfg.numberColor(health, max, absorb);
		collector.order(1).submitText(poseStack, widthPx / 2f + 3f, -9f, txt.getVisualOrderText(), true,
			Font.DisplayMode.NORMAL, FULL_BRIGHT, 0xFF000000 | rgb, 0, 0);
		poseStack.popPose();
	}

	/** Drawn the same way vanilla draws name tags: faint through walls, solid when visible, faint only when crouching. */
	private static void lighthealth$number(LivingEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
			LightHealthConfig cfg, Component text, float x, float health, float max, float absorb) {
		int rgb = cfg.numberColor(health, max, absorb);
		int bg = cfg.numberBackground ? (int) (Minecraft.getInstance().options.getBackgroundOpacity(0.25f) * 255f) << 24 : 0;
		int faint = 0x20000000 | rgb;
		int solid = 0xFF000000 | rgb;
		var seq = text.getVisualOrderText();
		if (state.isDiscrete) {
			collector.submitText(poseStack, x, 0f, seq, false, Font.DisplayMode.NORMAL, state.lightCoords, faint, bg, 0);
		} else {
			collector.submitText(poseStack, x, 0f, seq, false, Font.DisplayMode.SEE_THROUGH, state.lightCoords, faint, bg, 0);
			collector.order(1).submitText(poseStack, x, 0f, seq, cfg.numberShadow, Font.DisplayMode.NORMAL, state.lightCoords, solid, 0, 0);
		}
	}

	/** Draws a heart quad, cropped to width w (pixels) from the left with u up to uMax. */
	private static void quad(VertexConsumer b, PoseStack.Pose pose, float x, float y, float z, float w, float uMax, int rgb) {
		int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, bl = rgb & 255;
		float hgt = 9f;
		b.addVertex(pose, x, y + hgt, z).setColor(r, g, bl, 255).setUv(0f, 1f).setLight(FULL_BRIGHT);
		b.addVertex(pose, x + w, y + hgt, z).setColor(r, g, bl, 255).setUv(uMax, 1f).setLight(FULL_BRIGHT);
		b.addVertex(pose, x + w, y, z).setColor(r, g, bl, 255).setUv(uMax, 0f).setLight(FULL_BRIGHT);
		b.addVertex(pose, x, y, z).setColor(r, g, bl, 255).setUv(0f, 0f).setLight(FULL_BRIGHT);
	}
}
