package com.g.lighthealth;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Predictive health: instead of trusting the health the server sends, assume every player started with exactly
 * your health, hunger, saturation, armour, protection and effects (at the last reset), then work out their health
 * ourselves from the damage they take and how they heal.
 *
 * Counted: your melee hits (weapon, Sharpness, attack cooldown, crits, Strength/Weakness, mace smash), your arrows,
 * fall, fire/lava, cactus/berries, drowning, freezing, starving, poison/wither ticks and lightning.
 * Other players' hits on them are not counted.
 * Healing: natural regen from hunger/saturation (can be turned off), Regeneration, golden apples, food, and drinking
 * healing/regen/absorption potions.
 */
public final class PredictiveHealth {
	private PredictiveHealth() {}

	/** Everything we assume about one player. */
	public static final class State {
		String name;
		float health, max, absorption;
		int food;
		float saturation, exhaustion;
		int foodTimer;
		float armor, toughness;
		int epfAll, epfFire, epfBlast, epfProjectile, epfFall;
		int regenAmp = -1, regenTicks, resistAmp = -1, resistTicks, fireResTicks, absorbTicks;
		// Hit cooldown, like the server's: a stronger hit during it only deals the difference.
		long lastHurtTick = -100;
		float lastHurtAmount;
		// Movement watching (for fall damage and hunger).
		double peakY = Double.NaN, lastX, lastY, lastZ;
		boolean wasOnGround = true, seen;
		// Eating / drinking.
		int usingTicks;
		ItemStack usingItem = ItemStack.EMPTY;
		boolean dead;
	}

	private static final Map<UUID, State> STATES = new HashMap<>();
	private static State template;
	private static long tick;

	// Your most recent melee hit, worked out when you swing.
	private static int pendingTarget = -1;
	private static float pendingDamage;
	private static long pendingTick;

	// Unloaded-target warning.
	private static UUID lastTarget;
	private static String lastTargetName;
	private static boolean warnedUnloaded;
	public static boolean targetUnloaded;

	public static String lastTargetName() { return lastTargetName; }

	private static long lastResetMillis;

	/** For the menu: how many players are being predicted. */
	public static int trackedCount() { return STATES.size(); }

	/** For the menu: seconds since the last reset, or -1 if never. */
	public static long secondsSinceReset() { return lastResetMillis == 0 ? -1 : (System.currentTimeMillis() - lastResetMillis) / 1000; }

	/** For the menu: the stats everyone was copied from, e.g. "20.0 HP, 20 food, 15 armour, Prot 16". */
	public static String templateSummary() {
		State t = template;
		if (t == null) return null;
		int prot = t.epfAll;
		String s = String.format("%.1f HP", t.health) + (t.absorption > 0 ? String.format(" +%.1f", t.absorption) : "")
			+ ", " + t.food + " food, " + Math.round(t.armor) + " armour";
		if (prot > 0) s += ", Prot " + prot;
		return s;
	}

	/** For the menu: the last player you hit and their predicted health. */
	public static String lastTargetSummary() {
		if (lastTarget == null) return null;
		State s = STATES.get(lastTarget);
		String hp = s == null ? "?" : LightHealthConfig.format(s.health, s.absorption);
		return lastTargetName + ": ~" + hp + (targetUnloaded ? " (unloaded)" : "");
	}

	public static boolean active() {
		LightHealthConfig c = LightHealthConfig.get();
		return c.enabled && c.predictive;
	}

	// ---------------------------------------------------------------- reset

	/** Everyone loaded now assumes your exact health, hunger, armour and effects. */
	public static void reset() {
		Minecraft mc = Minecraft.getInstance();
		STATES.clear();
		template = null;
		if (mc.player == null || mc.level == null) return;
		template = snapshot(mc.player);
		for (Player p : mc.level.players()) {
			if (p == mc.player) continue;
			STATES.put(p.getUUID(), copyTemplate(p));
		}
		targetUnloaded = false;
		warnedUnloaded = false;
		lastResetMillis = System.currentTimeMillis();
	}

	private static State snapshot(Player me) {
		State s = new State();
		s.health = me.getHealth();
		s.max = me.getMaxHealth();
		s.absorption = me.getAbsorptionAmount();
		s.food = me.getFoodData().getFoodLevel();
		s.saturation = me.getFoodData().getSaturationLevel();
		s.armor = me.getArmorValue();
		s.toughness = (float) me.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
		for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET }) {
			ItemStack st = me.getItemBySlot(slot);
			s.epfAll += level(st, Enchantments.PROTECTION);
			s.epfFire += 2 * level(st, Enchantments.FIRE_PROTECTION);
			s.epfBlast += 2 * level(st, Enchantments.BLAST_PROTECTION);
			s.epfProjectile += 2 * level(st, Enchantments.PROJECTILE_PROTECTION);
			s.epfFall += 3 * level(st, Enchantments.FEATHER_FALLING);
		}
		MobEffectInstance e;
		if ((e = me.getEffect(MobEffects.REGENERATION)) != null) { s.regenAmp = e.getAmplifier(); s.regenTicks = e.getDuration(); }
		if ((e = me.getEffect(MobEffects.RESISTANCE)) != null) { s.resistAmp = e.getAmplifier(); s.resistTicks = e.getDuration(); }
		if ((e = me.getEffect(MobEffects.FIRE_RESISTANCE)) != null) s.fireResTicks = e.getDuration();
		if ((e = me.getEffect(MobEffects.ABSORPTION)) != null) s.absorbTicks = e.getDuration();
		return s;
	}

	private static State copyTemplate(Player p) {
		State t = template, s = new State();
		s.name = p.getName().getString();
		s.health = t.health; s.max = t.max; s.absorption = t.absorption;
		s.food = t.food; s.saturation = t.saturation;
		s.armor = t.armor; s.toughness = t.toughness;
		s.epfAll = t.epfAll; s.epfFire = t.epfFire; s.epfBlast = t.epfBlast; s.epfProjectile = t.epfProjectile; s.epfFall = t.epfFall;
		s.regenAmp = t.regenAmp; s.regenTicks = t.regenTicks; s.resistAmp = t.resistAmp; s.resistTicks = t.resistTicks;
		s.fireResTicks = t.fireResTicks; s.absorbTicks = t.absorbTicks;
		return s;
	}

	private static int level(ItemStack stack, ResourceKey<Enchantment> key) {
		Minecraft mc = Minecraft.getInstance();
		if (stack.isEmpty() || mc.level == null) return 0;
		try {
			Holder<Enchantment> h = mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
			return EnchantmentHelper.getItemEnchantmentLevel(h, stack);
		} catch (Exception ex) {
			return 0;
		}
	}

	// ---------------------------------------------------------------- reading

	/** The health to show for this entity (predicted for other players when on). */
	public static float health(LivingEntity e, float real) {
		State s = state(e);
		return s != null ? s.health : real;
	}

	public static float absorption(LivingEntity e, float real) {
		State s = state(e);
		return s != null ? s.absorption : real;
	}

	public static float max(LivingEntity e, float real) {
		State s = state(e);
		return s != null ? s.max : real;
	}

	private static State state(LivingEntity e) {
		if (!active() || !(e instanceof Player) || e == Minecraft.getInstance().player || e instanceof PreviewPlayer) return null;
		return getOrCreate((Player) e);
	}

	private static State getOrCreate(Player p) {
		State s = STATES.get(p.getUUID());
		if (s == null) {
			Minecraft mc = Minecraft.getInstance();
			if (template == null && mc.player != null) template = snapshot(mc.player);
			if (template == null) return null;
			// Someone who loads in after the reset: assume they match you as of the reset.
			s = copyTemplate(p);
			STATES.put(p.getUUID(), s);
		}
		return s;
	}

	// ---------------------------------------------------------------- your hits

	/** Called when you swing at something: work out the damage now, before the swing resets your cooldown. */
	public static void onAttack(Player me, Entity target) {
		if (!(target instanceof Player tp)) return;
		lastTarget = tp.getUUID();
		lastTargetName = tp.getName().getString();
		targetUnloaded = false;
		warnedUnloaded = false;
		if (!active()) return;

		float scale = me.getAttackStrengthScale(0.5f);
		float base = (float) me.getAttributeValue(Attributes.ATTACK_DAMAGE);
		ItemStack weapon = me.getMainHandItem();
		float ench = level(weapon, Enchantments.SHARPNESS) > 0 ? 0.5f * level(weapon, Enchantments.SHARPNESS) + 0.5f : 0f;

		float dmg = base * (0.2f + scale * scale * 0.8f);
		ench *= scale;
		boolean crit = scale > 0.9f && me.fallDistance > 0 && !me.onGround() && !me.onClimbable() && !me.isInWater()
			&& !me.hasEffect(MobEffects.BLINDNESS) && !me.isPassenger() && !me.isSprinting();
		if (crit) dmg *= 1.5f;
		dmg += ench;

		// Mace smash: extra damage from how far you've fallen.
		if (weapon.is(Items.MACE) && me.fallDistance > 1.5) {
			double f = me.fallDistance;
			double bonus = f <= 3 ? 4 * f : f <= 8 ? 12 + 2 * (f - 3) : 22 + (f - 8);
			bonus += 0.5 * level(weapon, Enchantments.DENSITY) * f;
			dmg += (float) bonus;
		}
		pendingTarget = tp.getId();
		pendingDamage = dmg;
		pendingTick = tick;
	}

	// ---------------------------------------------------------------- damage events

	/** The server tells every nearby client when an entity takes damage, and what kind. */
	public static void onDamageEvent(LivingEntity e, DamageSource source) {
		if (!active() || !(e instanceof Player p) || p == Minecraft.getInstance().player) return;
		State s = getOrCreate(p);
		if (s == null || s.dead) return;
		Minecraft mc = Minecraft.getInstance();
		Entity cause = source.getEntity();
		boolean mine = cause != null && cause == mc.player;

		float raw;
		if (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MACE_SMASH)) {
			if (!mine || pendingTarget != p.getId() || tick - pendingTick > 20) return; // someone else's hit
			raw = pendingDamage;
			pendingTarget = -1;
		} else if (source.is(DamageTypeTags.IS_PROJECTILE)) {
			if (!mine) return; // someone else's arrow
			raw = projectile(source.getDirectEntity());
		} else if (source.is(DamageTypeTags.IS_FALL)) {
			raw = fall(s, p);
		} else if (source.is(DamageTypes.LAVA)) {
			raw = 4f;
		} else if (source.is(DamageTypes.LIGHTNING_BOLT)) {
			raw = 5f;
		} else if (source.is(DamageTypes.DROWN)) {
			raw = 2f;
		} else if (source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.CAMPFIRE)
			|| source.is(DamageTypes.HOT_FLOOR) || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.SWEET_BERRY_BUSH)
			|| source.is(DamageTypes.FREEZE) || source.is(DamageTypes.STARVE) || source.is(DamageTypes.MAGIC)
			|| source.is(DamageTypes.WITHER)) {
			raw = 1f;
		} else {
			return; // other players, mobs, explosions and anything else we can't work out
		}
		applyDamage(s, raw, source);
	}

	private static float projectile(Entity direct) {
		if (!(direct instanceof AbstractArrow arrow)) return 0f;
		double speed = arrow.getDeltaMovement().length();
		// Base arrow damage is 2, plus Power from your bow (the server doesn't send the arrow's own value).
		double base = 2.0;
		Player me = Minecraft.getInstance().player;
		if (me != null) {
			int power = Math.max(level(me.getMainHandItem(), Enchantments.POWER), level(me.getOffhandItem(), Enchantments.POWER));
			if (power > 0) base += 0.5 * power + 0.5;
		}
		float dmg = (float) Math.ceil(Math.max(0, Math.min(speed * base, Integer.MAX_VALUE)));
		if (arrow.isCritArrow()) dmg += dmg / 4f + 1f; // average of the random crit bonus
		return dmg;
	}

	private static float fall(State s, Player p) {
		if (Double.isNaN(s.peakY)) return 0f;
		double dist = s.peakY - p.getY();
		s.peakY = p.getY();
		return (float) Math.max(0, Math.ceil(dist - 3.0));
	}

	private static void applyDamage(State s, float raw, DamageSource source) {
		float dmg = raw;
		if (dmg <= 0) return;
		boolean fire = source.is(DamageTypeTags.IS_FIRE);
		if (fire && s.fireResTicks > 0) return;

		// Armour
		if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) {
			float f = 2f + s.toughness / 4f;
			float eff = Math.max(s.armor * 0.2f, Math.min(20f, s.armor - dmg / f));
			dmg *= 1f - eff / 25f;
		}
		// Resistance
		if (s.resistAmp >= 0 && s.resistTicks > 0 && !source.is(DamageTypeTags.BYPASSES_RESISTANCE)) {
			dmg *= Math.max(0f, 25f - (s.resistAmp + 1) * 5f) / 25f;
		}
		// Protection enchantments
		if (!source.is(DamageTypeTags.BYPASSES_ENCHANTMENTS)) {
			int epf = s.epfAll;
			if (fire) epf += s.epfFire;
			if (source.is(DamageTypeTags.IS_EXPLOSION)) epf += s.epfBlast;
			if (source.is(DamageTypeTags.IS_PROJECTILE)) epf += s.epfProjectile;
			if (source.is(DamageTypeTags.IS_FALL)) epf += s.epfFall;
			epf = Math.min(20, epf);
			dmg *= 1f - epf / 25f;
		}
		if (dmg <= 0) return;

		// Hit cooldown: within 10 ticks of the last hit, only a stronger hit counts, and only the difference.
		if (tick - s.lastHurtTick < 10) {
			if (dmg <= s.lastHurtAmount) return;
			float extra = dmg - s.lastHurtAmount;
			s.lastHurtAmount = dmg;
			dmg = extra;
		} else {
			s.lastHurtTick = tick;
			s.lastHurtAmount = dmg;
		}

		float fromAbsorb = Math.min(s.absorption, dmg);
		s.absorption -= fromAbsorb;
		s.health = Math.max(0f, s.health - (dmg - fromAbsorb));
		s.exhaustion += 0.1f;
		if (s.health <= 0f) s.dead = true;
	}

	// ---------------------------------------------------------------- every tick

	public static void tick(Minecraft mc) {
		tick++;
		if (mc.level == null || mc.player == null) {
			STATES.clear();
			template = null;
			return;
		}
		if (!active()) return;
		LightHealthConfig c = LightHealthConfig.get();

		Map<UUID, Player> loaded = new HashMap<>();
		for (Player p : mc.level.players()) if (p != mc.player) loaded.put(p.getUUID(), p);

		for (Map.Entry<UUID, State> en : STATES.entrySet()) {
			State s = en.getValue();
			Player p = loaded.get(en.getKey());
			if (p != null) watch(s, p);
			if (s.dead) {
				// Back alive (respawned): assume they match you again.
				if (p != null && p.isAlive() && template != null) en.setValue(copyTemplate(p));
				continue;
			}
			effects(s);
			if (c.predictRegen) hunger(s);
		}

		// Warn if the last player you hit is no longer loaded.
		if (lastTarget != null) {
			boolean present = loaded.containsKey(lastTarget);
			targetUnloaded = !present;
			if (!present && !warnedUnloaded && c.predictWarn) {
				warnedUnloaded = true;
				mc.player.displayClientMessage(Component.literal("\u26A0 " + lastTargetName
					+ " unloaded - their predicted health can't see damage until they're back"), true);
			}
			if (present) warnedUnloaded = false;
		}
	}

	private static void watch(State s, Player p) {
		double x = p.getX(), y = p.getY(), z = p.getZ();
		if (!s.seen) { s.lastX = x; s.lastY = y; s.lastZ = z; s.seen = true; s.peakY = y; }
		boolean ground = p.onGround();
		// Highest point since leaving the ground, for fall damage.
		if (ground) {
			if (s.wasOnGround) s.peakY = y;
		} else {
			if (s.wasOnGround && y > s.lastY && LightHealthConfig.get().predictRegen) {
				s.exhaustion += p.isSprinting() ? 0.2f : 0.05f; // jump
			}
			s.peakY = Double.isNaN(s.peakY) ? y : Math.max(s.peakY, y);
		}
		if (p.isInWater() || p.onClimbable()) s.peakY = y;
		// Sprinting costs hunger by distance.
		if (p.isSprinting()) {
			double dx = x - s.lastX, dz = z - s.lastZ;
			s.exhaustion += 0.1f * (float) Math.sqrt(dx * dx + dz * dz);
		}
		s.wasOnGround = ground;
		s.lastX = x; s.lastY = y; s.lastZ = z;

		// Eating and drinking: count how long they've been using a food or potion.
		if (p.isUsingItem()) {
			ItemStack use = p.getUseItem();
			if (!ItemStack.isSameItem(use, s.usingItem)) { s.usingItem = use.copy(); s.usingTicks = 0; }
			s.usingTicks++;
		} else if (!s.usingItem.isEmpty()) {
			int need = s.usingItem.getUseDuration(p);
			if (need > 0 && s.usingTicks >= need - 2) consumed(s, s.usingItem);
			s.usingItem = ItemStack.EMPTY;
			s.usingTicks = 0;
		}
	}

	private static void consumed(State s, ItemStack stack) {
		FoodProperties food = stack.get(DataComponents.FOOD);
		if (food != null) {
			s.food = Math.min(20, s.food + food.nutrition());
			s.saturation = Math.min(s.food, s.saturation + food.saturation());
		}
		if (stack.is(Items.GOLDEN_APPLE)) {
			regen(s, 1, 100);
			absorb(s, 4f, 2400);
		} else if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
			regen(s, 1, 400);
			absorb(s, 16f, 2400);
			s.resistAmp = Math.max(s.resistAmp, 0); s.resistTicks = Math.max(s.resistTicks, 6000);
			s.fireResTicks = Math.max(s.fireResTicks, 6000);
		}
		PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
		if (potion != null) {
			for (MobEffectInstance e : potion.getAllEffects()) {
				Holder<MobEffect> t = e.getEffect();
				if (t.value() == MobEffects.INSTANT_HEALTH.value()) heal(s, 4 << e.getAmplifier());
				else if (t.value() == MobEffects.REGENERATION.value()) regen(s, e.getAmplifier(), e.getDuration());
				else if (t.value() == MobEffects.ABSORPTION.value()) absorb(s, 4f * (e.getAmplifier() + 1), e.getDuration());
				else if (t.value() == MobEffects.RESISTANCE.value()) { s.resistAmp = Math.max(s.resistAmp, e.getAmplifier()); s.resistTicks = Math.max(s.resistTicks, e.getDuration()); }
				else if (t.value() == MobEffects.FIRE_RESISTANCE.value()) s.fireResTicks = Math.max(s.fireResTicks, e.getDuration());
			}
		}
	}

	private static void regen(State s, int amp, int ticks) {
		if (amp > s.regenAmp || ticks > s.regenTicks) { s.regenAmp = Math.max(s.regenAmp, amp); s.regenTicks = Math.max(s.regenTicks, ticks); }
	}

	private static void absorb(State s, float amount, int ticks) {
		s.absorption = Math.max(s.absorption, amount);
		s.absorbTicks = Math.max(s.absorbTicks, ticks);
	}

	private static void heal(State s, float amount) {
		s.health = Math.min(s.max, s.health + amount);
	}

	private static void effects(State s) {
		if (s.regenTicks > 0) {
			int interval = Math.max(1, 50 >> Math.max(0, s.regenAmp));
			if (s.regenTicks % interval == 0) heal(s, 1f);
			if (--s.regenTicks <= 0) s.regenAmp = -1;
		}
		if (s.resistTicks > 0 && --s.resistTicks <= 0) s.resistAmp = -1;
		if (s.fireResTicks > 0) s.fireResTicks--;
		if (s.absorbTicks > 0 && --s.absorbTicks <= 0) s.absorption = 0f;
	}

	/** Vanilla hunger and natural regeneration, tick by tick. */
	private static void hunger(State s) {
		if (s.exhaustion > 4f) {
			s.exhaustion -= 4f;
			if (s.saturation > 0f) s.saturation = Math.max(s.saturation - 1f, 0f);
			else s.food = Math.max(s.food - 1, 0);
		}
		boolean hurt = s.health > 0f && s.health < s.max;
		if (s.saturation > 0f && hurt && s.food >= 20) {
			if (++s.foodTimer >= 10) {
				float f = Math.min(s.saturation, 6f);
				heal(s, f / 6f);
				s.exhaustion += f;
				s.foodTimer = 0;
			}
		} else if (s.food >= 18 && hurt) {
			if (++s.foodTimer >= 80) {
				heal(s, 1f);
				s.exhaustion += 6f;
				s.foodTimer = 0;
			}
		} else {
			s.foodTimer = 0;
		}
	}
}
