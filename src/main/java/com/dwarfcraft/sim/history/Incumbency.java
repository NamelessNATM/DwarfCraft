package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * Who holds one office of one civilization, how strongly they are bound to it, and when (§S3.2).
 *
 * <p>This is the position <em>assignment</em> §S3.2 said the derived-entity copy never carries: the
 * roster on {@link com.dwarfcraft.sim.race.CivTemplate} says which offices a civilization has, and
 * this says who held one of them and when.
 *
 * <h2>What survived succession.md §3's reconciliation, and why it is this half</h2>
 *
 * <p>~~A vacancy is the absence of a record rather than a record holding nobody: an office with no
 * incumbent is not a fact that needs storing, and storing it would put one row per office per
 * civilization on an always-resident structure to say nothing.~~ Falsified (§2.1). The empty seat is
 * a record and is now {@link com.dwarfcraft.sim.office.Seat}, which carries the current holder, the
 * last holder and whether the seat is active.
 *
 * <p><b>This record is not replaced by it, because the two answer different questions and only one
 * of them is dated.</b> A seat answers <em>who holds this now and who held it last</em> — two
 * figures, no years, overwritten in place at every succession. This is the tenure: a holder and the
 * span they held it over, appended and never rewritten, which is what makes a year-40 query
 * answerable while global history sits at 300 (§A8.1). A seat cannot answer it — it keeps exactly
 * one predecessor — and a ledger of tenures cannot answer the seat's, because "nobody holds this"
 * and "no seat was ever materialised here" are the same absence in it. The overlap is one
 * sentence-long fact, current occupancy, and it is stated twice on purpose: the seat is what the
 * pass reads and writes, and the tenure is what history reads.
 *
 * <p>The pair is written together where they coincide, the way {@link Reign} and this one already
 * are: an install writes the seat and appends the tenure, and a vacate closes the tenure's span.
 *
 * <h2>Why this is not the reign said twice</h2>
 *
 * <p>{@link Reign} answers <em>who led this civilization</em>; this answers <em>who holds this
 * office</em>. They coincide for exactly one seat in year 1 and diverge immediately afterwards: the
 * claim work-list fills the other offices, and those incumbencies have no reign at all because
 * holding the brokership is not ruling. Deriving one from the other would therefore mean deriving
 * the general case from the special one.
 *
 * <p>Where they do coincide, {@link CivFounder} writes both from one scan and one figure, so the
 * founding pair cannot be inconsistent at the point it is written.
 *
 * <h2>Strength</h2>
 *
 * <p>DF's historical figures hold entity links carrying a strength, and a founding ruler's position
 * link is written at {@link #MAXIMUM}. It is stored rather than assumed because it is a property of
 * this link and not of the office: the succession and the claim work-list will write links at other
 * strengths against the same positions, and a constant here would have to become a field then — a
 * migration for a value the record could have carried from the start.
 *
 * <p><b>Nothing reads it yet, and nothing should be given to read it to justify the field.</b> Its
 * consumer is the prestige score the births design describes (§D3.3), whose other two inputs —
 * office precedence and hero reputation — do not exist here.
 *
 * <p>The holder is a {@link FigureId} and is not resolved (§S2.1): an incumbent may be dead,
 * stripped to a tombstone or in an unloaded region, and none of that changes who held the office.
 *
 * @param position the office, as the id the roster declared it under. Unresolved: there is no
 *        position table to check it against, and the roster is the only thing that names offices
 * @param strength how strongly the holder is bound to the civilization through this office, 0 to
 *        {@link #MAXIMUM}
 */
public record Incumbency(CivId civ, Identifier position, FigureId holder, int strength, Span span) {
	/** What a founding ruler's link is written at (§S3.1), and the top of DF's range. */
	public static final int MAXIMUM = 100;

	public static final Codec<Incumbency> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.CIV.fieldOf("civ").forGetter(Incumbency::civ),
			Identifier.CODEC.fieldOf("position").forGetter(Incumbency::position),
			SimIdCodecs.FIGURE.fieldOf("holder").forGetter(Incumbency::holder),
			Codec.intRange(0, MAXIMUM).fieldOf("strength").forGetter(Incumbency::strength),
			Span.CODEC.forGetter(Incumbency::span))
			.apply(instance, Incumbency::new));

	public Incumbency {
		Objects.requireNonNull(civ, "civ");
		Objects.requireNonNull(position, "position");
		Objects.requireNonNull(holder, "holder");
		Objects.requireNonNull(span, "span");

		if (strength < 0 || strength > MAXIMUM) {
			throw new IllegalArgumentException("an incumbency of " + position + " at strength "
					+ strength + "; a link's strength runs 0 to " + MAXIMUM);
		}
	}

	/** {@code holder} took {@code position} in {@code year} and has not left it. */
	public static Incumbency took(CivId civ, Identifier position, FigureId holder, int strength,
			int year) {
		return new Incumbency(civ, position, holder, strength, Span.opened(year));
	}

	/** The founding ruler's seat: the law-making office, bound at {@link #MAXIMUM} (§S3.1). */
	public static Incumbency seated(CivId civ, Identifier position, FigureId ruler, int year) {
		return took(civ, position, ruler, MAXIMUM, year);
	}

	public boolean heldIn(int year) {
		return span.contains(year);
	}

	/** This incumbency, over in {@code year} — by death, by deposition or by the civ's fall. */
	public Incumbency ended(int year) {
		return new Incumbency(civ, position, holder, strength, span.ending(year));
	}

	/** What identifies the seat rather than the tenure: one office of one civilization. */
	public boolean isSeat(CivId ofCiv, Identifier office) {
		return civ.equals(ofCiv) && position.equals(office);
	}
}
