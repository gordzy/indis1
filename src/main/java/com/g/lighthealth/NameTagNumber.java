package com.g.lighthealth;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * "Left/right of name": the number becomes part of the name tag's own text, so whatever draws the tag
 * (vanilla, Lunar, other mods) lays the name and number out together, centred, with icons pushing both along.
 */
public final class NameTagNumber {
	private NameTagNumber() {}

	public static void apply(LivingEntityRenderState state) {
		if (state.nameTag == null || !(state instanceof HealthHolder h) || !h.lighthealth$show()) return;
		LightHealthConfig c = LightHealthConfig.get();
		boolean mob = h.lighthealth$mob();
		boolean hearts = c.showHearts && (!mob || c.mobHearts);
		boolean number = c.showNumber && (!mob || c.mobNumber);
		LightHealthConfig.NumberPos pos = c.effectiveNumberPos(hearts);
		if (!number || !pos.besideName()) return;
		state.nameTag = withNumber(state.nameTag, pos.left(), h.lighthealth$health(), h.lighthealth$maxHealth(), h.lighthealth$absorption());
	}

	public static Component withNumber(Component name, boolean left, float health, float max, float absorb) {
		LightHealthConfig c = LightHealthConfig.get();
		MutableComponent num = Component.literal(LightHealthConfig.format(health, absorb)).withColor(c.numberColor(health, max, absorb));
		return left
			? Component.empty().append(num).append(" ").append(name)
			: Component.empty().append(name).append(" ").append(num);
	}
}
