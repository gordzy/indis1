package com.g.lighthealth;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Simple colour picker: preset swatches, red/green/blue sliders and a hex box. */
public class ColourPickerScreen extends Screen {
	private static final int[] PRESETS = {
		0xFF3B30, 0xFF9500, 0xFFD60A, 0x34C759, 0x00C7BE, 0x32ADE6,
		0x007AFF, 0x5856D6, 0xAF52DE, 0xFF2D55, 0xFFFFFF, 0x8E8E93,
		0xAA0000, 0xFF5555, 0xFFAA00, 0x55FF55, 0x55FFFF, 0x5555FF
	};

	private final Screen parent;
	private final Consumer<Integer> onDone;
	private int rgb;
	private EditBox hex;

	public ColourPickerScreen(Screen parent, int start, Consumer<Integer> onDone) {
		super(Component.literal("Pick a colour"));
		this.parent = parent;
		this.rgb = start & 0xFFFFFF;
		this.onDone = onDone;
	}

	@Override
	protected void init() {
		int w = 200, x = this.width / 2 - w / 2;
		int y = 50;
		int sw = 20, perRow = 9;
		for (int i = 0; i < PRESETS.length; i++) {
			final int col = PRESETS[i];
			addRenderableWidget(new ColourSwatch(x + (i % perRow) * (sw + 2), y + (i / perRow) * 22, 20, col, col == rgb,
				String.format("#%06X", col), () -> { rgb = col; rebuildWidgets(); }));
		}
		y += 50;
		addRenderableWidget(new Channel(x, y, w, "Red", 16)); y += 22;
		addRenderableWidget(new Channel(x, y, w, "Green", 8)); y += 22;
		addRenderableWidget(new Channel(x, y, w, "Blue", 0)); y += 22;
		hex = new EditBox(this.font, x, y, 98, 20, Component.literal("Hex"));
		hex.setValue(String.format("%06X", rgb));
		hex.setMaxLength(7);
		hex.setResponder(s -> { Integer c = LightHealthConfig.parseHex(s); if (c != null && c != rgb) { rgb = c; rebuildWidgets(); } });
		addRenderableWidget(hex);
		y += 30;
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> this.minecraft.gui.setScreen(parent)).bounds(x, y, 98, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> { onDone.accept(rgb); this.minecraft.gui.setScreen(parent); })
			.bounds(x + 102, y, 98, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		super.extractRenderState(g, mouseX, mouseY, partial);
		g.centeredText(this.font, this.title, this.width / 2, 20, 0xFFFFFFFF);
		int x = this.width / 2 + 2, y = 50 + 50 + 66;
		g.fill(x, y, x + 98, y + 20, 0xFF000000 | rgb);
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}

	private class Channel extends AbstractSliderButton {
		private final String label;
		private final int shift;

		Channel(int x, int y, int w, String label, int shift) {
			super(x, y, w, 20, Component.empty(), ((rgb >> shift) & 255) / 255.0);
			this.label = label; this.shift = shift;
			updateMessage();
		}

		@Override protected void updateMessage() {
			setMessage(Component.literal(label + ": " + (int) Math.round(value * 255)));
		}

		@Override protected void applyValue() {
			int v = (int) Math.round(value * 255);
			rgb = (rgb & ~(255 << shift)) | (v << shift);
			if (hex != null) hex.setValue(String.format("%06X", rgb));
		}
	}
}
