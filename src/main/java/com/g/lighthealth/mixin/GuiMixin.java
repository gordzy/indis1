package com.g.lighthealth.mixin;

import com.g.lighthealth.HeartDrawer;
import com.g.lighthealth.LightHealthConfig;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Exact-health fill on your own health bar. Falls back to vanilla for poison, wither and freezing. */
@Mixin(Hud.class)
public abstract class GuiMixin {
	@Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
	private void lighthealth$ownHearts(GuiGraphicsExtractor g, Player player, int x, int y, int rowHeight, int regenIndex,
			float maxHealth, int lastHealth, int health, int absorption, boolean blinking, CallbackInfo ci) {
		if (!LightHealthConfig.get().exactSelf) return;
		if (player.hasEffect(MobEffects.POISON) || player.hasEffect(MobEffects.WITHER) || player.isFullyFrozen()) return;
		boolean hardcore = player.level().getLevelData().isHardcore();
		HeartDrawer.drawHud(g, x, y, rowHeight, player.getHealth(), maxHealth, player.getAbsorptionAmount(), hardcore);
		ci.cancel();
	}
}
