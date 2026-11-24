package com.g.lighthealth.mixin;

import com.g.lighthealth.LightHealthConfig;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clears the scoreboard "below name" text if asked, and adds the number to the name tag for left/right of name. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void lighthealth$hideScore(Avatar avatar, AvatarRenderState state, float partialTick, CallbackInfo ci) {
		if (LightHealthConfig.get().hideBelowName) {
			state.scoreText = null;
		}
		com.g.lighthealth.NameTagNumber.apply(state);
	}
}
