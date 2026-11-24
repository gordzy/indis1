package com.g.lighthealth;

/**
 * Duck interface mixed into LivingEntityRenderState. In 1.21.11 the renderer only sees the
 * render state, not the entity, so health is copied across during extractRenderState.
 */
public interface HealthHolder {
	void lighthealth$set(float health, float maxHealth, float absorption, boolean show, boolean mob);

	float lighthealth$health();

	float lighthealth$maxHealth();

	float lighthealth$absorption();

	boolean lighthealth$show();

	boolean lighthealth$mob();

	void lighthealth$setId(int id);

	int lighthealth$id();
}
