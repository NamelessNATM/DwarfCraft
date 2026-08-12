package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.WarId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * A war between two civilizations, and the years it ran (§A8.1).
 *
 * <p>"Is this war ongoing" is not a field: it is whether the span is open, which is the same
 * question as "was it ongoing in year 40" asked about now. A region catching up through a war that
 * has since ended sees it running, because in the year it is running it was.
 */
public record War(WarId id, CivId aggressor, CivId defender, Span span) {
	public static final Codec<War> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.WAR.fieldOf("id").forGetter(War::id),
			SimIdCodecs.CIV.fieldOf("aggressor").forGetter(War::aggressor),
			SimIdCodecs.CIV.fieldOf("defender").forGetter(War::defender),
			Span.CODEC.forGetter(War::span))
			.apply(instance, War::new));

	public War {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(aggressor, "aggressor");
		Objects.requireNonNull(defender, "defender");
		Objects.requireNonNull(span, "span");

		if (aggressor.equals(defender)) {
			// DF validates entity diplomacy every year and hard-fails on self-referential state
			// (§A8.3). A civ at war with itself is that, and it is cheaper to refuse than to find.
			throw new IllegalArgumentException("civilization " + aggressor.display()
					+ " cannot be at war with itself");
		}
	}

	/** A war declared in {@code year} and still running. */
	public static War declared(WarId id, CivId aggressor, CivId defender, int year) {
		return new War(id, aggressor, defender, Span.opened(year));
	}

	public boolean ranIn(int year) {
		return span.contains(year);
	}

	/** Whether {@code civ} was one of the two belligerents. */
	public boolean involves(CivId civ) {
		return aggressor.equals(civ) || defender.equals(civ);
	}

	/** This war, ended in {@code year}. */
	public War ended(int year) {
		return new War(id, aggressor, defender, span.ending(year));
	}
}
