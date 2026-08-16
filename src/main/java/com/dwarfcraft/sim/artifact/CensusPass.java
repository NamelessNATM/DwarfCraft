package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.SiteId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The census: one walk over every record at the instant the founding ends, stamping what the world
 * writes down about where each named object is (Artifacts §6.1). <b>It runs once and never again.</b>
 *
 * <p>Everything about this class follows from that one sentence. It has one caller, the moment the
 * founding hands off to play; {@link ArtifactRecord#censused} refuses a second write; and no live
 * writer of any kind exists, because the snapshot degrading as the world moves on underneath it
 * <em>is</em> the system. A pass that ran again — on load, on a region commit, on a realisation —
 * would move the floor under every knower at once and delete the whole distance between the world
 * and what is known of it (Artifacts §6.3).
 *
 * <h2>It is a query over the log, not a copy of the slot</h2>
 *
 * <p>The obvious implementation copies {@link ArtifactRecord#where} across, and §6.1 says plainly
 * that it is wrong: an object being <em>carried</em> at that instant would record as being nowhere,
 * and stay permanently unfindable by anybody, since no rumour can make a belief staler than the
 * prior and there would be nothing under it to be more current than. <b>This is the one place the
 * source design is knowingly not followed</b>, and the fix is the one §6.1 names — the last
 * <em>site</em> the object was known to be at, read off its provenance trail.
 *
 * <p>So the rule is uniform across all three states of the slot: <b>the most recent event that
 * named a site, and the year of that event.</b> For a thing still lying at a site that is the year
 * it arrived, or its creation year if nothing ever moved it. For a thing in somebody's hands it is
 * the year it left the last place it was seen — which is a year in which it was there, because the
 * census has no sub-year resolution and the row's year is the year of both halves of the move
 * (Artifacts §11). For a thing that is lost it is wherever it last lay.
 *
 * <p><b>An object no site has ever been named for — not by a move, not by the slot, not by the act
 * that made it — gets no entry at all.</b> A record saying nothing is
 * exactly the permanently-unfindable state the fix above exists to prevent, and it would be worse
 * than silence: silence composes — a knower who saw the thing has a belief with nothing under it to
 * contradict — and a snapshot naming nowhere is a floor that says the world knows where it is and
 * the answer is no place.
 *
 * <p><b>The year is the date of the event, never the date of the writing</b> (Artifacts §6.5). The
 * whole census is written at one instant, so a snapshot stamped with the founding's last year would
 * say the world saw every object on the same day, and a rumour dated earlier could never improve on
 * it. What is stored is <em>it was last at the fortress in year 112</em>, and 112 is when it was
 * there.
 */
public final class CensusPass {
	private CensusPass() {
	}

	/**
	 * Writes the world's one opinion about where each of its named objects is, and reports what it
	 * wrote. Server thread only, at the end of the founding, once.
	 *
	 * <p><b>A record that already carries a snapshot is left alone and counted.</b> That is not a
	 * second census and it is not a repair: it is the re-commit case every install in this project
	 * has: a founding started from the console can be interrupted between this and the world's age
	 * being written, and the next start founds the same world again over the top of itself. The
	 * founding is a pure function of the seed and the dials, so the snapshot it would write the
	 * second time is the one that is already there — and re-stamping it would throw rather than
	 * agree, since {@link ArtifactRecord#censused} has no idea a whole founding was replayed.
	 */
	public static Report take(ArtifactLedger ledger) {
		Objects.requireNonNull(ledger, "ledger");

		int stamped = 0;
		int unlocated = 0;
		int alreadyTaken = 0;

		for (ArtifactRecord record : ledger.entries()) {
			if (record.census().isPresent()) {
				alreadyTaken++;
				continue;
			}

			Optional<Census> snapshot = lastKnown(record, ledger.historyOf(record.id()));

			if (snapshot.isEmpty()) {
				unlocated++;
				continue;
			}

			ledger.stamp(record, snapshot.get());
			stamped++;
		}

		return new Report(stamped, unlocated, alreadyTaken);
	}

	/**
	 * The last site {@code record} was known to be at, and the year it was there — or nothing, for an
	 * object no event has ever placed anywhere.
	 *
	 * <p>Walked backwards, and the destination of a row is asked before its origin: a move between
	 * two sites names both, and the one the object arrived at is the more current of the two.
	 *
	 * <p><b>An object nothing ever moved falls back to the act that made it</b> (Artifacts §3.1),
	 * which is where the fix above does most of its work. A thing still lying where it was made
	 * takes its own site and the year it was made; a thing <em>still in its author's hands</em> —
	 * the ordinary case for a village with nowhere to shelve a book, and a record no displacement
	 * row will ever mention if its holder outlived the founding — takes the place it was made in,
	 * because that is the last place the world saw it. Copying the slot instead would write those
	 * off as nowhere, permanently, which is precisely what §6.1 refuses.
	 *
	 * <p>A record with no creation event gets no entry, and that costs nothing: those are saves
	 * written before creation events existed, and a world old enough to be one was founded long
	 * before this pass could have run over it. Inventing a year for one would date a belief to a
	 * day the world never had.
	 */
	private static Optional<Census> lastKnown(ArtifactRecord record, List<Displacement> history) {
		for (int row = history.size() - 1; row >= 0; row--) {
			Displacement move = history.get(row);

			if (move.to() instanceof Whereabouts.AtSite arrived) {
				return Optional.of(new Census(arrived.site(), move.year()));
			}

			if (move.from() instanceof Whereabouts.AtSite left) {
				return Optional.of(new Census(left.site(), move.year()));
			}
		}

		Optional<SiteId> site = record.where() instanceof Whereabouts.AtSite standing
				? Optional.of(standing.site())
				: record.creation().flatMap(Creation::at);

		return record.creation().flatMap(made -> site.map(place -> new Census(place, made.year())));
	}

	/**
	 * What one census wrote. Counts, not records: the records are on the ledger.
	 *
	 * <p>{@code unlocated} is the number worth watching. It is objects the world named and never put
	 * anywhere, so nobody can ever be told where one is — legitimate for a thing carried by somebody
	 * who lived at no site at all, and a defect in a placement writer at any scale above that.
	 */
	public record Report(int stamped, int unlocated, int alreadyTaken) {
		/** Every record the pass looked at. */
		public int objects() {
			return stamped + unlocated + alreadyTaken;
		}

		@Override
		public String toString() {
			return "Census[" + stamped + " of " + objects() + " named objects last known at a site, "
					+ unlocated + " never at one, " + alreadyTaken + " already written down]";
		}
	}
}
