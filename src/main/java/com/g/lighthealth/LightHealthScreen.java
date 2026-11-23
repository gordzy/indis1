package com.g.lighthealth;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.function.Consumer;

/** Settings menu opened with /indicator. Every setting is editable here. */
public class LightHealthScreen extends Screen {
	private final Screen parent;
	private EditBox gradientBox, absorbBox, showMobsBox, hideMobsBox;

	public LightHealthScreen(Screen parent) {
		super(Component.literal(LightHealthClient.NAME));
		this.parent = parent;
	}

	@Override
	protected void init() {
		LightHealthConfig c = LightHealthConfig.get();
		int w = 150, h = 20, gap = 22;
		int left = this.width / 2 - w - 4, right = this.width / 2 + 4;
		int top = 58;

		int y = top;
		toggle(left, y, "Enabled", c.enabled, v -> c.enabled = v, "Turn the whole mod on or off"); y += gap;
		addRenderableWidget(CycleButton.<LightHealthConfig.Mode>builder(m -> Component.literal(m == LightHealthConfig.Mode.HEARTS ? "Hearts" : "Number"), c.mode)
			.withValues(LightHealthConfig.Mode.values())
			.create(left, y, w, h, Component.literal("Display"), (b, v) -> c.mode = v)).setTooltip(Tooltip.create(
				Component.literal("Hearts above the name, or a number below the name"))); y += gap;
		slider(left, y, "Height offset", -5, 5, c.height, v -> c.height = v, "Extra height on top of the automatic position"); y += gap;
		slider(left, y, "Scale", 0.1, 1.5, c.scale, v -> c.scale = v, "1.0 = normal size"); y += gap;
		slider(left, y, "Heart spacing", 0, 1.5, c.spacing, v -> c.spacing = v, "1.0 = normal, 0 = stacked"); y += gap;
		toggle(left, y, "Show mobs", c.showMobs, v -> c.showMobs = v, "Default for all mobs (the lists override it)"); y += gap;
		toggle(left, y, "Invisible w/ armour/glow", c.showInvisible, v -> c.showInvisible = v,
			"Fully invisible entities never show. This shows invisible ones that are glowing or wearing armour."); y += gap;
		toggle(left, y, "Hide below-name", c.hideBelowName, v -> c.hideBelowName = v, "Hide the server's scoreboard line under names"); y += gap;

		y = top;
		toggle(right, y, "Exact health (others)", c.exactOthers, v -> c.exactOthers = v, "Partial hearts fill to the exact health"); y += gap;
		toggle(right, y, "Exact health (own bar)", c.exactSelf, v -> c.exactSelf = v, "Same, on your own HUD health bar"); y += gap;
		toggle(right, y, "Gradient hearts", c.gradientHearts, v -> c.gradientHearts = v, "Colour hearts by health instead of red"); y += gap;
		toggle(right, y, "Gradient number", c.gradientNumber, v -> c.gradientNumber = v, "Colour the number by health instead of white"); y += gap;
		gradientBox = box(right, y, c.gradientColors, "Gradient: low to full health, hex colours separated by commas"); y += gap;
		absorbBox = box(right, y, c.absorptionColor, "Absorption colour (hex), used by the gradient options"); y += gap;
		showMobsBox = box(right, y, c.mobList(true), "Always show these mobs, e.g. zombie, creeper"); y += gap;
		hideMobsBox = box(right, y, c.mobList(false), "Always hide these mobs, e.g. bat, villager"); y += gap;

		int by = top + gap * 8 + 6;
		addRenderableWidget(Button.builder(Component.literal("Key binds..."),
			b -> { applyBoxes(); this.minecraft.setScreen(new KeyBindsScreen(this, this.minecraft.options)); })
			.bounds(left, by, w, h).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(right, by, w, h).build());
	}

	private void toggle(int x, int y, String label, boolean value, Consumer<Boolean> set, String tip) {
		addRenderableWidget(CycleButton.onOffBuilder(value)
			.create(x, y, 150, 20, Component.literal(label), (b, v) -> set.accept(v))).setTooltip(Tooltip.create(Component.literal(tip)));
	}

	private void slider(int x, int y, String label, double min, double max, double value, Consumer<Float> set, String tip) {
		Slider s = new Slider(x, y, 150, 20, label, min, max, value, set);
		s.setTooltip(Tooltip.create(Component.literal(tip)));
		addRenderableWidget(s);
	}

	private EditBox box(int x, int y, String value, String tip) {
		EditBox e = new EditBox(this.font, x, y, 150, 20, Component.literal(tip));
		e.setMaxLength(200);
		e.setValue(value);
		e.setHint(Component.literal(tip));
		e.setTooltip(Tooltip.create(Component.literal(tip)));
		addRenderableWidget(e);
		return e;
	}

	private void applyBoxes() {
		LightHealthConfig c = LightHealthConfig.get();
		if (gradientBox != null) c.gradientColors = gradientBox.getValue();
		if (absorbBox != null) c.absorptionColor = absorbBox.getValue();
		if (showMobsBox != null) c.setMobList(true, showMobsBox.getValue());
		if (hideMobsBox != null) c.setMobList(false, hideMobsBox.getValue());
		LightHealthConfig.save();
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.render(g, mouseX, mouseY, partial);
		LightHealthConfig c = LightHealthConfig.get();
		if (gradientBox != null) { c.gradientColors = gradientBox.getValue(); c.absorptionColor = absorbBox.getValue(); }
		g.drawCenteredString(this.font, this.title, this.width / 2, 4, 0xFFFFFFFF);

		// Preview: an example player "popper" whose health cycles so you can see fills and colours.
		long t = System.currentTimeMillis() % 10000L;
		float phase = t / 10000f;
		float absorb = phase < 0.25f ? 4f * (1f - phase / 0.25f) : 0f;
		float health = phase < 0.25f ? 20f : 20f * (1f - (phase - 0.25f) / 0.75f);
		health = Math.max(0.01f, health);

		int cx = this.width / 2;
		int nameY = 42;
		Component name = Component.literal("popper");
		int nw = this.font.width(name);
		g.fill(cx - nw / 2 - 1, nameY - 1, cx + nw / 2 + 1, nameY + 9, 0x40000000);
		g.drawString(this.font, name, cx - nw / 2, nameY, 0xFFFFFFFF, false);

		if (c.mode == LightHealthConfig.Mode.HEARTS) {
			if (c.enabled) HeartDrawer.drawPreview(g, c, cx, nameY - 4 - Math.round(9 * c.scale * 1.5f), health, 20f, absorb);
		} else if (c.enabled) {
			int hp = c.gradientNumber ? HeartMath.gradient(health / 20f, c.gradientStops()) : 0xFFFFFF;
			MutableComponent text = Component.literal(String.format("%.2f", health)).withColor(hp);
			if (absorb > 0) text.append(Component.literal(" +" + String.format("%.2f", absorb))
				.withColor(c.gradientNumber ? c.absorptionRgb() : 0xFFFF55));
			text.append(Component.literal(" ❤").withColor(hp));
			int tw = this.font.width(text);
			g.fill(cx - tw / 2 - 1, nameY + 10, cx + tw / 2 + 1, nameY + 20, 0x40000000);
			g.drawString(this.font, text, cx - tw / 2, nameY + 11, 0xFFFFFFFF, false);
		}
	}

	@Override
	public void onClose() {
		applyBoxes();
		this.minecraft.setScreen(parent);
	}

	private static class Slider extends AbstractSliderButton {
		private final String label;
		private final double min, max;
		private final Consumer<Float> setter;

		Slider(int x, int y, int w, int h, String label, double min, double max, double current, Consumer<Float> setter) {
			super(x, y, w, h, Component.empty(), (current - min) / (max - min));
			this.label = label; this.min = min; this.max = max; this.setter = setter;
			updateMessage();
		}

		private float real() {
			return (float) (Math.round((min + value * (max - min)) * 20) / 20.0);
		}

		@Override protected void updateMessage() { setMessage(Component.literal(label + ": " + String.format("%.2f", real()))); }

		@Override protected void applyValue() { setter.accept(real()); }
	}
}
