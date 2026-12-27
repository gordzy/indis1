package com.g.lighthealth.mixin;

import com.g.lighthealth.HealthHolder;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public class LivingEntityRenderStateMixin implements HealthHolder {
	@Unique private float lighthealth$health;
	@Unique private float lighthealth$maxHealth;
	@Unique private float lighthealth$absorption;
	@Unique private boolean lighthealth$show;
	@Unique private boolean lighthealth$mob;
	@Unique private int lighthealth$id = -1;
	@Unique private final float[] lighthealth$real = new float[3];

	@Override
	public void lighthealth$set(float health, float maxHealth, float absorption, boolean show, boolean mob) {
		this.lighthealth$mob = mob;
		this.lighthealth$health = health;
		this.lighthealth$maxHealth = maxHealth;
		this.lighthealth$absorption = absorption;
		this.lighthealth$show = show;
	}

	@Override public float lighthealth$health() { return lighthealth$health; }
	@Override public float lighthealth$maxHealth() { return lighthealth$maxHealth; }
	@Override public float lighthealth$absorption() { return lighthealth$absorption; }
	@Override public boolean lighthealth$show() { return lighthealth$show; }
	@Override public boolean lighthealth$mob() { return lighthealth$mob; }
	@Override public void lighthealth$setId(int id) { this.lighthealth$id = id; }
	@Override public int lighthealth$id() { return lighthealth$id; }
	@Override public void lighthealth$setReal(float health, float max, float absorption) {
		lighthealth$real[0] = health; lighthealth$real[1] = max; lighthealth$real[2] = absorption;
	}
	@Override public float[] lighthealth$real() { return lighthealth$real; }
}
