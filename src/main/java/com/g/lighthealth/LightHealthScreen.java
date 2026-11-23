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

/** Settings menu opened with /indicator. Centred menu, live preview of "popper" underneath. */
public class LightHealthScreen extends Screen {
	private enum Tab { GENERAL("General"), HEARTS("Hearts"), NUMBER("Number"), MOBS("Mobs");
		final String label; Tab(String l) { label = l; } }

	private static Tab tab = Tab.GENERAL;
	private static int mobPage = 0;
	private static String mobSearch = "";
	/** Test health for the preview: 0-20 is health, above 20 is absorption. */
	private static float testHealth = 20f;

	private static final Set<String> MISC_MOBS = Set.of("minecraft:villager", "minecraft:iron_golem",
		"minecraft:snow_golem", "minecraft:copper_golem");

	private final Screen parent;
	private PreviewPlayer previewPlayer;

	private static final int W = 150, H = 20, GAP = 22;
	private int colA, colB, top, menuBottom;
	private String pageLabel;
	private int pageLabelX, pageLabelY;
	private int gradientLabelY, absorbLabelY;

	public LightHealthScreen(Screen parent) {
		super(Component.literal(LightHealthClient.NAME));
		this.parent = parent;
	}

	@Override
	protected void init() {
		if (previewPlayer == null && this.minecraft.level != null) previewPlayer = new PreviewPlayer(this.minecraft.level);
		pageLabel = null;

		int contentW = W * 2 + 6;
		colA = (this.width - contentW) / 2;
		colB = colA + W + 6;
		top = 44;

		int tabW = (contentW - 3 * 4) / 4;
		for (int i = 0; i < Tab.values().length; i++) {
			Tab t = Tab.values()[i];
			Button b = Button.builder(Component.literal(t.label), x -> { tab = t; rebuildWidgets(); })
				.bounds(colA + i * (tabW + 4), 18, tabW, H).build();
			b.active = tab != t;
			addRenderableWidget(b);
		}

		int rows = switch (tab) {
			case GENERAL -> general();
			case HEARTS -> hearts();
			case NUMBER -> number();
			case MOBS -> mobs();
		};
		menuBottom = top + rows * GAP;

		if (tab != Tab.MOBS) {
			Slider test = new Slider(colA, menuBottom + 2, W * 2 + 6, H, "Test health", 0, 24, 0.05, testHealth,
				v -> testHealth = v, true);
			test.setTooltip(Tooltip.create(Component.literal("Preview a health value. Above 20 is absorption.")));
			addRenderableWidget(test);
			menuBottom += GAP + 2;
		}

		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(colB, this.height - 26, W, H).build());
	}

	// ---------- tabs (each returns how many rows it used) ----------

	private int general() {
		LightHealthConfig c = LightHealthConfig.get();
		int y = top;
		toggle(colA, y, "Mod enabled", c.enabled, v -> c.enabled = v, "Turns everything on or off"); y += GAP;
		toggle(colA, y, "Show hearts", c.showHearts, v -> c.showHearts = v, "Hearts above players and mobs"); y += GAP;
		toggle(colA, y, "Show number", c.showNumber, v -> c.showNumber = v, "Health as a number, like a scoreboard below-name line"); y += GAP;
		toggle(colA, y, "Show on mobs", c.showMobs, v -> c.showMobs = v, "Pick individual mobs in the Mobs tab"); y += GAP;
		addRenderableWidget(CycleButton.<LightHealthConfig.HudMode>builder(m -> Component.literal(m.label), c.hudMode)
			.withValues(LightHealthConfig.HudMode.values())
			.create(colA, y, W, H, Component.literal("On screen"), (b, v) -> c.hudMode = v))
			.setTooltip(Tooltip.create(Component.literal("Show a health number on your screen: yours, the last player or mob you hit, or both. "
				+ "Last hit shows until they leave render distance.")));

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
			.bounds(colB, y, W, H).build()); y += GAP;
		addRenderableWidget(Button.builder(Component.literal("Move on-screen number..."),
			b -> this.minecraft.setScreen(new HudEditScreen(this)))
			.tooltip(Tooltip.create(Component.literal("Drag it where you want it and scroll to resize")))
			.bounds(colB, y, W, H).build());

		addRenderableWidget(Button.builder(Component.literal("Reset everything"), b -> {
			LightHealthConfig.reset();
			rebuildWidgets();
		}).bounds(colA, this.height - 26, W, H).build());
		return 5;
	}

	private int hearts() {
		LightHealthConfig c = LightHealthConfig.get();
		int y = top;
		slider(colA, y, "Height", -5, 5, 0.05, c.height, v -> c.height = v, "Moves the hearts up or down"); y += GAP;
		slider(colA, y, "Size", 0.1, 1.5, 0.05, c.scale, v -> c.scale = v, "1.00 = normal size"); y += GAP;
		slider(colA, y, "Spacing", 0, 1.5, 0.05, c.spacing, v -> c.spacing = v, "Gap between hearts. 1.00 = normal, 0 = on top of each other"); y += GAP;
		addRenderableWidget(CycleButton.<Boolean>builder(v -> Component.literal(v ? "Left" : "Right"), c.leftOnTop)
			.withValues(Boolean.TRUE, Boolean.FALSE)
			.create(colA, y, W, H, Component.literal("In front"), (b, v) -> c.leftOnTop = v))
			.setTooltip(Tooltip.create(Component.literal("When hearts overlap (low spacing), which side is drawn in front")));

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
			c.leftOnTop = d.leftOnTop;
		});
		return 4;
	}

	private int number() {
		LightHealthConfig c = LightHealthConfig.get();
		int y = top;
		addRenderableWidget(CycleButton.<LightHealthConfig.NumberPos>builder(p -> Component.literal(p.label), c.numberPos)
			.withValues(LightHealthConfig.NumberPos.values())
			.create(colA, y, W, H, Component.literal("Position"), (b, v) -> { c.numberPos = v; rebuildWidgets(); }))
			.setTooltip(Tooltip.create(Component.literal("Below name works like a scoreboard below-name line and pushes the name up"))); y += GAP;
		slider(colA, y, "Size", 0.5, 2.0, 0.05, c.numberScale, v -> c.numberScale = v, "1.00 = name-tag size"); y += GAP;
		CycleButton<Boolean> centre = CycleButton.onOffBuilder(c.centreWithNumber)
			.create(colA, y, W, H, Component.literal("Centre with hearts"), (b, v) -> c.centreWithNumber = v);
		centre.setTooltip(Tooltip.create(Component.literal("Left/right of hearts: centre the hearts and number together, "
			+ "instead of keeping the hearts centred")));
		centre.active = c.numberPos.besideHearts();
		addRenderableWidget(centre); y += GAP;
		toggle(colA, y, "Background", c.numberBackground, v -> c.numberBackground = v, "Dark box behind the number, like name tags");

		y = top;
		toggle(colB, y, "Text shadow", c.numberShadow, v -> c.numberShadow = v, "Drop shadow on the number"); y += GAP;
		toggle(colB, y, "Colour by health", c.gradientNumber, v -> c.gradientNumber = v,
			"Green at full, red when low, and the absorption colour while they have absorption"); y += GAP;

		// Gradient: one square per colour, low health on the left.
		gradientLabelY = y + 6;
		int labelW = this.font.width("Colours ") + 2;
		int[] stops = c.gradientStops();
		int x = colB + labelW;
		for (int i = 0; i < stops.length; i++) {
			final int idx = i;
			final int col = stops[i];
			String which = i == 0 ? " (low health)" : i == stops.length - 1 ? " (full health)" : "";
			addRenderableWidget(new ColourSwatch(x, y + 2, 16, col, false, "Colour " + (i + 1) + which + " - click to change",
				() -> pick(col, v -> { int[] s = c.gradientStops().clone(); s[idx] = v; c.setGradientStops(s); })));
			x += 18;
		}
		Button add = Button.builder(Component.literal("+"), b -> {
			int[] s = c.gradientStops();
			if (s.length >= 6) return;
			int[] n = new int[s.length + 1];
			System.arraycopy(s, 0, n, 0, s.length);
			n[s.length] = s[s.length - 1];
			c.setGradientStops(n);
			rebuildWidgets();
		}).bounds(colB + W - 40, y, 18, H).tooltip(Tooltip.create(Component.literal("Add a colour"))).build();
		add.active = stops.length < 6;
		addRenderableWidget(add);
		Button rem = Button.builder(Component.literal("-"), b -> {
			int[] s = c.gradientStops();
			if (s.length <= 1) return;
			int[] n = new int[s.length - 1];
			System.arraycopy(s, 0, n, 0, n.length);
			c.setGradientStops(n);
			rebuildWidgets();
		}).bounds(colB + W - 18, y, 18, H).tooltip(Tooltip.create(Component.literal("Remove the last colour"))).build();
		rem.active = stops.length > 1;
		addRenderableWidget(rem);
		y += GAP;
		absorbLabelY = y + 6;
		int absX = colB + this.font.width("Absorption ") + 2;
		int ac = c.absorptionRgb();
		addRenderableWidget(new ColourSwatch(absX, y + 2, 16, ac, false, "Absorption colour - click to change",
			() -> pick(ac, v -> c.absorptionColor = String.format("%06X", v))));

		resetButton(() -> {
			LightHealthConfig d = new LightHealthConfig();
			c.numberPos = d.numberPos; c.numberScale = d.numberScale; c.centreWithNumber = d.centreWithNumber;
			c.numberBackground = d.numberBackground; c.numberShadow = d.numberShadow;
			c.gradientNumber = d.gradientNumber; c.gradientColors = d.gradientColors; c.absorptionColor = d.absorptionColor;
		});
		return 4;
	}

	private int mobs() {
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
		return 0;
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

	private void pick(int start, Consumer<Integer> onPick) {
		this.minecraft.setScreen(new ColourPickerScreen(this, start, v -> { onPick.accept(v); LightHealthConfig.save(); }));
	}

	private void resetButton(Runnable r) {
		addRenderableWidget(Button.builder(Component.literal("Reset this tab"), b -> { r.run(); LightHealthConfig.save(); rebuildWidgets(); })
			.bounds(colA, this.height - 26, W, H).build());
	}

	private void toggle(int x, int y, String label, boolean value, Consumer<Boolean> set, String tip) {
		addRenderableWidget(CycleButton.onOffBuilder(value)
			.create(x, y, W, H, Component.literal(label), (b, v) -> set.accept(v))).setTooltip(Tooltip.create(Component.literal(tip)));
	}

	private void slider(int x, int y, String label, double min, double max, double step, double value, Consumer<Float> set, String tip) {
		Slider s = new Slider(x, y, W, H, label, min, max, step, value, set, false);
		s.setTooltip(Tooltip.create(Component.literal(tip)));
		addRenderableWidget(s);
	}

	// ---------- render ----------

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.render(g, mouseX, mouseY, partial);
		LightHealthConfig c = LightHealthConfig.get();
		g.drawCenteredString(this.font, this.title, this.width / 2, 5, 0xFFFFFFFF);
		if (tab == Tab.NUMBER) {
			g.drawString(this.font, "Colours", colB, gradientLabelY, 0xFFAAAAAA, true);
			g.drawString(this.font, "Absorption", colB, absorbLabelY, 0xFFAAAAAA, true);
		}
		if (tab == Tab.MOBS) {
			if (pageLabel != null) g.drawString(this.font, pageLabel, pageLabelX, pageLabelY, 0xFFAAAAAA, true);
			return;
		}
		renderPreview(g, c, mouseX, mouseY);
	}

	/** Draws "popper" with the hearts/number stacked exactly as they would be in game. */
	private void renderPreview(GuiGraphics g, LightHealthConfig c, int mouseX, int mouseY) {
		float health = Math.min(testHealth, 20f);
		float absorb = Math.max(0f, testHealth - 20f);
		float max = 20f;
		boolean hasScore = !c.hideBelowName;

		String num = LightHealthConfig.format(health, absorb);
		int slots = HeartMath.slots(max, absorb);
		IndicatorLayout l = IndicatorLayout.compute(c, true, hasScore, this.font.width(num), slots);

		// Work out the stack height so the whole thing fits under the menu.
		int rows = Math.max(1, (slots + c.heartsPerRow - 1) / c.heartsPerRow);
		double stackTop = l.nameTop;
		if (l.showNumber) stackTop = Math.max(stackTop, l.numberTop);
		if (l.showHearts) stackTop = Math.max(stackTop, l.heartsBottom + rows * 10 * 0.025 * c.scale);
		double totalBlocks = 2.3 + Math.max(0, stackTop) + 0.1;
		int areaTop = menuBottom + 4, areaBottom = this.height - 32;
		float P = (float) Math.max(18, Math.min(110, (areaBottom - areaTop) / totalBlocks));
		int cx = this.width / 2;
		float feetY = areaBottom - 2;
		float anchorY = feetY - 2.3f * P;
		float t = 0.025f * P; // GUI pixels per name-tag pixel

		if (previewPlayer != null) {
			// Follows the mouse while you hover it, otherwise slowly turns side to side.
			boolean hover = Math.abs(mouseX - cx) < P && mouseY > feetY - 2.0f * P && mouseY < feetY;
			float lookX, lookY;
			if (hover) { lookX = mouseX; lookY = mouseY; }
			else {
				double s = System.currentTimeMillis() / 2500.0;
				lookX = cx + (float) Math.sin(s) * 3 * P;
				lookY = feetY - 1.6f * P;
			}
			InventoryScreen.renderEntityInInventoryFollowsMouse(g, (int) (cx - P), (int) (feetY - 2.0f * P), (int) (cx + P),
				(int) (feetY + 0.1f * P), (int) P, 0.0625f, lookX, lookY, previewPlayer);
		}

		// Server below-name line (only if not hidden), then the name.
		if (hasScore) {
			Component score = Component.literal(Integer.toString((int) Math.ceil(health)) + " ")
				.append(Component.literal("❤").withColor(0xFF5555));
			tag(g, score, cx, anchorY - (float) l.scoreTop * P, t, 0xFFFFFFFF, true, false);
		}
		tag(g, Component.literal(PreviewPlayer.NAME), cx, anchorY - (float) l.nameTop * P, t, 0xFFFFFFFF, true, true);

		if (!c.enabled) return;
		if (l.showNumber) {
			float ns = c.numberScale;
			float left = cx + (float) l.numberLeft * P;
			int w = this.font.width(num);
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(left, anchorY - (float) l.numberTop * P);
			pose.scale(t * ns, t * ns);
			if (c.numberBackground) g.fill(-1, -1, w, 8, 0x40000000);
			g.drawString(this.font, num, 0, 0, 0xFF000000 | c.numberColor(health, max, absorb), c.numberShadow);
			pose.popMatrix();
		}
		if (l.showHearts) {
			HeartDrawer.drawPreview(g, c, cx + (float) l.heartsCentreX * P, anchorY - (float) l.heartsBottom * P,
				health, max, absorb, t * c.scale);
		}
	}

	/** A name-tag style line, centred at cx with its top at y. */
	private void tag(GuiGraphics g, Component text, float cx, float y, float scale, int color, boolean bg, boolean shadow) {
		int w = this.font.width(text);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, y);
		pose.scale(scale, scale);
		if (bg) g.fill(-w / 2 - 1, -1, w / 2 + 1, 8, 0x40000000);
		g.drawString(this.font, text, -w / 2, 0, color, shadow);
		pose.popMatrix();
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
		private final boolean hp;

		Slider(int x, int y, int w, int h, String label, double min, double max, double step, double current, Consumer<Float> setter, boolean hp) {
			super(x, y, w, h, Component.empty(), (current - min) / (max - min));
			this.label = label; this.min = min; this.max = max; this.step = step; this.setter = setter; this.hp = hp;
			updateMessage();
		}

		private float real() {
			double v = min + value * (max - min);
			return (float) (Math.round(v / step) * step);
		}

		@Override protected void updateMessage() {
			float v = real();
			String txt = step >= 1 ? Integer.toString(Math.round(v)) : String.format("%.2f", v);
			if (hp) txt += v > 20f ? " HP (" + String.format("%.2f", v - 20f) + " absorption)" : " HP";
			setMessage(Component.literal(label + ": " + txt));
		}

		@Override protected void applyValue() { setter.accept(real()); }
	}
}
