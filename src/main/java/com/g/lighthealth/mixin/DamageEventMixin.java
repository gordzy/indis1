package com.g.lighthealth.mixin;

import com.g.lighthealth.PredictiveHealth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server tells nearby clients whenever an entity is hurt, with the kind of damage. Predictive health uses it. */
@Mixin(LivingEntity.class)
public abstract class DamageEventMixin {
	@Inject(method = "handleDamageEvent", at = @At("HEAD"))
	private void lighthealth$damage(DamageSource source, CallbackInfo ci) {
		PredictiveHealth.onDamageEvent((LivingEntity) (Object) this, source);
	}
}
