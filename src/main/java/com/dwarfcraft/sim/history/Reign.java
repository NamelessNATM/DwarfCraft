package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * Who ruled a civilization, and when (§A8.1).
 *
 * <p>There is no "current ruler" field anywhere for this to be the history of. A civ's ruler in any
 * year — including this one — is the reign whose span contains that year, so "who rules now" and
 * "who ruled when this hall was built" are the same lookup with a different argument. That is
 * §A8.2: the spans increase what can be asked rather than trading depth for convenience.
 *
 * <p>The ruler is a {@link FigureId} and is not resolved here (§S2.1). They may be dead, stripped to
 * a tombstone, or sitting in an unloaded region, and none of that changes who held the throne.
 */
public record Reign(CivId civ, FigureId ruler, Span span) {
	public static final Codec<Reign> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.CIV.fieldOf("civ").forGetter(Reign::civ),
			SimIdCodecs.FIGURE.fieldOf("ruler").forGetter(Reign::ruler),
			Span.CODEC.forGetter(Reign::span))
			.apply(instance, Reign::new));

	public Reign {
		Objects.requireNonNull(civ, "civ");
		Objects.requireNonNull(ruler, "ruler");
		Objects.requireNonNull(span, "span");
	}

	/** A reign that began in {@code year} and has not ended. */
	public static Reign acceded(CivId civ, FigureId ruler, int year) {
		return new Reign(civ, ruler, Span.opened(year));
	}

	public boolean ruledIn(int year) {
		return span.contains(year);
	}

	/** This reign, ended in {@code year} — by death, deposition or the fall of the civ. */
	public Reign ended(int year) {
		return new Reign(civ, ruler, span.ending(year));
	}
}
