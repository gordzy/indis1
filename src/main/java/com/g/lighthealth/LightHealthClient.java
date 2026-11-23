package com.g.lighthealth;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.network.chat.Component;

public class LightHealthClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		LightHealthConfig.load();

		// /lighthealth                      -> show current settings
		// /lighthealth toggle               -> on/off
		// /lighthealth height <-5..5>       -> blocks up (+) or down (-)
		// /lighthealth scale <0.1..1.0>     -> 1.0 normal, 0.1 = 10%
		// /lighthealth invisible <true|false>
		// /lighthealth belowname <true|false>  -> true hides the server's below-name score line
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
			dispatcher.register(ClientCommandManager.literal("lighthealth")
				.executes(ctx -> {
					LightHealthConfig c = LightHealthConfig.get();
					ctx.getSource().sendFeedback(Component.literal(
						"enabled=" + c.enabled + " height=" + c.height + " scale=" + c.scale
							+ " invisible=" + c.showInvisible + " belowname-hidden=" + c.hideBelowName));
					return 1;
				})
				.then(ClientCommandManager.literal("toggle").executes(ctx -> {
					LightHealthConfig c = LightHealthConfig.get();
					c.enabled = !c.enabled;
					LightHealthConfig.save();
					ctx.getSource().sendFeedback(Component.literal("Health indicators " + (c.enabled ? "on" : "off")));
					return 1;
				}))
				.then(ClientCommandManager.literal("height")
					.then(ClientCommandManager.argument("blocks", FloatArgumentType.floatArg(-5f, 5f)).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.height = FloatArgumentType.getFloat(ctx, "blocks");
						LightHealthConfig.save();
						ctx.getSource().sendFeedback(Component.literal("Height set to " + c.height));
						return 1;
					})))
				.then(ClientCommandManager.literal("scale")
					.then(ClientCommandManager.argument("value", FloatArgumentType.floatArg(0.1f, 1.0f)).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.scale = FloatArgumentType.getFloat(ctx, "value");
						LightHealthConfig.save();
						ctx.getSource().sendFeedback(Component.literal("Scale set to " + c.scale));
						return 1;
					})))
				.then(ClientCommandManager.literal("invisible")
					.then(ClientCommandManager.argument("show", BoolArgumentType.bool()).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.showInvisible = BoolArgumentType.getBool(ctx, "show");
						LightHealthConfig.save();
						ctx.getSource().sendFeedback(Component.literal(
							"Invisible players " + (c.showInvisible ? "shown" : "hidden")));
						return 1;
					})))
				.then(ClientCommandManager.literal("belowname")
					.then(ClientCommandManager.argument("hide", BoolArgumentType.bool()).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.hideBelowName = BoolArgumentType.getBool(ctx, "hide");
						LightHealthConfig.save();
						ctx.getSource().sendFeedback(Component.literal(
							"Server below-name score " + (c.hideBelowName ? "hidden" : "shown")));
						return 1;
					})))));
	}
}
