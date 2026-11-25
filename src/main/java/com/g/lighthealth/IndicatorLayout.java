package com.g.lighthealth;

import com.g.lighthealth.LightHealthConfig.NumberPos;

/**
 * Works out where the hearts and number go, in blocks relative to the name-tag anchor
 * (the point vanilla draws the name from). +y is up. Used by both the world renderer and the menu preview,
 * so the preview always matches the game. The name tag itself is never moved.
 */
public final class IndicatorLayout {
	/** One name-tag line (vanilla uses 9 * 1.15 text px). */
	public static final double LINE = 9 * 1.15 * 0.025;
	/** Height of the text itself. */
	public static final double TEXT = 9 * 0.025;
	private static final double GAP = 0.05;

	public boolean showNumber, showHearts;
	/** Top edge of the number text and its left edge. */
	public double numberTop, numberLeft;
	/** Bottom of the hearts block and its horizontal centre. */
	public double heartsBottom, heartsCentreX;
	/** Top edges of the server below-name line and the name. */
	public double scoreTop, nameTop;
	/** -1 / 1 when the number is joined onto the name (left / right), 0 otherwise. */
	public int numberInName;

	public static IndicatorLayout compute(LightHealthConfig c, boolean hearts, boolean number, boolean hasName, boolean hasScore,
			int numberTextPx, int nameTextPx, int totalHearts) {
		IndicatorLayout l = new IndicatorLayout();
		l.showHearts = hearts && totalHearts > 0;
		l.showNumber = number;
		NumberPos pos = c.effectiveNumberPos(l.showHearts);
		if (!hasName && pos.besideName()) pos = NumberPos.ABOVE_NAME;
		double ns = c.numberScale, hs = c.scale;
		double numW = numberTextPx * 0.025 * ns;
		double numH = TEXT * ns;

		int perRow = Math.max(1, Math.min(totalHearts, c.heartsPerRow));
		int rows = Math.max(1, (totalHearts + c.heartsPerRow - 1) / c.heartsPerRow);
		double heartsW = ((perRow - 1) * 8 * c.spacing + 9) * 0.025 * hs;
		double heartsH = (rows * 10 - 1) * 0.025 * hs;
		double rowH = 9 * 0.025 * hs;

		double top;
		l.numberLeft = -numW / 2;
		if (hasName) {
			// Vanilla: server line at the anchor, the name one line above it.
			l.scoreTop = 0;
			l.nameTop = hasScore ? LINE : 0;
			top = l.nameTop;
			if (l.showNumber && pos == NumberPos.ABOVE_NAME) {
				l.numberTop = top + GAP / 2 + numH;
				top = l.numberTop;
			} else if (l.showNumber && pos.besideName() && c.centreWithNumber) {
				// Joined onto the name itself (JoinedName), so the tag draws it. Nothing to draw here.
				l.showNumber = false;
				l.numberInName = pos.left() ? -1 : 1;
			} else if (l.showNumber && pos.besideName()) {
				// Not centred: drawn just outside the name so the name doesn't move.
				l.numberTop = l.nameTop - TEXT / 2 + numH / 2;
				double nameHalf = nameTextPx * 0.025 / 2 + 0.025; // + the name tag's background edge
				double gap = 0.05 + c.nameGap * 0.025;
				l.numberLeft = pos.left() ? -nameHalf - gap - numW : nameHalf + gap;
				top = Math.max(top, l.numberTop);
			}
		} else {
			// No name tag: start just above the head.
			top = 0;
			if (l.showNumber && pos == NumberPos.ABOVE_NAME) {
				l.numberTop = numH;
				top = numH;
			}
		}

		double centreX = l.heartsCentreX;
		l.heartsBottom = top + (top > 0 || hasName ? GAP : 0) + c.height;

		if (l.showNumber && pos == NumberPos.ABOVE_HEARTS) {
			l.numberTop = l.heartsBottom + heartsH + GAP / 2 + numH;
		} else if (l.showNumber && pos.besideHearts()) {
			// Level with the bottom row of hearts; follows the hearts' size and spacing.
			l.numberTop = l.heartsBottom + (rowH + numH) / 2;
			double gap = 0.06 * Math.max(hs, ns);
			boolean left = pos.left();
			if (c.centreWithNumber) {
				double g = heartsW + gap + numW;
				if (left) { l.numberLeft = -g / 2; l.heartsCentreX = -g / 2 + numW + gap + heartsW / 2; }
				else { l.heartsCentreX = -g / 2 + heartsW / 2; l.numberLeft = -g / 2 + heartsW + gap; }
			} else {
				l.heartsCentreX = centreX;
				l.numberLeft = left ? -heartsW / 2 - gap - numW : heartsW / 2 + gap;
			}
		}
		return l;
	}
}
