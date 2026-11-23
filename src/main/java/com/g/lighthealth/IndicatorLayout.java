package com.g.lighthealth;

import com.g.lighthealth.LightHealthConfig.NumberPos;

/**
 * Works out where the hearts and number go, in blocks relative to the name-tag anchor
 * (the point vanilla draws the name from). +y is up. Used by both the world renderer and the menu preview,
 * so the preview always matches the game.
 */
public final class IndicatorLayout {
	/** One name-tag line (vanilla uses 9 * 1.15 text px). */
	public static final double LINE = 9 * 1.15 * 0.025;
	/** Height of the text itself. */
	public static final double TEXT = 9 * 0.025;
	private static final double GAP = 0.05;

	// Results
	public boolean showNumber, showHearts;
	/** Top edge of the number text and its left edge. */
	public double numberTop, numberLeft;
	/** Bottom of the hearts block and its horizontal centre. */
	public double heartsBottom, heartsCentreX;
	/** How far the vanilla name tag is pushed up (scoreboard-style number below the name). */
	public double namePush;
	/** Where the server's below-name score line sits (top edge), if any. */
	public double scoreTop;
	/** Where the name sits (top edge). */
	public double nameTop;

	/**
	 * @param hasName   a name tag is being drawn
	 * @param hasScore  a server below-name line is being drawn
	 * @param numberTextPx width of the number text in text pixels
	 * @param totalHearts number of heart slots
	 */
	public static IndicatorLayout compute(LightHealthConfig c, boolean hasName, boolean hasScore,
			int numberTextPx, int totalHearts) {
		IndicatorLayout l = new IndicatorLayout();
		l.showHearts = c.showHearts && totalHearts > 0;
		l.showNumber = c.showNumber;
		NumberPos pos = c.effectiveNumberPos();
		double ns = c.numberScale, hs = c.scale;
		double numW = numberTextPx * 0.025 * ns;
		double numH = TEXT * ns;

		int perRow = Math.max(1, Math.min(totalHearts, c.heartsPerRow));
		int rows = Math.max(1, (totalHearts + c.heartsPerRow - 1) / c.heartsPerRow);
		double heartsW = ((perRow - 1) * 8 * c.spacing + 9) * 0.025 * hs;
		double heartsH = (rows * 10 - 1) * 0.025 * hs;
		double rowH = 9 * 0.025 * hs;

		double top; // highest thing placed so far
		l.numberLeft = -numW / 2;
		if (hasName) {
			// Bottom up: [server score] [number if below name] [name]
			double y = 0;
			if (hasScore) { l.scoreTop = y; y += LINE; }
			if (l.showNumber && pos == NumberPos.BELOW_NAME) {
				l.numberTop = y;
				y += LINE * ns;
				l.namePush = LINE * ns;
			}
			l.nameTop = y;
			top = y;
			if (l.showNumber && pos == NumberPos.ABOVE_NAME) {
				l.numberTop = top + GAP / 2 + numH;
				top = l.numberTop;
			}
		} else {
			// No name tag: start just above the head.
			top = 0;
			if (l.showNumber && (pos == NumberPos.BELOW_NAME || pos == NumberPos.ABOVE_NAME)) {
				l.numberTop = numH;
				top = numH;
			}
		}

		l.heartsBottom = top + (top > 0 || hasName ? GAP : 0) + c.height;
		l.heartsCentreX = 0;

		if (l.showNumber && pos == NumberPos.ABOVE_HEARTS) {
			l.numberTop = l.heartsBottom + heartsH + GAP / 2 + numH;
		} else if (l.showNumber && pos.besideHearts()) {
			// Level with the bottom row of hearts.
			l.numberTop = l.heartsBottom + (rowH + numH) / 2;
			double gap = 0.06 * Math.max(hs, ns);
			boolean left = pos == NumberPos.LEFT_OF_HEARTS;
			if (c.centreWithNumber) {
				double g = heartsW + gap + numW;
				if (left) { l.numberLeft = -g / 2; l.heartsCentreX = -g / 2 + numW + gap + heartsW / 2; }
				else { l.heartsCentreX = -g / 2 + heartsW / 2; l.numberLeft = -g / 2 + heartsW + gap; }
			} else {
				l.numberLeft = left ? -heartsW / 2 - gap - numW : heartsW / 2 + gap;
			}
		}
		return l;
	}
}
