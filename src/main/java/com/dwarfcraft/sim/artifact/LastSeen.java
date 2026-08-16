package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimSubject;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.claim.Statement;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.SiteId;

import java.util.Objects;
import java.util.Optional;

/**
 * Where one knower thinks a named object is — <b>composed when somebody asks, and never stored</b>
 * (Artifacts §6.2).
 *
 * <p>Two things answer this question and they are layered rather than parallel. The census is the
 * one snapshot the world wrote at the end of the founding ({@link Census}); a knower's own pool is
 * whatever they have since been told or seen ({@link ClaimTypes#LAST_SEEN_AT}). Composition seeds
 * from the first and refines with the second, so a knower who has heard nothing answers with the
 * world's snapshot and a knower who has heard something later answers with that.
 *
 * <h2>The three passes</h2>
 *
 * <ol>
 * <li><b>Seed from the census.</b> Everyone starts from the same prior, and it is read off the
 * record rather than copied into the pools — the snapshot is stored once, in one place, and a
 * per-knower copy of it would stop moving when it moved (Artifacts §6.1).</li>
 * <li><b>Refine from that knower's rumours.</b> {@link ClaimLedger#hear} has already applied both
 * gates by the time this runs: news that has not come into effect was refused at the door, and a
 * rumour older than what the knower holds never displaced it.</li>
 * <li><b>Refine from their own sightings.</b> Reading a knower's own statement as the first-hand
 * one and {@link HolderId#common()}'s as the hearsay under it, which is the shape the ledger
 * already composes — the knower takes ties, so what they hold themselves outranks what everyone
 * has heard of the same date.</li>
 * </ol>
 *
 * <p><b>Where this reading is thinner than §6.2, and why.</b> The ledger holds one statement per
 * knower per aspect, so a rumour and a sighting held by the <em>same</em> knower are the same slot
 * and the later-recorded one wins their tie. Ranking them properly needs first-handness to be a
 * stored bit, and the substrate deliberately stores no acquisition side to a belief (§S12.1) —
 * which is the same rule that makes {@link #year} the date of the event. Recorded rather than
 * worked around: there is no producer of either channel yet, and inventing a field for a
 * distinction nothing can currently make is the cost §11.2 argues against.
 *
 * <h2>The floor, and the one way out from under it</h2>
 *
 * <p><b>Nobody can be staler than the census</b> (Artifacts §6.3). A claim dated before the
 * snapshot never surfaces — it is not deleted, and it stands again the moment its holder hears
 * something the snapshot has not caught up with. That is a property of this walk rather than of a
 * pass over the pools: the world never forgets where something was at the end of history, and
 * nothing has to visit a knower to make that true.
 *
 * <p>A <b>retraction</b> composes to nothing at all, which is how belief goes from wrong to
 * <em>unknown</em> rather than merely to something else (Artifacts §6.4) — and it is how the world
 * learns an object is gone, since destruction files one into the local pool and travels like any
 * other news (§7.3). It only reaches that far if it is dated at or after the snapshot: withdrawing
 * something the world knew later is a knower saying they have stopped answering, and withdrawing
 * something older is shadowed by the floor exactly as a stale claim is.
 *
 * <p>An object the census never entered has no floor, which is the case §6.1 keeps distinct from a
 * floor saying nowhere: absence composes, so a knower with a rumour answers with it and a knower
 * with none says nothing at all.
 *
 * <p><b>It has no codec, and that is the enforcement.</b> Composed answers are never stored
 * (Artifacts §11), and a type that cannot be serialized cannot be stored by an accident.
 *
 * @param site where the knower thinks it was, as a reference like every other — the site may no
 *     longer resolve, and a belief about a place that has since been destroyed is an ordinary
 *     belief rather than a broken one
 * @param year <b>the year of the event believed in, not the year the knower learned of it</b>
 *     (Artifacts §6.5). <em>Last seen at the fortress in year 112</em> refers to when it was there,
 *     whoever is saying it and however long the news took to reach them
 */
public record LastSeen(SiteId site, int year) {
	public LastSeen {
		Objects.requireNonNull(site, "site");
	}

	/**
	 * The subject "where is this object", which every rumour about its whereabouts is filed against.
	 * One place rather than each caller pairing the aspect with an id, for the reason
	 * {@link com.dwarfcraft.sim.work.Authorship#of} is one place: a claim filed against a different
	 * subject is one no ask would ever read.
	 *
	 * <p>Against the artifact and never against the work it carries. Two objects can hold copies of
	 * one text and be in two different places, so a belief filed on the text would be a belief about
	 * whichever of them the reader happened to mean.
	 */
	public static ClaimSubject<SiteId> of(ArtifactId artifact) {
		Objects.requireNonNull(artifact, "artifact");
		return ClaimTypes.LAST_SEEN_AT.about(artifact);
	}

	/**
	 * What {@code knower} would say about where {@code record}'s object is, or nothing at all.
	 *
	 * <p>The same walk answers <em>what does this civilization believe</em> and <em>what does this
	 * person believe</em>: a pool is named by its {@link HolderId} and this does not ask which kind
	 * it is (Artifacts §6.2).
	 *
	 * <p>A well-formed absence means the knower says nothing — the object was never censused and
	 * they have heard nothing, or the freshest thing they hold is a withdrawal. Never an error, and
	 * never written back.
	 */
	public static Optional<LastSeen> composed(ArtifactRecord record, HolderId knower,
			ClaimLedger pools) {
		Objects.requireNonNull(record, "record");
		Objects.requireNonNull(knower, "knower");
		Objects.requireNonNull(pools, "pools");

		Optional<LastSeen> floor = record.census().map(LastSeen::seed);
		Optional<Statement> said = pools.standing(knower, of(record.id()));

		if (said.isEmpty()) {
			return floor;
		}

		// The tie goes to the knower for the reason the ledger gives it to them over the prior: the
		// census is a floor and not an authority, and hearing something the year the world wrote it
		// down is not being overruled.
		if (floor.isPresent() && said.get().asOf() < floor.get().year()) {
			return floor;
		}

		return said.get() instanceof Claim<?> claim && claim.asserted() instanceof SiteId site
				? Optional.of(new LastSeen(site, claim.asOf()))
				: Optional.empty();
	}

	/**
	 * The snapshot as an answer. A conversion rather than the census being this type: one is a
	 * stored field on a record and the other is assembled per ask, and the day they share a type is
	 * the day something persists a composed answer without noticing (Artifacts §11).
	 */
	private static LastSeen seed(Census snapshot) {
		return new LastSeen(snapshot.site(), snapshot.year());
	}

	@Override
	public String toString() {
		return "last seen at " + site.display() + " in year " + year;
	}
}
