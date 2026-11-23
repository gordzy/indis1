package com.g.lighthealth;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Settings menu opened with /indicator. */
public class LightHealthScreen extends Screen {
	private final Screen parent;

	public LightHealthScreen(Screen parent) {
		super(Component.literal(LightHealthClient.NAME));
		this.parent = parent;
	}

	@Override
	protected void init() {
		LightHealthConfig c = LightHealthConfig.get();
		int w = 200, h = 20, x = this.width / 2 - w / 2, y = 40, gap = 24;

		addRenderableWidget(CycleButton.onOffBuilder(c.enabled)
			.create(x, y, w, h, Component.literal("Enabled"), (b, v) -> c.enabled = v));
		y += gap;
		addRenderableWidget(new Slider(x, y, w, h, "Height offset", -5, 5, c.height, v -> c.height = v));
		y += gap;
		addRenderableWidget(new Slider(x, y, w, h, "Scale", 0.1, 1.0, c.scale, v -> c.scale = v));
		y += gap;
		addRenderableWidget(new Slider(x, y, w, h, "Heart spacing", 0, 2, c.spacing, v -> c.spacing = v));
		y += gap;
		addRenderableWidget(CycleButton.onOffBuilder(c.showInvisible)
			.create(x, y, w, h, Component.literal("Invisible w/ armour or glow"), (b, v) -> c.showInvisible = v));
		y += gap;
		addRenderableWidget(CycleButton.onOffBuilder(c.hideBelowName)
			.create(x, y, w, h, Component.literal("Hide server below-name"), (b, v) -> c.hideBelowName = v));
		y += gap;
		addRenderableWidget(CycleButton.onOffBuilder(c.showMobs)
			.create(x, y, w, h, Component.literal("Show mobs"), (b, v) -> c.showMobs = v));
		y += gap + 6;
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(x, y, w, h).build());
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.render(g, mouseX, mouseY, partial);
		g.drawCenteredString(this.font, this.title, this.width / 2, 15, 0xFFFFFFFF);
		g.drawCenteredString(this.font, Component.literal("Per-mob: /indicator mob <id> on|off|default"),
			this.width / 2, this.height - 20, 0xFFAAAAAA);
	}

	@Override
	public void onClose() {
		LightHealthConfig.save();
		this.minecraft.setScreen(parent);
	}

	private interface Setter { void set(float v); }

	private static class Slider extends AbstractSliderButton {
		private final String label;
		private final double min, max;
		private final Setter setter;

		Slider(int x, int y, int w, int h, String label, double min, double max, double current, Setter setter) {
			super(x, y, w, h, Component.empty(), (current - min) / (max - min));
			this.label = label; this.min = min; this.max = max; this.setter = setter;
			updateMessage();
		}

		private float real() {
			return (float) (Math.round((min + value * (max - min)) * 20) / 20.0);
		}

		@Override protected void updateMessage() {
			setMessage(Component.literal(label + ": " + real()));
		}

		@Override protected void applyValue() {
			setter.set(real());
		}
	}
}
