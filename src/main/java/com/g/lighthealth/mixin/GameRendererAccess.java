package com.g.lighthealth.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRenderer.class)
public interface GameRendererAccess {
	@Invoker("getFov")
	float lighthealth$getFov(Camera camera, float partialTick, boolean useFovSetting);

	@Accessor("mainCamera")
	Camera lighthealth$getMainCamera();
}
