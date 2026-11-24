package com.g.lighthealth;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Floating damage (and optional healing) numbers. Spotted by watching each entity's health drop. */
public final class DamagePopups {
	private DamagePopups() {}

	public static final class Popup {
		public final float amount;
		public final boolean heal;
		public final long start;
		public final float offsetX;

		Popup(float amount, boolean heal, float offsetX) {
			this.amount = amount;
			this.heal = heal;
			this.offsetX = offsetX;
			this.start = System.currentTimeMillis();
		}
	}

	private static final Map<Integer, Float> LAST_HP = new HashMap<>();
	private static final Map<Integer, List<Popup>> POPUPS = new HashMap<>();
	private static final Map<Integer, Long> LAST_HIT = new HashMap<>();
	private static final Random RANDOM = new Random();

	public static void onHit(Entity e) {
		LAST_HIT.put(e.getId(), System.currentTimeMillis());
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null) {
			LAST_HP.clear(); POPUPS.clear(); LAST_HIT.clear();
			return;
		}
		LightHealthConfig c = LightHealthConfig.get();
		Set<Integer> seen = new HashSet<>();
		long now = System.currentTimeMillis();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity le)) continue;
			int id = le.getId();
			seen.add(id);
			float total = le.getHealth() + HeartMath.absorb(le.getAbsorptionAmount());
			Float prev = LAST_HP.put(id, total);
			if (prev == null || !c.enabled || !c.popups || !eligible(le, c)) continue;
			if (c.popupOnlyMine) {
				Long hit = LAST_HIT.get(id);
				if (hit == null || now - hit > 1500) continue;
			}
			float diff = prev - total;
			if (diff > 0.005f) spawn(id, diff, false, c);
			else if (diff < -0.005f && c.popupHeal) spawn(id, -diff, true, c);
		}
		LAST_HP.keySet().retainAll(seen);
		LAST_HIT.keySet().retainAll(seen);
		// Keep popups for entities that just died a moment longer than their entity; drop expired ones.
		long life = (long) (c.popupDuration * 1000);
		POPUPS.values().forEach(list -> list.removeIf(p -> now - p.start > life));
		POPUPS.values().removeIf(List::isEmpty);
	}

	private static boolean eligible(LivingEntity e, LightHealthConfig c) {
		Minecraft mc = Minecraft.getInstance();
		if (e == mc.player) return false;
		boolean ok = e instanceof Player
			|| (e instanceof Mob && c.isMobShown(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString()));
		if (!ok) return false;
		if (e.isInvisible()) {
			boolean visible = e.isCurrentlyGlowing()
				|| !e.getItemBySlot(EquipmentSlot.HEAD).isEmpty() || !e.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
				|| !e.getItemBySlot(EquipmentSlot.LEGS).isEmpty() || !e.getItemBySlot(EquipmentSlot.FEET).isEmpty();
			return c.showInvisible && visible;
		}
		return true;
	}

	private static void spawn(int id, float amount, boolean heal, LightHealthConfig c) {
		float off = (RANDOM.nextFloat() - 0.5f) * c.popupSpread;
		POPUPS.computeIfAbsent(id, k -> new ArrayList<>()).add(new Popup(amount, heal, off));
	}

	public static List<Popup> get(int id) {
		return POPUPS.get(id);
	}

	public static String format(float amount, boolean heal, int decimals) {
		String n = String.format("%." + decimals + "f", amount);
		return heal ? "+" + n : n;
	}

	/** 0..1 progress, height above start (blocks), alpha 0..1 and a small "pop" scale. */
	public static float[] animate(long start, LightHealthConfig c) {
		float t = Math.min(1f, (System.currentTimeMillis() - start) / (c.popupDuration * 1000f));
		float ease = 1f - (1f - t) * (1f - t);
		float rise = c.popupRise * ease;
		float alpha = t < 0.6f ? 1f : Math.max(0f, 1f - (t - 0.6f) / 0.4f);
		float pop = t < 0.12f ? 1f + 0.35f * (1f - t / 0.12f) : 1f;
		return new float[] { t, rise, alpha, pop };
	}
}
