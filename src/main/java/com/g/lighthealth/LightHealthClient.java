package com.g.lighthealth;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

public class LightHealthClient implements ClientModInitializer {
	public static final String NAME = "Light Health Indicators";

	private static KeyMapping toggleKey;
	private static boolean openMenuNextTick = false;

	@Override
	public void onInitializeClient() {
		LightHealthConfig.load();

		// Keybind: unbound by default, set it in Options > Controls > Key Binds.
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("lighthealth", "main"));
		toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.lighthealth.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, category));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (toggleKey.consumeClick()) {
				LightHealthConfig c = LightHealthConfig.get();
				c.enabled = !c.enabled;
				LightHealthConfig.save();
				if (client.player != null) {
					client.player.displayClientMessage(Component.literal("Health indicators " + (c.enabled ? "on" : "off")), true);
				}
			}
			// The chat screen closes after a command runs, so open the menu a tick later.
			if (openMenuNextTick) {
				openMenuNextTick = false;
				client.setScreen(new LightHealthScreen(null));
			}
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
			dispatcher.register(ClientCommandManager.literal("indicator")
				.executes(ctx -> {
					openMenuNextTick = true;
					return 1;
				})
				.then(ClientCommandManager.literal("status").executes(ctx -> {
					LightHealthConfig c = LightHealthConfig.get();
					say(ctx, "enabled=" + c.enabled + " height=" + c.height + " scale=" + c.scale
						+ " spacing=" + c.spacing + " invisible=" + c.showInvisible
						+ " belowname-hidden=" + c.hideBelowName + " mobs=" + c.showMobs
						+ " mob-overrides=" + c.mobOverrides);
					return 1;
				}))
				.then(ClientCommandManager.literal("toggle").executes(ctx -> {
					LightHealthConfig c = LightHealthConfig.get();
					c.enabled = !c.enabled;
					LightHealthConfig.save();
					say(ctx, "Health indicators " + (c.enabled ? "on" : "off"));
					return 1;
				}))
				.then(ClientCommandManager.literal("height")
					.then(ClientCommandManager.argument("blocks", FloatArgumentType.floatArg(-5f, 5f)).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.height = FloatArgumentType.getFloat(ctx, "blocks");
						LightHealthConfig.save();
						say(ctx, "Height offset set to " + c.height);
						return 1;
					})))
				.then(ClientCommandManager.literal("scale")
					.then(ClientCommandManager.argument("value", FloatArgumentType.floatArg(0.1f, 1.0f)).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.scale = FloatArgumentType.getFloat(ctx, "value");
						LightHealthConfig.save();
						say(ctx, "Scale set to " + c.scale);
						return 1;
					})))
				.then(ClientCommandManager.literal("spacing")
					.then(ClientCommandManager.argument("value", FloatArgumentType.floatArg(0f, 2f)).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.spacing = FloatArgumentType.getFloat(ctx, "value");
						LightHealthConfig.save();
						say(ctx, "Heart spacing set to " + c.spacing);
						return 1;
					})))
				.then(ClientCommandManager.literal("invisible")
					.then(ClientCommandManager.argument("show", BoolArgumentType.bool()).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.showInvisible = BoolArgumentType.getBool(ctx, "show");
						LightHealthConfig.save();
						say(ctx, "Invisible entities with armour or glowing: " + (c.showInvisible ? "shown" : "hidden"));
						return 1;
					})))
				.then(ClientCommandManager.literal("belowname")
					.then(ClientCommandManager.argument("hide", BoolArgumentType.bool()).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.hideBelowName = BoolArgumentType.getBool(ctx, "hide");
						LightHealthConfig.save();
						say(ctx, "Server below-name score " + (c.hideBelowName ? "hidden" : "shown"));
						return 1;
					})))
				.then(ClientCommandManager.literal("mobs")
					.then(ClientCommandManager.literal("reset").executes(ctx -> {
						LightHealthConfig.get().mobOverrides.clear();
						LightHealthConfig.save();
						say(ctx, "Cleared all per-mob settings");
						return 1;
					}))
					.then(ClientCommandManager.argument("show", BoolArgumentType.bool()).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.showMobs = BoolArgumentType.getBool(ctx, "show");
						LightHealthConfig.save();
						say(ctx, "Mobs " + (c.showMobs ? "shown" : "hidden") + " (per-mob settings still apply)");
						return 1;
					})))
				.then(ClientCommandManager.literal("mob")
					.then(ClientCommandManager.argument("id", IdentifierArgument.id())
						.suggests((ctx, b) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.ENTITY_TYPE.keySet(), b))
						.then(ClientCommandManager.literal("on").executes(ctx -> setMob(ctx, Boolean.TRUE)))
						.then(ClientCommandManager.literal("off").executes(ctx -> setMob(ctx, Boolean.FALSE)))
						.then(ClientCommandManager.literal("default").executes(ctx -> setMob(ctx, null)))))
				.then(ClientCommandManager.literal("debug").executes(ctx -> {
					Entity e = Minecraft.getInstance().crosshairPickEntity;
					if (e instanceof LivingEntity l) {
						say(ctx, BuiltInRegistries.ENTITY_TYPE.getKey(l.getType()) + " health=" + l.getHealth()
							+ " max=" + l.getMaxHealth() + " absorption=" + l.getAbsorptionAmount());
					} else {
						say(ctx, "Look at a player or mob first");
					}
					return 1;
				}))));
	}

	private static int setMob(CommandContext<FabricClientCommandSource> ctx, Boolean value) {
		Identifier id = ctx.getArgument("id", Identifier.class);
		LightHealthConfig c = LightHealthConfig.get();
		if (value == null) c.mobOverrides.remove(id.toString());
		else c.mobOverrides.put(id.toString(), value);
		LightHealthConfig.save();
		say(ctx, id + ": " + (value == null ? "uses the mobs default" : (value ? "shown" : "hidden")));
		return 1;
	}

	private static void say(CommandContext<FabricClientCommandSource> ctx, String msg) {
		ctx.getSource().sendFeedback(Component.literal("[" + NAME + "] " + msg));
	}
}
