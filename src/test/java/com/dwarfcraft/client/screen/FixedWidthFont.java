package com.dwarfcraft.client.screen;

import com.mojang.blaze3d.font.GlyphInfo;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.util.RandomSource;

/**
 * A {@link Font} whose every glyph is the same width, for measuring layouts without a game.
 *
 * <p>Real glyph advances come from the resource pack, which needs a loaded client. Everything above
 * the glyph — {@code StringSplitter}, {@code MultiLineLabel}, and so the height of a wrapped text
 * block — is ordinary arithmetic over those advances, and that arithmetic is what a geometry test is
 * actually checking. So the advance is stubbed and the arithmetic is vanilla's own.
 *
 * <p>{@value #ADVANCE} is the width of a majority of the default font's ASCII glyphs, and it is an
 * over-estimate for the narrow ones ({@code i}, {@code l}, punctuation) rather than an under-, so a
 * wrapped block measures at least as tall here as it renders. A geometry test that passes on this
 * font is not passing because the text was assumed narrower than it is.
 */
final class FixedWidthFont extends Font {
	/** Advance per glyph, including the one-pixel gap vanilla puts after each. */
	static final float ADVANCE = 6.0f;

	FixedWidthFont() {
		super(new FlatProvider());
	}

	private record FlatProvider() implements Font.Provider {
		@Override
		public GlyphSource glyphs(FontDescription description) {
			return FlatGlyphs.INSTANCE;
		}

		@Override
		public EffectGlyph effect() {
			throw new UnsupportedOperationException("nothing is rendered in a geometry test");
		}
	}

	private record FlatGlyphs() implements GlyphSource {
		private static final FlatGlyphs INSTANCE = new FlatGlyphs();

		@Override
		public BakedGlyph getGlyph(int codePoint) {
			return FlatGlyph.INSTANCE;
		}

		@Override
		public BakedGlyph getRandomGlyph(RandomSource random, int codePoint) {
			return FlatGlyph.INSTANCE;
		}
	}

	private record FlatGlyph() implements BakedGlyph {
		private static final FlatGlyph INSTANCE = new FlatGlyph();

		@Override
		public GlyphInfo info() {
			return GlyphInfo.simple(ADVANCE);
		}

		@Override
		public TextRenderable.Styled createGlyph(float x, float y, int colour, int shadow,
				Style style, float a, float b) {
			throw new UnsupportedOperationException("nothing is rendered in a geometry test");
		}
	}
}
