package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The world's link store, read from either end (§5.2). The global tier of {@link Relations}: what a
 * region's {@link RelationBook} becomes when the commit stage installs it.
 *
 * <p><b>It resolves no figures, and that is the design.</b> Nothing here holds a
 * {@link FigureLedger} or consults one, so a link is never refused for naming somebody the world
 * has no record of and is never quietly dropped when it loses one. A link to a stripped figure
 * still answers, and the id on it still resolves — to a {@link Tombstone}, or to a well-formed
 * absence (§S2.3). Validating endpoints here would turn "we no longer remember much about her" into
 * "she was never anybody's mother", which is the one thing the tombstone ledger exists to prevent.
 *
 * <p>Cheap to build: it wraps the already-loaded records. Callers make one per use rather than
 * holding it across ticks. Server thread only.
 */
public final class RelationLedger implements Relations {
	private final RelationLedgerData data;

	public RelationLedger(RelationLedgerData data) {
		this.data = Objects.requireNonNull(data, "data");
	}

	/**
	 * Records that {@code subject}'s {@code kind} is {@code object}, from {@code year}. The live
	 * clock's door: a marriage finalised or a child born during play.
	 *
	 * <p>Idempotent per bond, like every other write in this build (§S3.5). A link that is already
	 * recorded keeps the year it was first recorded under — the earlier fact is the true one, and a
	 * later write claiming a marriage began after it did would rewrite history to match a retry.
	 */
	@Override
	public void relate(FigureId subject, LinkKind kind, FigureId object, int year) {
		install(new Relationship(subject, object, kind, year));
	}

	/**
	 * Retypes a marriage the world remembers into a deceased-spouse link (§3.4), keeping the year it
	 * began. The live clock's door, for a marriage this ledger wrote and a death that happened while
	 * somebody was watching; a region's pass widows inside its own {@link RelationBook} and commits
	 * the converted row, so nothing arrives here needing to be un-married.
	 */
	@Override
	public boolean widow(FigureId one, FigureId other) {
		Optional<Relationship> married = data.get(new Relationship.Bond(one, other, LinkKind.SPOUSE));

		if (married.isEmpty()) {
			return false;
		}

		data.replace(married.get(), married.get().widowed());
		return true;
	}

	/**
	 * Installs a link produced by a generation pass, and answers whether it was new.
	 *
	 * <p>Keyed rather than sequential, so a region generated twice recognises what the first pass
	 * wrote rather than doubling it (§S4.5) — the same property the content ledger gets for free and
	 * the copy log has to work for. The boolean is for the commit report: a re-commit and a world
	 * that made twice as many friends should not read the same.
	 */
	public boolean install(Relationship link) {
		Objects.requireNonNull(link, "link");

		if (data.contains(link.bond())) {
			return false;
		}

		data.put(link);
		return true;
	}

	/**
	 * Every link {@code figure} is party to, from either end — their parents and their children,
	 * their spouse and their friends, in one list. {@link Relationship#kindSeenBy} says which way
	 * each one reads for them.
	 */
	@Override
	public List<Relationship> of(FigureId figure) {
		return data.of(figure);
	}

	/** Every link the world remembers. Whole-store fold: for debug output, never for a query. */
	@Override
	public List<Relationship> all() {
		return data.entries();
	}

	/**
	 * Everyone who is {@code kind} to {@code figure}, as {@code figure} sees it — so
	 * {@code of(mother, CHILD)} is her children and {@code of(child, MOTHER)} is her mother.
	 * {@link LinkKind#CHILD} is a legal argument here and nowhere a link is written.
	 */
	public List<FigureId> of(FigureId figure, LinkKind kind) {
		Objects.requireNonNull(kind, "kind");
		List<FigureId> found = new java.util.ArrayList<>();

		for (Relationship link : data.of(figure)) {
			if (link.kindSeenBy(figure) == kind) {
				found.add(link.other(figure));
			}
		}

		return List.copyOf(found);
	}

	/**
	 * The one figure who is {@code kind} to {@code figure}, for the kinds where more than one would
	 * be a defect — a second mother, a second living spouse.
	 *
	 * @throws IllegalStateException if the world holds more than one, which means something wrote a
	 *     link without checking the gate that was supposed to keep it unique
	 */
	public Optional<FigureId> only(FigureId figure, LinkKind kind) {
		List<FigureId> found = of(figure, kind);

		if (found.size() > 1) {
			throw new IllegalStateException("figure " + figure.display() + " holds " + found.size()
					+ " " + kind.getSerializedName() + " links, which is not a relationship that can be "
					+ "held twice; the write that made the second one skipped its gate");
		}

		return found.isEmpty() ? Optional.empty() : Optional.of(found.getFirst());
	}

	/** Whether {@code figure} is party to any link at all. */
	public boolean isLinked(FigureId figure) {
		return !data.of(figure).isEmpty();
	}

	/** How many links the world remembers. */
	public int size() {
		return data.size();
	}
}
