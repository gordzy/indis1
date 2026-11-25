package com.g.lighthealth.mixin;

import com.g.lighthealth.JoinedName;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Same for named mobs. */
@Mixin(Entity.class)
public abstract class EntityNameMixin {
	@Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
	private void lighthealth$join(CallbackInfoReturnable<Component> cir) {
		if ((Object) this instanceof Player) return;
		cir.setReturnValue(JoinedName.apply((Entity) (Object) this, cir.getReturnValue()));
	}
}
