package com.g.lighthealth;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** A single clickable colour square. */
public class ColourSwatch extends AbstractWidget {
	private final int rgb;
	private final Runnable onClick;
	private final boolean selected;

	public ColourSwatch(int x, int y, int size, int rgb, boolean selected, String tip, Runnable onClick) {
		super(x, y, size, size, Component.literal(tip));
		this.rgb = rgb;
		this.onClick = onClick;
		this.selected = selected;
		if (tip != null && !tip.isEmpty()) setTooltip(Tooltip.create(Component.literal(tip)));
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		int border = isHovered() || selected ? 0xFFFFFFFF : 0xFF000000;
		g.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), border);
		g.fill(getX() + 1, getY() + 1, getX() + getWidth() - 1, getY() + getHeight() - 1, 0xFF000000 | rgb);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		onClick.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput out) {
	}
}
