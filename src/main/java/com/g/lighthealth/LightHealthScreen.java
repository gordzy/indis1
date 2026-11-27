package com.g.lighthealth;

import net.minecraft.client.gui.GuiGraphicsExtractor;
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
	private enum Tab { GENERAL("General"), HEARTS("Hearts"), NUMBER("Number"), POPUPS("Popups"), MOBS("Mobs");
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

		int tabW = (contentW - 4 * 4) / 5;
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
			case POPUPS -> popups();
			case MOBS -> mobs();
		};
		menuBottom = top + rows * GAP;

		if (tab != Tab.MOBS && tab != Tab.POPUPS) {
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
		toggle(colA, y, "Show on mobs", c.showMobs, v -> c.showMobs = v, "Pick individual mobs in the Mobs tab");

		y = top;
		toggle(colB, y, "Invisible (armour/glow)", c.showInvisible, v -> c.showInvisible = v,
			"Show invisible players and mobs that are glowing or wearing armour. Fully invisible ones never show."); y += GAP;
		toggle(colB, y, "Hide server below-name", c.hideBelowName, v -> c.hideBelowName = v,
			"Hides the server's scoreboard line under names"); y += GAP;
		toggle(colB, y, "Exact health (own bar)", c.exactSelf, v -> c.exactSelf = v,
			"Your own health bar fills to your exact health"); y += GAP;
		addRenderableWidget(Button.builder(Component.literal("Key binds..."),
			b -> this.minecraft.gui.setScreen(new KeyBindsScreen(this, this.minecraft.options)))
			.tooltip(Tooltip.create(Component.literal("All unbound by default. Look under \"" + LightHealthClient.NAME + "\"")))
			.bounds(colB, y, W, H).build());

		addRenderableWidget(Button.builder(Component.literal("Reset everything"), b -> {
			LightHealthConfig.reset();
			rebuildWidgets();
		}).bounds(colA, this.height - 26, W, H).build());
		return 4;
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
		slider(colB, y, "Hearts per row", 10, 50, 1, c.heartsPerRow, v -> c.heartsPerRow = Math.round(v),
			"How many hearts before starting a new row (10-50). Absorption carries on along the same row until it's full."); y += GAP;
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
			.create(colA, y, W, H, Component.literal("Centre"), (b, v) -> { c.centreWithNumber = v; rebuildWidgets(); });
		centre.setTooltip(Tooltip.create(Component.literal("Beside the name: ON joins the number onto the name tag (like TierTagger) and "
			+ "re-centres it; OFF puts it beside the tag without moving the name. Beside the hearts: centre the hearts and number together.")));
		centre.active = c.numberPos.besideHearts() || c.numberPos.besideName();
		addRenderableWidget(centre); y += GAP;
		toggle(colA, y, "Background", c.numberBackground, v -> c.numberBackground = v, "Dark box behind the number, like name tags"); y += GAP;
		addRenderableWidget(CycleButton.<LightHealthConfig.HudMode>builder(m -> Component.literal(m.label), c.hudMode)
			.withValues(LightHealthConfig.HudMode.values())
			.create(colA, y, W, H, Component.literal("On screen"), (b, v) -> c.hudMode = v))
			.setTooltip(Tooltip.create(Component.literal("Show a health number on your screen: yours, the last player or mob you hit, or both. "
				+ "Last hit shows until they leave render distance."))); y += GAP;
		Slider gap = new Slider(colA, y, W, H, "Name gap", 0, 40, 1, c.nameGap, v -> c.nameGap = v, false);
		gap.setTooltip(Tooltip.create(Component.literal("Left/right of name with Centre off: space between the name tag and the number. "
			+ "Raise it if a client icon (like Lunar's) overlaps the number.")));
		gap.active = c.numberPos.besideName() && !c.centreWithNumber;
		addRenderableWidget(gap);

		y = top;
		toggle(colB, y, "Text shadow", c.numberShadow, v -> c.numberShadow = v, "Drop shadow on the number"); y += GAP;
		toggle(colB, y, "Colour by health", c.gradientNumber, v -> c.gradientNumber = v,
			"Green at full, red when low, and the absorption colour while they have absorption"); y += GAP;

		// Gradient: one square per colour, low health on the left.
		gradientLabelY = y + 6;
		int labelW = this.font.width("Colours ") + 2;
		int[] stops = c.gradientStops();
		int avail = W - labelW;
		int sq = Math.max(8, Math.min(16, (avail + 2) / Math.max(1, stops.length) - 2));
		int x = colB + labelW;
		for (int i = 0; i < stops.length; i++) {
			final int idx = i;
			final int col = stops[i];
			String which = i == 0 ? " (low health)" : i == stops.length - 1 ? " (full health)" : "";
			addRenderableWidget(new ColourSwatch(x, y + (H - sq) / 2, sq, col, false, "Colour " + (i + 1) + which + " - click to change",
				() -> pick(col, v -> { int[] s2 = c.gradientStops().clone(); s2[idx] = v; c.setGradientStops(s2); })));
			x += sq + 2;
		}
		y += GAP;
		absorbLabelY = y + 6;
		int absX = colB + this.font.width("Absorption ") + 2;
		int ac = c.absorptionRgb();
		addRenderableWidget(new ColourSwatch(absX, y + 2, 16, ac, false, "Absorption colour - click to change",
			() -> pick(ac, v -> c.absorptionColor = String.format("%06X", v))));
		Button add = Button.builder(Component.literal("+"), b -> {
			int[] s2 = c.gradientStops();
			if (s2.length >= 10) return;
			int[] n = new int[s2.length + 1];
			System.arraycopy(s2, 0, n, 0, s2.length);
			n[s2.length] = s2[s2.length - 1];
			c.setGradientStops(n);
			rebuildWidgets();
		}).bounds(colB + W - 40, y, 18, H).tooltip(Tooltip.create(Component.literal("Add a gradient colour (up to 10)"))).build();
		add.active = stops.length < 10;
		addRenderableWidget(add);
		Button rem = Button.builder(Component.literal("-"), b -> {
			int[] s2 = c.gradientStops();
			if (s2.length <= 1) return;
			int[] n = new int[s2.length - 1];
			System.arraycopy(s2, 0, n, 0, n.length);
			c.setGradientStops(n);
			rebuildWidgets();
		}).bounds(colB + W - 18, y, 18, H).tooltip(Tooltip.create(Component.literal("Remove the last gradient colour"))).build();
		rem.active = stops.length > 1;
		addRenderableWidget(rem);
		y += GAP;
		addRenderableWidget(Button.builder(Component.literal("Move on-screen number..."),
			b -> this.minecraft.gui.setScreen(new HudEditScreen(this)))
			.tooltip(Tooltip.create(Component.literal("Drag it where you want it and scroll to resize")))
			.bounds(colB, y, W, H).build());

		resetButton(() -> {
			LightHealthConfig d = new LightHealthConfig();
			c.numberPos = d.numberPos; c.numberScale = d.numberScale; c.centreWithNumber = d.centreWithNumber;
			c.numberBackground = d.numberBackground; c.numberShadow = d.numberShadow;
			c.gradientNumber = d.gradientNumber; c.gradientColors = d.gradientColors; c.absorptionColor = d.absorptionColor;
			c.hudMode = d.hudMode; c.hudX = d.hudX; c.hudY = d.hudY; c.hudScale = d.hudScale; c.nameGap = d.nameGap;
		});
		return 6;
	}

	private int popups() {
		LightHealthConfig c = LightHealthConfig.get();
		labels.clear();
		int y = top;
		toggle(colA, y, "Damage popups", c.popups, v -> c.popups = v, "Numbers float off players and mobs when they take damage"); y += GAP;
		slider(colA, y, "Size", 0.5, 3.0, 0.05, c.popupScale, v -> c.popupScale = v, "1.00 = name-tag size"); y += GAP;
		toggle(colA, y, "Bold", c.popupBold, v -> c.popupBold = v, "Bold text"); y += GAP;
		toggle(colA, y, "Text shadow", c.popupShadow, v -> c.popupShadow = v, "Drop shadow on the popups"); y += GAP;
		slider(colA, y, "Start height", 0, 1.5, 0.05, c.popupHeight, v -> c.popupHeight = v,
			"Where they come off the target: 0 = feet, 1.00 = top of the head"); y += GAP;
		slider(colA, y, "Float up", 0, 2, 0.05, c.popupRise, v -> c.popupRise = v, "How far they float up, in blocks");

		y = top;
		labels.add(new Object[] { "Colour", colB, y + 6 });
		int dc = c.popupRgb();
		addRenderableWidget(new ColourSwatch(colB + this.font.width("Colour ") + 2, y + 2, 16, dc, false, "Damage colour - click to change",
			() -> pick(dc, v -> c.popupColor = String.format("%06X", v)))); y += GAP;
		toggle(colB, y, "Healing popups", c.popupHeal, v -> c.popupHeal = v, "Also show a + number when they heal"); y += GAP;
		labels.add(new Object[] { "Heal colour", colB, y + 6 });
		int hc = c.popupHealRgb();
		addRenderableWidget(new ColourSwatch(colB + this.font.width("Heal colour ") + 2, y + 2, 16, hc, false, "Healing colour - click to change",
			() -> pick(hc, v -> c.popupHealColor = String.format("%06X", v)))); y += GAP;
		toggle(colB, y, "Only my hits", c.popupOnlyMine, v -> c.popupOnlyMine = v, "Only show popups on players and mobs you hit"); y += GAP;
		slider(colB, y, "Spread", 0, 1.5, 0.05, c.popupSpread, v -> c.popupSpread = v, "How far sideways they can randomly start, in blocks"); y += GAP;
		slider(colB, y, "Duration", 0.3, 3, 0.05, c.popupDuration, v -> c.popupDuration = v, "Seconds each popup stays up");

		y = top + GAP * 6;
		addRenderableWidget(CycleButton.<Integer>builder(v -> Component.literal(Integer.toString(v)), c.popupDecimals)
			.withValues(0, 1, 2)
			.create(colA, y, W, H, Component.literal("Decimals"), (b, v) -> c.popupDecimals = v))
			.setTooltip(Tooltip.create(Component.literal("Decimal places on the popups")));

		resetButton(() -> {
			LightHealthConfig d = new LightHealthConfig();
			c.popups = d.popups; c.popupColor = d.popupColor; c.popupHeal = d.popupHeal; c.popupHealColor = d.popupHealColor;
			c.popupScale = d.popupScale; c.popupBold = d.popupBold; c.popupShadow = d.popupShadow; c.popupHeight = d.popupHeight;
			c.popupSpread = d.popupSpread; c.popupRise = d.popupRise; c.popupDuration = d.popupDuration;
			c.popupDecimals = d.popupDecimals; c.popupOnlyMine = d.popupOnlyMine;
		});
		return 7;
	}

	private final List<Object[]> labels = new ArrayList<>();
	private final List<float[]> previewPopups = new ArrayList<>();
	private long nextPreviewPopup = 0;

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

		toggle(colA, top + GAP, "Hearts on mobs", c.mobHearts, v -> c.mobHearts = v, "Show hearts above mobs");
		toggle(colB, top + GAP, "Number on mobs", c.mobNumber, v -> c.mobNumber = v, "Show the health number on mobs");

		EditBox search = new EditBox(this.font, colA, top + GAP * 2, W * 2 + 6, H, Component.literal("Search"));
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
		int listTop = top + GAP * 3;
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
		this.minecraft.gui.setScreen(new ColourPickerScreen(this, start, v -> { onPick.accept(v); LightHealthConfig.save(); }));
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
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		super.extractRenderState(g, mouseX, mouseY, partial);
		LightHealthConfig c = LightHealthConfig.get();
		g.centeredText(this.font, this.title, this.width / 2, 5, 0xFFFFFFFF);
		if (tab == Tab.NUMBER) {
			g.text(this.font, "Colours", colB, gradientLabelY, 0xFFAAAAAA, true);
			g.text(this.font, "Absorption", colB, absorbLabelY, 0xFFAAAAAA, true);
		}
		if (tab == Tab.POPUPS) {
			for (Object[] lb : labels) g.text(this.font, (String) lb[0], (int) lb[1], (int) lb[2], 0xFFAAAAAA, true);
		}
		if (tab == Tab.MOBS) {
			if (pageLabel != null) g.text(this.font, pageLabel, pageLabelX, pageLabelY, 0xFFAAAAAA, true);
			return;
		}
		renderPreview(g, c, mouseX, mouseY);
	}

	/** Draws "popper" with the hearts/number stacked exactly as they would be in game. */
	private void renderPreview(GuiGraphicsExtractor g, LightHealthConfig c, int mouseX, int mouseY) {
		float health = Math.min(testHealth, 20f);
		float absorb = Math.max(0f, testHealth - 20f);
		float max = 20f;
		boolean hasScore = !c.hideBelowName;

		String num = LightHealthConfig.format(health, absorb);
		int slots = HeartMath.slots(max, absorb);
		IndicatorLayout l = IndicatorLayout.compute(c, c.showHearts, c.showNumber, true, hasScore,
			this.font.width(num), this.font.width(PreviewPlayer.NAME), slots);

		// Same size on every tab (sized for the Hearts tab), and never depends on what's being previewed.
		int areaTop = top + 4 * GAP + GAP + 6, areaBottom = this.height - 32;
		float P = (float) Math.max(14, Math.min(75, (areaBottom - areaTop) / 3.3 * 0.67));
		int cx = this.width / 2;
		float feetY = areaBottom - Math.max(10, (areaBottom - areaTop) / 8f);
		float anchorY = feetY - 2.3f * P;
		float t = 0.025f * P; // GUI pixels per name-tag pixel

		if (previewPlayer != null) {
			// Always looks toward your cursor.
			float lookX = mouseX, lookY = mouseY;
			InventoryScreen.extractEntityInInventoryFollowsMouse(g, (int) (cx - P), (int) (feetY - 2.0f * P), (int) (cx + P),
				(int) (feetY + 0.1f * P), (int) P, 0.0625f, lookX, lookY, previewPlayer);
		}

		// Server below-name line (only if not hidden), then the name.
		if (hasScore) {
			Component score = Component.literal(Integer.toString((int) Math.ceil(health)) + " ")
				.append(Component.literal("❤").withColor(0xFF5555));
			tag(g, score, cx, anchorY - (float) l.scoreTop * P, t, 0xFFFFFFFF, true, false);
		}
		Component nameTag = Component.literal(PreviewPlayer.NAME);
		if (c.enabled && l.numberInName != 0) nameTag = JoinedName.join(nameTag, l.numberInName < 0, health, max, absorb);
		tag(g, nameTag, cx, anchorY - (float) l.nameTop * P, t, 0xFFFFFFFF, true, true);
		if (tab == Tab.POPUPS) renderPreviewPopups(g, c, cx, feetY, P);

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
			g.text(this.font, num, 0, 0, 0xFF000000 | c.numberColor(health, max, absorb), c.numberShadow);
			pose.popMatrix();
		}
		if (l.showHearts) {
			HeartDrawer.drawPreview(g, c, cx + (float) l.heartsCentreX * P, anchorY - (float) l.heartsBottom * P,
				health, max, absorb, t * c.scale);
		}
	}

	/** Example popups coming off popper so the settings can be seen. */
	private void renderPreviewPopups(GuiGraphicsExtractor g, LightHealthConfig c, float cx, float feetY, float P) {
		if (!c.enabled || !c.popups) return;
		long now = System.currentTimeMillis();
		if (now >= nextPreviewPopup) {
			float off = (float) ((Math.random() - 0.5) * c.popupSpread);
			boolean heal = c.popupHeal && Math.random() < 0.3;
			previewPopups.add(new float[] { (float) (1 + Math.random() * 5), off, heal ? 1 : 0, now });
			nextPreviewPopup = now + 450;
		}
		previewPopups.removeIf(p -> now - (long) p[3] > c.popupDuration * 1000);
		for (float[] p : previewPopups) {
			float[] a = DamagePopups.animate((long) p[3], c);
			boolean heal = p[2] > 0;
			int rgb = heal ? c.popupHealRgb() : c.popupRgb();
			int alpha = Math.max(5, Math.round(a[2] * 255f));
			net.minecraft.network.chat.MutableComponent text = Component.literal(DamagePopups.format(p[0], heal, c.popupDecimals));
			if (c.popupBold) text = text.withStyle(net.minecraft.ChatFormatting.BOLD);
			float sc = 0.025f * P * c.popupScale * a[3];
			float y = feetY - (1.8f * c.popupHeight + a[1]) * P;
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(cx + p[1] * P, y);
			pose.scale(sc, sc);
			int w = this.font.width(text);
			g.text(this.font, text, -w / 2, -4, (alpha << 24) | rgb, c.popupShadow);
			pose.popMatrix();
		}
	}

	/** A name-tag style line, centred at cx with its top at y. */
	private void tag(GuiGraphicsExtractor g, Component text, float cx, float y, float scale, int color, boolean bg, boolean shadow) {
		int w = this.font.width(text);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, y);
		pose.scale(scale, scale);
		if (bg) g.fill(-w / 2 - 1, -1, w / 2 + 1, 8, 0x40000000);
		g.text(this.font, text, -w / 2, 0, color, shadow);
		pose.popMatrix();
	}

	@Override
	public void onClose() {
		LightHealthConfig.save();
		this.minecraft.gui.setScreen(parent);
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
