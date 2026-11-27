package com.g.lighthealth;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Drag the on-screen number to move it, scroll on it to resize. */
public class HudEditScreen extends Screen {
	private final Screen parent;

	public HudEditScreen(Screen parent) {
		super(Component.literal("Edit on-screen number"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		addRenderableWidget(new Handle());
		int y = this.height - 26;
		addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
			LightHealthConfig d = new LightHealthConfig();
			LightHealthConfig c = LightHealthConfig.get();
			c.hudX = d.hudX; c.hudY = d.hudY; c.hudScale = d.hudScale;
			rebuildWidgets();
		}).bounds(this.width / 2 - 154, y, 150, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(this.width / 2 + 4, y, 150, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		super.extractRenderState(g, mouseX, mouseY, partial);
		g.centeredText(this.font, "Drag to move, scroll on it to resize", this.width / 2, 10, 0xFFFFFFFF);
	}

	@Override
	public void onClose() {
		LightHealthConfig.save();
		this.minecraft.gui.setScreen(parent);
	}

	private static String[] sample() {
		LightHealthConfig c = LightHealthConfig.get();
		boolean self = c.hudMode != LightHealthConfig.HudMode.TARGET;
		boolean other = c.hudMode == LightHealthConfig.HudMode.TARGET || c.hudMode == LightHealthConfig.HudMode.BOTH;
		if (c.hudMode == LightHealthConfig.HudMode.OFF) { self = true; other = false; }
		return new String[] { self ? "20.00" : null, other ? "14.50" : null };
	}

	/** The draggable box. */
	private class Handle extends AbstractWidget {
		private double dragX, dragY;

		Handle() {
			super(0, 0, 10, 10, Component.literal("On-screen number"));
			sync();
		}

		private void sync() {
			LightHealthConfig c = LightHealthConfig.get();
			String[] s = sample();
			setWidth(Math.max(4, Math.round(HudNumber.width(font, s[0], s[1]) * c.hudScale)));
			setHeight(Math.round(10 * c.hudScale));
			setX(Math.round(c.hudX * HudEditScreen.this.width));
			setY(Math.round(c.hudY * HudEditScreen.this.height));
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
			LightHealthConfig c = LightHealthConfig.get();
			String[] s = sample();
			HudNumber.draw(g, c, getX(), getY(), c.hudScale, s[0], 0x34C759, s[1], 0xFF9500);
			g.outline(getX() - 1, getY() - 1, getWidth() + 2, getHeight() + 2, isHovered() ? 0xFFFFFFFF : 0x80FFFFFF);
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			dragX = event.x() - getX();
			dragY = event.y() - getY();
		}

		@Override
		protected void onDrag(MouseButtonEvent event, double dx, double dy) {
			LightHealthConfig c = LightHealthConfig.get();
			int nx = (int) Math.round(event.x() - dragX);
			int ny = (int) Math.round(event.y() - dragY);
			nx = Math.max(0, Math.min(HudEditScreen.this.width - getWidth(), nx));
			ny = Math.max(0, Math.min(HudEditScreen.this.height - getHeight(), ny));
			c.hudX = nx / (float) HudEditScreen.this.width;
			c.hudY = ny / (float) HudEditScreen.this.height;
			sync();
		}

		@Override
		public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
			if (!isMouseOver(mouseX, mouseY)) return false;
			LightHealthConfig c = LightHealthConfig.get();
			c.hudScale = Math.max(0.5f, Math.min(4f, c.hudScale + (float) scrollY * 0.1f));
			sync();
			return true;
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
		}
	}
}
