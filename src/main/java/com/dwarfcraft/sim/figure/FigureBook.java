package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * The people one pass can see, and the one thing it can do to them (§A7).
 *
 * <p>The universal pass touches every figure in scope every year — {@code figures × years} across a
 * three-century catch-up — so this interface is shaped by what that loop is allowed to cost. It
 * hands out {@link Life}, which is an id and a birth year and nothing else, and it hands them out
 * as one iteration rather than as a lookup per figure. A book that answered questions one field at
 * a time would put a map probe per figure per field per year into the cheap half of §A7, which is
 * affordable only while it stays cheap.
 *
 * <p>It is deliberately not the figure ledger. In a region catch-up the people being stepped are
 * drafts in a worker's scratch buffer and are not in any ledger yet (§S7.4); at global scope they
 * are records. Both are books, the pass cannot tell which it has, and neither case gives a stage a
 * handle it could use to reach a level or another region.
 *
 * <p>{@link #living()} is the set as it stood when the pass began. A death recorded during the
 * iteration does not change what is being iterated — a figure who dies is finished for the year,
 * not re-examined — so an implementation must snapshot rather than expose its live collection.
 */
public interface FigureBook {
	/** Everyone in scope, alive or dead. What the work-list producers draw from. */
	Collection<FigureId> figures();

	/** Everyone in scope who is alive, as of the start of this pass. */
	Collection<Life> living();

	/**
	 * Whether {@code figure} is already dead. A probe, not a scan: the work-list producers ask it
	 * once per figure per year and the answer has to cost a map lookup (§A7).
	 *
	 * <p>False for somebody this book has never heard of — a scope that cannot see them cannot say
	 * they are dead, and the caller's own scope check is what catches that.
	 */
	boolean isDead(FigureId figure);

	/**
	 * Records that {@code figure} died in {@code year} of {@code cause}.
	 *
	 * <p>Both facts come from the year the pass was running (§A7.1). Nothing here consults a span
	 * rolled at mint, because there is none to consult: a pre-rolled lifespan would be a ceiling
	 * that war, murder and beasts override, which is two mechanisms doing one job.
	 */
	void recordDeath(FigureId figure, int year, Identifier cause);

	/**
	 * Records that {@code figure} did {@code deed} once more (§A4 stage 8).
	 *
	 * <p>A tally, not an entry: a captain who fought two hundred battles stores one number, and what
	 * makes each battle referenceable is the event ledger reading forward, not a list on the person
	 * that grows with how long they lived (§S8.1).
	 */
	void recordDeed(FigureId figure, Identifier deed);

	/**
	 * What {@code figure} has done, as tallies. Empty for somebody this book has never heard of,
	 * which is the same answer as somebody who has done nothing — a scope that cannot see them
	 * cannot say what they did.
	 *
	 * <p>A probe with the same cost rule as {@link #isDead}: the work-list producers ask it once per
	 * figure per year to decide who is still under the composition cap (§2.4), so it has to be a map
	 * lookup rather than a scan.
	 *
	 * <p>Defaults to empty rather than being abstract, because a book whose people carry no deeds is
	 * a coherent scope and not an unimplemented one — the same reasoning as every default on
	 * {@link com.dwarfcraft.sim.worklist.WorkListScope}.
	 */
	default DeedCounts deeds(FigureId figure) {
		Objects.requireNonNull(figure, "figure");
		return DeedCounts.EMPTY;
	}

	/** A scope with nobody in it. What a book-less scope answers rather than a null. */
	static FigureBook empty() {
		return EmptyBook.INSTANCE;
	}

	/**
	 * One living person, reduced to what deciding their year costs: who they are and when they were
	 * born. Age is {@code year - birthYear} and is computed at the point of asking (§A7.1) — there
	 * is nowhere in this record to store one.
	 */
	record Life(FigureId figure, int birthYear) {
		public Life {
			Objects.requireNonNull(figure, "figure");
		}

		/** Their age in {@code year}. A subtraction; the reason no age is stored anywhere. */
		public int ageIn(int year) {
			return year - birthYear;
		}
	}

	/** The empty book. A pass over it does nothing, which is correct for a scope with no people. */
	enum EmptyBook implements FigureBook {
		INSTANCE;

		@Override
		public Collection<FigureId> figures() {
			return List.of();
		}

		@Override
		public Collection<Life> living() {
			return List.of();
		}

		@Override
		public void recordDeath(FigureId figure, int year, Identifier cause) {
			throw new IllegalStateException("figure " + figure.display() + " died in year " + year
					+ " of " + cause + " in a scope that has no people in it");
		}

		@Override
		public boolean isDead(FigureId figure) {
			return false;
		}

		@Override
		public void recordDeed(FigureId figure, Identifier deed) {
			throw new IllegalStateException("figure " + figure.display() + " did " + deed
					+ " in a scope that has no people in it");
		}
	}
}
