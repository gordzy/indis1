package com.g.lighthealth;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Settings menu opened with /indicator. Tabs on top, live preview on the left. */
public class LightHealthScreen extends Screen {
	private enum Tab { GENERAL("General"), HEARTS("Hearts"), NUMBER("Number"), MOBS("Mobs");
		final String label; Tab(String l) { label = l; } }

	private static Tab tab = Tab.GENERAL;
	private static int mobPage = 0;
	private static String mobSearch = "";

	private static final Set<String> MISC_MOBS = Set.of("minecraft:villager", "minecraft:iron_golem",
		"minecraft:snow_golem", "minecraft:copper_golem");

	private final Screen parent;
	private PreviewPlayer previewPlayer;

	private static final int W = 150, H = 20, GAP = 22;
	private int colA, colB, top, previewCx;
	private String pageLabel;
	private int pageLabelX, pageLabelY;

	public LightHealthScreen(Screen parent) {
		super(Component.literal(LightHealthClient.NAME));
		this.parent = parent;
	}

	@Override
	protected void init() {
		if (previewPlayer == null && this.minecraft.level != null) previewPlayer = new PreviewPlayer(this.minecraft.level);
		pageLabel = null;

		int previewW = 130;
		int contentW = W * 2 + 6;
		int left = (this.width - (previewW + 10 + contentW)) / 2;
		previewCx = left + previewW / 2;
		colA = left + previewW + 10;
		colB = colA + W + 6;
		top = 46;

		int tabW = (contentW - 3 * 4) / 4;
		for (int i = 0; i < Tab.values().length; i++) {
			Tab t = Tab.values()[i];
			Button b = Button.builder(Component.literal(t.label), x -> { tab = t; rebuildWidgets(); })
				.bounds(colA + i * (tabW + 4), 18, tabW, H).build();
			b.active = tab != t;
			addRenderableWidget(b);
		}

		switch (tab) {
			case GENERAL -> general();
			case HEARTS -> hearts();
			case NUMBER -> number();
			case MOBS -> mobs();
		}

		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(colB, this.height - 26, W, H).build());
	}

	// ---------- tabs ----------

	private void general() {
		LightHealthConfig c = LightHealthConfig.get();
		int y = top;
		toggle(colA, y, "Mod enabled", c.enabled, v -> c.enabled = v, "Turns everything on or off"); y += GAP;
		toggle(colA, y, "Show hearts", c.showHearts, v -> c.showHearts = v, "Hearts above players and mobs"); y += GAP;
		toggle(colA, y, "Show number", c.showNumber, v -> c.showNumber = v, "Health as a number, like a name-tag line"); y += GAP;
		toggle(colA, y, "Show on mobs", c.showMobs, v -> c.showMobs = v, "Pick individual mobs in the Mobs tab"); y += GAP;

		y = top;
		toggle(colB, y, "Invisible (armour/glow)", c.showInvisible, v -> c.showInvisible = v,
			"Show invisible players and mobs that are glowing or wearing armour. Fully invisible ones never show."); y += GAP;
		toggle(colB, y, "Hide server below-name", c.hideBelowName, v -> c.hideBelowName = v,
			"Hides the server's scoreboard line under names"); y += GAP;
		toggle(colB, y, "Exact health (own bar)", c.exactSelf, v -> c.exactSelf = v,
			"Your own health bar fills to your exact health"); y += GAP;
		addRenderableWidget(Button.builder(Component.literal("Key binds..."),
			b -> this.minecraft.setScreen(new KeyBindsScreen(this, this.minecraft.options)))
			.tooltip(Tooltip.create(Component.literal("All unbound by default. Look under \"" + LightHealthClient.NAME + "\"")))
			.bounds(colB, y, W, H).build());

		addRenderableWidget(Button.builder(Component.literal("Reset everything"), b -> {
			LightHealthConfig.reset();
			rebuildWidgets();
		}).bounds(colA, this.height - 26, W, H).build());
	}

	private void hearts() {
		LightHealthConfig c = LightHealthConfig.get();
		int y = top;
		slider(colA, y, "Height", -5, 5, 0.05, c.height, v -> c.height = v, "Moves the hearts up or down"); y += GAP;
		slider(colA, y, "Size", 0.1, 1.5, 0.05, c.scale, v -> c.scale = v, "1.00 = normal size"); y += GAP;
		slider(colA, y, "Spacing", 0, 1.5, 0.05, c.spacing, v -> c.spacing = v, "Gap between hearts. 1.00 = normal, 0 = on top of each other"); y += GAP;

		y = top;
		slider(colB, y, "Hearts per row", 1, 40, 1, c.heartsPerRow, v -> c.heartsPerRow = Math.round(v),
			"How many hearts before starting a new row. Type an exact number in the box below."); y += GAP;
		EditBox box = new EditBox(this.font, colB, y, W, H, Component.literal("Hearts per row"));
		box.setValue(Integer.toString(c.heartsPerRow));
		box.setFilter(s -> s.matches("\\d{0,3}"));
		box.setResponder(s -> { if (!s.isEmpty()) c.heartsPerRow = Math.max(1, Math.min(100, Integer.parseInt(s))); });
		box.setTooltip(Tooltip.create(Component.literal("Exact hearts per row (1-100)")));
		addRenderableWidget(box); y += GAP;
		toggle(colB, y, "Exact health", c.exactOthers, v -> c.exactOthers = v,
			"Hearts fill to the exact health: 1 HP = half a heart, 0.4 HP = 40% of the half");

		resetButton(() -> {
			LightHealthConfig d = new LightHealthConfig();
			c.height = d.height; c.scale = d.scale; c.spacing = d.spacing; c.heartsPerRow = d.heartsPerRow; c.exactOthers = d.exactOthers;
		});
	}

	private void number() {
		LightHealthConfig c = LightHealthConfig.get();
		int y = top;
		addRenderableWidget(CycleButton.<Boolean>builder(v -> Component.literal(v ? "Above name" : "Below name"), c.numberAbove)
			.withValues(Boolean.FALSE, Boolean.TRUE)
			.create(colA, y, W, H, Component.literal("Position"), (b, v) -> c.numberAbove = v))
			.setTooltip(Tooltip.create(Component.literal("Below the name works like a server below-name line"))); y += GAP;
		toggle(colA, y, "Background", c.numberBackground, v -> c.numberBackground = v, "Dark box behind the number, like name tags"); y += GAP;
		toggle(colA, y, "Text shadow", c.numberShadow, v -> c.numberShadow = v, "Drop shadow on the number"); y += GAP;
		toggle(colA, y, "Colour by health", c.gradientNumber, v -> c.gradientNumber = v,
			"Green at full, red when low, and the absorption colour while they have absorption");

		// Gradient editor: low health on the left, full health on the right.
		y = top;
		int[] stops = c.gradientStops();
		int sw = Math.max(14, Math.min(28, (W - 46) / Math.max(1, stops.length) - 2));
		int x = colB;
		for (int i = 0; i < stops.length; i++) {
			final int idx = i;
			String which = i == 0 ? " (low health)" : i == stops.length - 1 ? " (full health)" : "";
			addRenderableWidget(swatch(x, y, sw, stops[i], "Gradient colour " + (i + 1) + which,
				col -> { int[] s = c.gradientStops().clone(); s[idx] = col; c.setGradientStops(s); }));
			x += sw + 2;
		}
		Button add = Button.builder(Component.literal("+"), b -> {
			int[] s = c.gradientStops();
			if (s.length >= 6) return;
			int[] n = new int[s.length + 1];
			System.arraycopy(s, 0, n, 0, s.length);
			n[s.length] = s[s.length - 1];
			c.setGradientStops(n);
			rebuildWidgets();
		}).bounds(colB + W - 42, y, 20, H).tooltip(Tooltip.create(Component.literal("Add a colour"))).build();
		add.active = stops.length < 6;
		addRenderableWidget(add);
		Button rem = Button.builder(Component.literal("-"), b -> {
			int[] s = c.gradientStops();
			if (s.length <= 1) return;
			int[] n = new int[s.length - 1];
			System.arraycopy(s, 0, n, 0, n.length);
			c.setGradientStops(n);
			rebuildWidgets();
		}).bounds(colB + W - 20, y, 20, H).tooltip(Tooltip.create(Component.literal("Remove the last colour"))).build();
		rem.active = stops.length > 1;
		addRenderableWidget(rem);
		y += GAP + 12;
		addRenderableWidget(swatch(colB, y, W, c.absorptionRgb(), "Absorption colour",
			col -> c.absorptionColor = String.format("%06X", col)));

		resetButton(() -> {
			LightHealthConfig d = new LightHealthConfig();
			c.numberAbove = d.numberAbove; c.numberBackground = d.numberBackground; c.numberShadow = d.numberShadow;
			c.gradientNumber = d.gradientNumber; c.gradientColors = d.gradientColors; c.absorptionColor = d.absorptionColor;
		});
	}

	private void mobs() {
		LightHealthConfig c = LightHealthConfig.get();
		int bw = (W * 2 + 6 - 8) / 3;
		addRenderableWidget(Button.builder(Component.literal("All on"), b -> { c.showMobs = true; c.mobOverrides.clear(); rebuildWidgets(); })
			.bounds(colA, top, bw, H).build());
		addRenderableWidget(Button.builder(Component.literal("All off"), b -> { c.showMobs = false; c.mobOverrides.clear(); rebuildWidgets(); })
			.bounds(colA + bw + 4, top, bw, H).build());
		addRenderableWidget(Button.builder(Component.literal("Hostile only"), b -> {
			c.showMobs = false; c.mobOverrides.clear();
			for (EntityType<?> t : allMobs()) if (t.getCategory() == MobCategory.MONSTER) c.mobOverrides.put(id(t), true);
			rebuildWidgets();
		}).bounds(colA + 2 * (bw + 4), top, bw, H).build());

		EditBox search = new EditBox(this.font, colA, top + GAP, W * 2 + 6, H, Component.literal("Search"));
		search.setValue(mobSearch);
		search.setHint(Component.literal("Search mobs..."));
		search.setResponder(s -> { if (!s.equals(mobSearch)) { mobSearch = s; mobPage = 0; rebuildWidgets(); } });
		addRenderableWidget(search);
		if (!mobSearch.isEmpty()) setInitialFocus(search);

		List<EntityType<?>> list = new ArrayList<>();
		String q = mobSearch.toLowerCase();
		for (EntityType<?> t : allMobs()) {
			if (q.isEmpty() || t.getDescription().getString().toLowerCase().contains(q) || id(t).contains(q)) list.add(t);
		}
		int listTop = top + GAP * 2;
		int rowsPerCol = Math.max(1, (this.height - 30 - listTop - GAP) / GAP);
		int perPage = rowsPerCol * 2;
		int pages = Math.max(1, (list.size() + perPage - 1) / perPage);
		mobPage = Math.max(0, Math.min(mobPage, pages - 1));
		for (int i = 0; i < perPage; i++) {
			int idx = mobPage * perPage + i;
			if (idx >= list.size()) break;
			EntityType<?> t = list.get(idx);
			String id = id(t);
			int x = i < rowsPerCol ? colA : colB;
			int y = listTop + (i % rowsPerCol) * GAP;
			addRenderableWidget(CycleButton.onOffBuilder(c.isMobShown(id))
				.create(x, y, W, H, t.getDescription(), (b, v) -> c.mobOverrides.put(id, v)));
		}
		int py = listTop + rowsPerCol * GAP;
		Button prev = Button.builder(Component.literal("<"), b -> { mobPage--; rebuildWidgets(); }).bounds(colA, py, 20, H).build();
		prev.active = mobPage > 0;
		addRenderableWidget(prev);
		Button next = Button.builder(Component.literal(">"), b -> { mobPage++; rebuildWidgets(); }).bounds(colA + 24, py, 20, H).build();
		next.active = mobPage < pages - 1;
		addRenderableWidget(next);
		pageLabel = "Page " + (mobPage + 1) + " / " + pages;
		pageLabelX = colA + 50;
		pageLabelY = py + 6;
	}

	private static List<EntityType<?>> allMobs() {
		List<EntityType<?>> out = new ArrayList<>();
		for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
			if (t.getCategory() != MobCategory.MISC || MISC_MOBS.contains(id(t))) out.add(t);
		}
		out.sort(Comparator.comparing(t -> t.getDescription().getString()));
		return out;
	}

	private static String id(EntityType<?> t) {
		Identifier k = BuiltInRegistries.ENTITY_TYPE.getKey(t);
		return k.toString();
	}

	// ---------- widgets ----------

	private void resetButton(Runnable r) {
		addRenderableWidget(Button.builder(Component.literal("Reset this tab"), b -> { r.run(); LightHealthConfig.save(); rebuildWidgets(); })
			.bounds(colA, this.height - 26, W, H).build());
	}

	private void toggle(int x, int y, String label, boolean value, Consumer<Boolean> set, String tip) {
		addRenderableWidget(CycleButton.onOffBuilder(value)
			.create(x, y, W, H, Component.literal(label), (b, v) -> set.accept(v))).setTooltip(Tooltip.create(Component.literal(tip)));
	}

	private void slider(int x, int y, String label, double min, double max, double step, double value, Consumer<Float> set, String tip) {
		Slider s = new Slider(x, y, W, H, label, min, max, step, value, set);
		s.setTooltip(Tooltip.create(Component.literal(tip)));
		addRenderableWidget(s);
	}

	private Button swatch(int x, int y, int w, int rgb, String tip, Consumer<Integer> onPick) {
		return Button.builder(Component.literal("█".repeat(Math.max(1, (w - 6) / 6))).withColor(rgb),
				b -> this.minecraft.setScreen(new ColourPickerScreen(this, rgb, col -> { onPick.accept(col); LightHealthConfig.save(); })))
			.bounds(x, y, w, H).tooltip(Tooltip.create(Component.literal(tip + " - click to change"))).build();
	}

	// ---------- render ----------

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.render(g, mouseX, mouseY, partial);
		LightHealthConfig c = LightHealthConfig.get();
		g.drawCenteredString(this.font, this.title, this.width / 2, 5, 0xFFFFFFFF);
		if (tab == Tab.NUMBER) {
			g.drawString(this.font, "Gradient (low → full)", colB, top - 10, 0xFFAAAAAA, true);
			g.drawString(this.font, "Absorption colour", colB, top + GAP + 2, 0xFFAAAAAA, true);
		}
		if (tab == Tab.MOBS && pageLabel != null) g.drawString(this.font, pageLabel, pageLabelX, pageLabelY, 0xFFAAAAAA, true);
		renderPreview(g, c, mouseX, mouseY);
	}

	private void renderPreview(GuiGraphics g, LightHealthConfig c, int mouseX, int mouseY) {
		// Health cycles: absorption, then full, then draining to almost nothing.
		float phase = (System.currentTimeMillis() % 12000L) / 12000f;
		float absorb = phase < 0.2f ? 4f * (1f - phase / 0.2f) : 0f;
		float health = phase < 0.2f ? 20f : Math.max(0.01f, 20f * (1f - (phase - 0.2f) / 0.8f));
		float max = 20f;

		int cx = previewCx;
		int boxTop = 40, boxBottom = this.height - 30;
		int feetY = boxBottom - 8;
		int modelSize = Math.max(30, Math.min(60, (boxBottom - boxTop - 70) / 2));
		int headTop = feetY - (int) (modelSize * 1.9f);

		g.fill(cx - 64, boxTop, cx + 64, boxBottom, 0x30000000);

		if (previewPlayer != null) {
			// Follows the mouse while you hover it, otherwise slowly turns side to side.
			boolean hover = mouseX > cx - 64 && mouseX < cx + 64 && mouseY > boxTop && mouseY < boxBottom;
			float lookX, lookY;
			if (hover) { lookX = mouseX; lookY = mouseY; }
			else {
				double t = System.currentTimeMillis() / 2500.0;
				lookX = cx + (float) Math.sin(t) * 120f;
				lookY = headTop + 10;
			}
			InventoryScreen.renderEntityInInventoryFollowsMouse(g, cx - 60, headTop - 4, cx + 60, feetY + 4,
				modelSize, 0.0625f, lookX, lookY, previewPlayer);
		}

		if (!c.enabled) {
			g.drawCenteredString(this.font, "Mod is off", cx, headTop - 16, 0xFFFF5555);
			return;
		}

		// Same stack as in game: hearts, number (if above), name, number (if below)
		int nameY = headTop - 14;
		String name = PreviewPlayer.NAME;
		int nw = this.font.width(name);
		g.fill(cx - nw / 2 - 1, nameY - 1, cx + nw / 2 + 1, nameY + 9, 0x40000000);
		g.drawString(this.font, name, cx - nw / 2, nameY, 0xFFFFFFFF, true);

		int topY = nameY;
		if (c.showNumber) {
			int ny = c.numberAbove ? nameY - 11 : nameY + 11;
			if (c.numberAbove) topY = ny;
			String txt = String.format("%.2f", health + absorb);
			int tw = this.font.width(txt);
			if (c.numberBackground) g.fill(cx - tw / 2 - 1, ny - 1, cx + tw / 2 + 1, ny + 9, 0x40000000);
			g.drawString(this.font, txt, cx - tw / 2, ny, 0xFF000000 | c.numberColor(health, max, absorb), c.numberShadow);
		}
		if (c.showHearts) {
			HeartDrawer.drawPreview(g, c, cx, topY - 3, health, max, absorb);
		}
	}

	@Override
	public void onClose() {
		LightHealthConfig.save();
		this.minecraft.setScreen(parent);
	}

	private static class Slider extends AbstractSliderButton {
		private final String label;
		private final double min, max, step;
		private final Consumer<Float> setter;

		Slider(int x, int y, int w, int h, String label, double min, double max, double step, double current, Consumer<Float> setter) {
			super(x, y, w, h, Component.empty(), (current - min) / (max - min));
			this.label = label; this.min = min; this.max = max; this.step = step; this.setter = setter;
			updateMessage();
		}

		private float real() {
			double v = min + value * (max - min);
			return (float) (Math.round(v / step) * step);
		}

		@Override protected void updateMessage() {
			float v = real();
			setMessage(Component.literal(label + ": " + (step >= 1 ? Integer.toString(Math.round(v)) : String.format("%.2f", v))));
		}

		@Override protected void applyValue() { setter.accept(real()); }
	}
}
