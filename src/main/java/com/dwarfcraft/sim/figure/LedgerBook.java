package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A {@link FigureBook} over the figure ledger, holding whoever a {@link Membership} names — what the
 * world tier steps (T4.1b).
 *
 * <p><b>The other half of "one machine, two scopes", for people.</b> {@link DraftBook} is the shape a
 * region's scratch buffer holds: drafts, revised in place, that become records only if the commit
 * stage installs them. This is the shape the world holds: records already in the always-resident
 * ledger, revised through {@link FigureLedger#record(Death)}. The universal pass cannot tell them
 * apart, which is what lets one aging stage serve both tiers rather than two that agree by
 * inspection.
 *
 * <h2>The membership is named, never swept</h2>
 *
 * <p><b>{@link #living()} is not the ledger.</b> The ledger holds every committed region figure as
 * well, and a sweep of all of them once a year is the cost §A7 exists to rule out — three centuries
 * of catch-up would pay {@code every figure in the world × years} for a stage whose whole argument is
 * that it is trivial. It would also step people the world tier has no business stepping, which is
 * "frozen when unloaded" broken from the other end: a region's dead would be decided by a pass that
 * never loaded it.
 *
 * <p>Nor could it be filtered down to world-minted figures by inspection. {@link FigureId} is a
 * SHA-256 hash and {@link FigureId#ofWorld} differs from the region derivation only in its preimage,
 * so no bit of an id says which space it came from — by design, and correctly so.
 *
 * <p>So the set is supplied. At the world tier it is the civilizations' rosters, which is a handful
 * of ids on an always-resident record and is the same set §S3.6.1's predicate already reads. The
 * cost of the year is that handful of map probes.
 *
 * <h2>What a stub is, and why one throws here</h2>
 *
 * <p>A membership naming a record that has been stripped to its tombstone (§S8.3) is refused rather
 * than skipped, unless the stub already says they are dead. Stripping is not death, so silently
 * dropping a live stripped figure out of {@link #living()} would be an immortality path opened by a
 * storage decision — exactly the class of quiet failure §A7.2 refuses a sentinel band for. Nothing
 * calls {@link FigureLedger#strip} today, so this is a guard written before the thing it guards.
 */
public final class LedgerBook implements FigureBook {
	/**
	 * Who this book holds. A function rather than a collection, because the world's roster grows
	 * during the pass that reads it — a civilization founded in year 1 and a successor seated in year
	 * 40 are both membership the same book has to see.
	 */
	@FunctionalInterface
	public interface Membership {
		Collection<FigureId> figures();
	}

	private final Membership membership;
	private final FigureLedger ledger;

	public LedgerBook(Membership membership, FigureLedger ledger) {
		this.membership = Objects.requireNonNull(membership, "membership");
		this.ledger = Objects.requireNonNull(ledger, "ledger");
	}

	@Override
	public Collection<FigureId> figures() {
		return List.copyOf(membership.figures());
	}

	@Override
	public Collection<Life> living() {
		List<Life> living = new ArrayList<>();

		for (FigureId figure : membership.figures()) {
			Figure record = full(figure);

			if (record == null || record.isDead()) {
				// An id nothing was ever recorded under is not this book's complaint to make: the
				// membership is a world's own record of who it named, and a name with no record
				// behind it resolves to an absence everywhere else too (§S2.3).
				continue;
			}

			living.add(new Life(record.id(), record.race(), record.birthYear(), record.homeSite()));
		}

		return List.copyOf(living);
	}

	@Override
	public boolean isDead(FigureId figure) {
		return ledger.resolve(figure).map(FigureView::isDead).orElse(false);
	}

	@Override
	public void recordDeath(FigureId figure, int year, Identifier cause) {
		Objects.requireNonNull(figure, "figure");
		Objects.requireNonNull(cause, "cause");

		// The one place a Death is built, which is what makes FigureBook#recordDeath the only writer
		// of a death in the simulation rather than merely the usual one.
		ledger.record(Death.of(figure, year, cause));
	}

	/**
	 * Deeds are not written at this tier, and this is a refusal rather than a drop.
	 *
	 * <p>Unreachable today: the composition stage is the only caller and it returns before touching a
	 * book when the scope has no sites, which the world tier has none of (§S3.5). If that changes, a
	 * deed needs its own door on the ledger in the pattern {@link Death} sets — and what must not
	 * happen in the meantime is a king composing a work that is silently forgotten.
	 */
	@Override
	public void recordDeed(FigureId figure, Identifier deed) {
		throw new IllegalStateException("figure " + figure.display() + " did " + deed + " at the "
				+ "world tier, which has no writer for a deed on a committed record; a deed needs a "
				+ "ledger door of its own, in the pattern the death door sets (T4.1b)");
	}

	/**
	 * What they belong to, off the committed record. Empty for an absence and for a stub, which is
	 * the same answer a record with an empty slot gives — a tombstone carries no affiliation, and
	 * "nothing is known about them" is not a membership (§6.2).
	 */
	@Override
	public Optional<EntityId> primaryEntity(FigureId figure) {
		Objects.requireNonNull(figure, "figure");
		return ledger.full(figure).flatMap(Figure::primaryEntity);
	}

	/** The full record, or null for an absence. Refuses a live stub — see the class note. */
	private Figure full(FigureId figure) {
		return ledger.full(figure).orElseGet(() -> {
			FigureView view = ledger.resolve(figure).orElse(null);

			if (view != null && !view.isDead()) {
				throw new IllegalStateException("figure " + figure.display() + " is on this book's "
						+ "membership, is alive, and has been stripped to a tombstone; the universal "
						+ "pass reads a people and a birth year that a stub does not carry, so "
						+ "skipping them would make them immortal by a storage decision (§S8.3)");
			}

			return null;
		});
	}

	@Override
	public String toString() {
		return "LedgerBook[" + membership.figures().size() + " named]";
	}
}
