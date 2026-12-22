package com.g.lighthealth;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/**
 * Number left/right of the name with Centre on: joined onto the name itself, the way TierTagger does it.
 * Clients that draw their own name tags (Lunar etc.) build them from the display name, so this shows everywhere,
 * shares the tag's background, and the whole tag re-centres.
 */
public final class JoinedName {
	private JoinedName() {}

	public static Component apply(Entity entity, Component name) {
		if (!(entity instanceof LivingEntity le) || name == null) return name;
		if (!le.level().isClientSide()) return name;
		LightHealthConfig c = LightHealthConfig.get();
		if (!c.enabled || !c.showNumber || !c.centreWithNumber) return name;
		if (!shows(le, c)) return name;
		boolean mob = le instanceof Mob;
		if (mob && !c.mobNumber) return name;
		boolean hearts = c.showHearts && (!mob || c.mobHearts);
		LightHealthConfig.NumberPos pos = c.effectiveNumberPos(hearts);
		if (!pos.besideName()) return name;
		return join(name, pos.left(), PredictiveHealth.health(le, le.getHealth()), PredictiveHealth.max(le, le.getMaxHealth()),
			PredictiveHealth.absorption(le, le.getAbsorptionAmount()));
	}

	public static Component join(Component name, boolean left, float health, float max, float absorb) {
		LightHealthConfig c = LightHealthConfig.get();
		MutableComponent num = Component.literal(LightHealthConfig.format(health, absorb)).withColor(c.numberColor(health, max, absorb));
		return left
			? Component.empty().append(num).append(" ").append(name)
			: Component.empty().append(name).append(" ").append(num);
	}

	/** Same rules as the hearts: not you, players and allowed mobs, invisible rules. */
	public static boolean shows(LivingEntity e, LightHealthConfig c) {
		if (e == Minecraft.getInstance().player || e instanceof PreviewPlayer || !e.isAlive()) return false;
		boolean ok = e instanceof Player
			|| (e instanceof Mob && c.isMobShown(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString()));
		if (!ok) return false;
		if (e.isInvisible()) {
			boolean visible = e.isCurrentlyGlowing()
				|| !e.getItemBySlot(EquipmentSlot.HEAD).isEmpty() || !e.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
				|| !e.getItemBySlot(EquipmentSlot.LEGS).isEmpty() || !e.getItemBySlot(EquipmentSlot.FEET).isEmpty();
			return c.showInvisible && visible;
		}
		return true;
	}
}
