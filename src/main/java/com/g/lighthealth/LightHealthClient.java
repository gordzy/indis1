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

import java.util.ArrayList;
import java.util.List;

public class LightHealthClient implements ClientModInitializer {
	public static final String NAME = "Popper's Health Indicators";

	private static final List<Runnable> KEY_ACTIONS = new ArrayList<>();
	private static final List<KeyMapping> KEYS = new ArrayList<>();
	private static boolean openMenuNextTick = false;
	private static boolean openHudEditNextTick = false;
	private static KeyMapping.Category category;

	@Override
	public void onInitializeClient() {
		LightHealthConfig.load();
		category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("lighthealth", "main"));

		// Every keybind is unbound by default. Set them in the menu (Key binds...) or Options > Controls.
		key("toggle", () -> flip("Health indicators", c -> c.enabled = !c.enabled, c -> c.enabled));
		key("menu", () -> Minecraft.getInstance().setScreen(new LightHealthScreen(null)));
		key("hearts", () -> flip("Hearts", c -> c.showHearts = !c.showHearts, c -> c.showHearts));
		key("number", () -> flip("Number", c -> c.showNumber = !c.showNumber, c -> c.showNumber));
		key("number_pos", () -> {
			LightHealthConfig c = LightHealthConfig.get();
			var v = LightHealthConfig.NumberPos.values();
			c.numberPos = v[(c.numberPos.ordinal() + 1) % v.length];
			LightHealthConfig.save();
			bar("Number: " + c.numberPos.label.toLowerCase());
		});
		key("hud", () -> {
			LightHealthConfig c = LightHealthConfig.get();
			var v = LightHealthConfig.HudMode.values();
			c.hudMode = v[(c.hudMode.ordinal() + 1) % v.length];
			LightHealthConfig.save();
			bar("On-screen number: " + c.hudMode.label.toLowerCase());
		});
		key("predict_toggle", () -> {
			LightHealthConfig c = LightHealthConfig.get();
			c.predictive = !c.predictive;
			LightHealthConfig.save();
			if (c.predictive) PredictiveHealth.reset();
			bar("Predictive health: " + (c.predictive ? "on (everyone reset to your health)" : "off"));
		});
		key("predict_dual", () -> flip("Dual bar", c -> c.predictDual = !c.predictDual, c -> c.predictDual));
		key("predict_reset", () -> {
			PredictiveHealth.reset();
			bar("Predictions reset: everyone loaded now matches your health, hunger and armour");
		});
		key("hud_edit", () -> Minecraft.getInstance().setScreen(new HudEditScreen(null)));
		key("mobs", () -> flip("Mobs", c -> c.showMobs = !c.showMobs, c -> c.showMobs));
		key("invisible", () -> flip("Invisible (armour/glow)", c -> c.showInvisible = !c.showInvisible, c -> c.showInvisible));
		key("belowname", () -> flip("Hide below-name", c -> c.hideBelowName = !c.hideBelowName, c -> c.hideBelowName));
		key("exact_others", () -> flip("Exact health (others)", c -> c.exactOthers = !c.exactOthers, c -> c.exactOthers));
		key("exact_self", () -> flip("Exact health (own bar)", c -> c.exactSelf = !c.exactSelf, c -> c.exactSelf));
		key("height_up", () -> nudge("Height", 0.05f, true));
		key("height_down", () -> nudge("Height", -0.05f, true));
		key("scale_up", () -> nudge("Scale", 0.05f, false));
		key("scale_down", () -> nudge("Scale", -0.05f, false));

		net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, delta) -> HudNumber.render(g));
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && entity instanceof LivingEntity le) { PredictiveHealth.onAttack(player, le); HudNumber.onHit(le); }
			return net.minecraft.world.InteractionResult.PASS;
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			PredictiveHealth.tick(client);
			for (int i = 0; i < KEYS.size(); i++) {
				while (KEYS.get(i).consumeClick()) KEY_ACTIONS.get(i).run();
			}
			if (openHudEditNextTick) {
				openHudEditNextTick = false;
				client.setScreen(new HudEditScreen(null));
			}
			if (openMenuNextTick) {
				openMenuNextTick = false;
				client.setScreen(new LightHealthScreen(null));
			}
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
			dispatcher.register(ClientCommandManager.literal("indicator")
				.executes(ctx -> { openMenuNextTick = true; return 1; })
				.then(ClientCommandManager.literal("status").executes(ctx -> {
					LightHealthConfig c = LightHealthConfig.get();
					say(ctx, "enabled=" + c.enabled + " hearts=" + c.showHearts + " number=" + c.showNumber
						+ " number-position=" + c.numberPos + " number-size=" + c.numberScale + " hud=" + c.hudMode + " per-row=" + c.heartsPerRow + " height=" + c.height + " scale=" + c.scale
						+ " spacing=" + c.spacing + " invisible=" + c.showInvisible + " belowname-hidden=" + c.hideBelowName
						+ " mobs=" + c.showMobs + " exact-others=" + c.exactOthers + " exact-self=" + c.exactSelf
						+ " colour-by-health=" + c.gradientNumber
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
				.then(boolSetting("hearts", (c, v) -> c.showHearts = v))
				.then(ClientCommandManager.literal("number")
					.then(floatSetting("size", 0.5f, 2.0f, (c, v) -> c.numberScale = v))
					.then(ClientCommandManager.literal("above").executes(ctx -> { LightHealthConfig.get().numberPos = LightHealthConfig.NumberPos.ABOVE_NAME; LightHealthConfig.save(); say(ctx, "Number: " + LightHealthConfig.NumberPos.ABOVE_NAME.label.toLowerCase()); return 1; }))
					.then(ClientCommandManager.literal("left_name").executes(ctx -> { LightHealthConfig.get().numberPos = LightHealthConfig.NumberPos.LEFT_OF_NAME; LightHealthConfig.save(); say(ctx, "Number: " + LightHealthConfig.NumberPos.LEFT_OF_NAME.label.toLowerCase()); return 1; }))
					.then(ClientCommandManager.literal("right_name").executes(ctx -> { LightHealthConfig.get().numberPos = LightHealthConfig.NumberPos.RIGHT_OF_NAME; LightHealthConfig.save(); say(ctx, "Number: " + LightHealthConfig.NumberPos.RIGHT_OF_NAME.label.toLowerCase()); return 1; }))
					.then(ClientCommandManager.literal("above_hearts").executes(ctx -> { LightHealthConfig.get().numberPos = LightHealthConfig.NumberPos.ABOVE_HEARTS; LightHealthConfig.save(); say(ctx, "Number: " + LightHealthConfig.NumberPos.ABOVE_HEARTS.label.toLowerCase()); return 1; }))
					.then(ClientCommandManager.literal("left").executes(ctx -> { LightHealthConfig.get().numberPos = LightHealthConfig.NumberPos.LEFT_OF_HEARTS; LightHealthConfig.save(); say(ctx, "Number: " + LightHealthConfig.NumberPos.LEFT_OF_HEARTS.label.toLowerCase()); return 1; }))
					.then(ClientCommandManager.literal("right").executes(ctx -> { LightHealthConfig.get().numberPos = LightHealthConfig.NumberPos.RIGHT_OF_HEARTS; LightHealthConfig.save(); say(ctx, "Number: " + LightHealthConfig.NumberPos.RIGHT_OF_HEARTS.label.toLowerCase()); return 1; }))
					.then(ClientCommandManager.argument("value", BoolArgumentType.bool()).executes(ctx -> {
						LightHealthConfig.get().showNumber = BoolArgumentType.getBool(ctx, "value");
						LightHealthConfig.save();
						say(ctx, "Number " + (LightHealthConfig.get().showNumber ? "on" : "off"));
						return 1;
					})))
				.then(ClientCommandManager.literal("predict")
					.then(ClientCommandManager.literal("on").executes(ctx -> { LightHealthConfig.get().predictive = true; LightHealthConfig.save(); PredictiveHealth.reset(); say(ctx, "Predictive health on - everyone loaded now matches you"); return 1; }))
					.then(ClientCommandManager.literal("off").executes(ctx -> { LightHealthConfig.get().predictive = false; LightHealthConfig.save(); say(ctx, "Predictive health off"); return 1; }))
					.then(ClientCommandManager.literal("reset").executes(ctx -> { PredictiveHealth.reset(); say(ctx, "Predictions reset - everyone loaded now matches you"); return 1; }))
					.then(boolSetting("regen", (c, v) -> c.predictRegen = v))
					.then(boolSetting("dual", (c, v) -> c.predictDual = v)))
				.then(ClientCommandManager.literal("hud")
					.then(ClientCommandManager.literal("edit").executes(ctx -> { openHudEditNextTick = true; return 1; }))
					.then(ClientCommandManager.literal("off").executes(ctx -> hud(ctx, LightHealthConfig.HudMode.OFF)))
					.then(ClientCommandManager.literal("self").executes(ctx -> hud(ctx, LightHealthConfig.HudMode.SELF)))
					.then(ClientCommandManager.literal("target").executes(ctx -> hud(ctx, LightHealthConfig.HudMode.TARGET)))
					.then(ClientCommandManager.literal("both").executes(ctx -> hud(ctx, LightHealthConfig.HudMode.BOTH))))
				.then(ClientCommandManager.literal("perrow")
					.then(ClientCommandManager.argument("value", com.mojang.brigadier.arguments.IntegerArgumentType.integer(10, 50)).executes(ctx -> {
						LightHealthConfig.get().heartsPerRow = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "value");
						LightHealthConfig.save();
						say(ctx, "Hearts per row set to " + LightHealthConfig.get().heartsPerRow);
						return 1;
					})))
				.then(floatSetting("height", -5f, 5f, (c, v) -> c.height = v))
				.then(floatSetting("size", 0.1f, 1.5f, (c, v) -> c.scale = v))
				.then(floatSetting("spacing", 0f, 1.5f, (c, v) -> c.spacing = v))
				.then(boolSetting("invisible", (c, v) -> c.showInvisible = v))
				.then(boolSetting("belowname", (c, v) -> c.hideBelowName = v))
				.then(ClientCommandManager.literal("exact")
					.then(boolSetting("others", (c, v) -> c.exactOthers = v))
					.then(boolSetting("self", (c, v) -> c.exactSelf = v)))
				.then(ClientCommandManager.literal("mobs")
					.then(boolSetting("hearts", (c, v) -> c.mobHearts = v))
					.then(boolSetting("number", (c, v) -> c.mobNumber = v))
					.then(ClientCommandManager.literal("reset").executes(ctx -> {
						LightHealthConfig.get().mobOverrides.clear();
						LightHealthConfig.save();
						say(ctx, "Cleared all per-mob settings");
						return 1;
					}))
					.then(ClientCommandManager.argument("value", BoolArgumentType.bool()).executes(ctx -> {
						LightHealthConfig c = LightHealthConfig.get();
						c.showMobs = BoolArgumentType.getBool(ctx, "value");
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

	private interface FloatSetter { void set(LightHealthConfig c, float v); }
	private interface BoolSetter { void set(LightHealthConfig c, boolean v); }
	private interface Getter { boolean get(LightHealthConfig c); }
	private interface Mutator { void apply(LightHealthConfig c); }

	private static void key(String name, Runnable action) {
		KeyMapping k = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.lighthealth." + name, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, category));
		KEYS.add(k);
		KEY_ACTIONS.add(action);
	}

	private static void flip(String label, Mutator m, Getter g) {
		LightHealthConfig c = LightHealthConfig.get();
		m.apply(c);
		LightHealthConfig.save();
		bar(label + ": " + (g.get(c) ? "on" : "off"));
	}

	private static void nudge(String label, float by, boolean height) {
		LightHealthConfig c = LightHealthConfig.get();
		if (height) c.height += by; else c.scale += by;
		LightHealthConfig.save();
		bar(label + ": " + String.format("%.2f", height ? c.height : c.scale));
	}

	private static void bar(String msg) {
		var p = Minecraft.getInstance().player;
		if (p != null) p.displayClientMessage(Component.literal(msg), true);
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> floatSetting(
			String name, float min, float max, FloatSetter setter) {
		return ClientCommandManager.literal(name)
			.then(ClientCommandManager.argument("value", FloatArgumentType.floatArg(min, max)).executes(ctx -> {
				float v = FloatArgumentType.getFloat(ctx, "value");
				setter.set(LightHealthConfig.get(), v);
				LightHealthConfig.save();
				say(ctx, name + " set to " + v);
				return 1;
			}));
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> boolSetting(
			String name, BoolSetter setter) {
		return ClientCommandManager.literal(name)
			.then(ClientCommandManager.argument("value", BoolArgumentType.bool()).executes(ctx -> {
				boolean v = BoolArgumentType.getBool(ctx, "value");
				setter.set(LightHealthConfig.get(), v);
				LightHealthConfig.save();
				say(ctx, name + " set to " + v);
				return 1;
			}));
	}

	private static int hud(CommandContext<FabricClientCommandSource> ctx, LightHealthConfig.HudMode m) {
		LightHealthConfig.get().hudMode = m;
		LightHealthConfig.save();
		say(ctx, "On-screen number: " + m.label.toLowerCase());
		return 1;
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
