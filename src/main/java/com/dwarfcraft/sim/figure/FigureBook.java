package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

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
	 * <p>Both facts come from the year the pass was running (§A7.1). A death by age is written when
	 * the derived deadline has arrived and a death by anything else is written when it happens; the
	 * two do not meet, because a figure written down here leaves {@link #living()} and is never
	 * asked about again (§A7.2). Nothing here reads a derived year, and nothing here writes one.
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

	/**
	 * What {@code figure} looks like (§D3, §6). Read once per conception rather than once per figure
	 * per year, which is why it is a probe here and not a component of {@link Life}: the birth path
	 * is bounded by the quota and the universal pass must not grow a field for it.
	 *
	 * <p><b>{@link Genome#EMPTY} for somebody this book has never heard of, and for somebody whose
	 * people declares no trait</b> — which today is every shipped race. The two are the same answer
	 * on purpose: a genome is a table with no rows rather than an absent thing (§6.2), so a mixer
	 * handed one produces a child with an empty table rather than branching on whether it had a
	 * parent to read.
	 *
	 * <p>Defaults to empty rather than being abstract, for the reason {@link #deeds} does: a book
	 * whose people carry no genes is a coherent scope and not an unimplemented one.
	 */
	default Genome genes(FigureId figure) {
		Objects.requireNonNull(figure, "figure");
		return Genome.EMPTY;
	}

	/**
	 * What {@code figure} belongs to (§E4), if anything. A probe on the same terms as {@link #genes}
	 * and for the same reason: the birth path reads it once per child and the universal pass must
	 * not grow a field for it (§A7).
	 *
	 * <p><b>An absence is somebody who belongs to nothing</b>, which is everybody a region's own pass
	 * produces — the pass founds nobody into anything ({@code FigureDraft#living}), because a worker
	 * holds no world to ask who owns the ground — and is also the answer for somebody this book has
	 * never heard of. The two are the same answer on purpose: a birth handed one mints a child with
	 * no affiliation rather than branching on whether the mother was resolvable, which is how the
	 * genome probe next door already behaves.
	 *
	 * <p><b>The commit is where that stops being the last word (V5.1b).</b> A resident committed by
	 * the founding is seeded with the civilization holding their region, so the answer this probe
	 * gives for one person differs between the tier that generated them and the tier that recorded
	 * them. That is not a disagreement: a draft says what its pass knew, and a record says what the
	 * world does.
	 *
	 * <p>Defaults to empty rather than being abstract, for the reason {@link #genes} does: a book
	 * whose people belong to nothing is a coherent scope and not an unimplemented one.
	 */
	default Optional<EntityId> primaryEntity(FigureId figure) {
		Objects.requireNonNull(figure, "figure");
		return Optional.empty();
	}

	/** A scope with nobody in it. What a book-less scope answers rather than a null. */
	static FigureBook empty() {
		return EmptyBook.INSTANCE;
	}

	/**
	 * One living person, reduced to what deciding their year costs: who they are, what people they
	 * are of, and when they were born. Age is {@code year - birthYear} and is computed at the point
	 * of asking (§A7.1) — there is nowhere in this record to store one.
	 *
	 * <p>The race is here because the natural-death check needs the range its people declares
	 * (§A7.2), and looking it up per figure per year would put a lookup into the cheap half of §A7
	 * that the iteration already had in hand. It is the id and not the {@code Race}: a book is
	 * assembled from drafts and records, which store the id, and resolving it against the pack's
	 * table is the reader's job.
	 *
	 * <p>{@code home} is here for the same reason and for one more: the {@code single} list is built
	 * by grouping the living by settlement (§3.1), and a residency lookup per figure per year would
	 * be a second walk over what this iteration already holds. <b>An absence is a person who lives
	 * nowhere</b> — which today is exactly the beasts, roused out of the wilds against no settlement
	 * (§A6.5) — so anything drawing from sites excludes them by construction rather than by asking
	 * what category they are.
	 */
	record Life(FigureId figure, Identifier race, int birthYear, Optional<SiteId> home) {
		public Life {
			Objects.requireNonNull(figure, "figure");
			Objects.requireNonNull(race, "race");
			Objects.requireNonNull(home, "home");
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
