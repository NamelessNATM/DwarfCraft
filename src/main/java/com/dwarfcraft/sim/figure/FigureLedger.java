package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.birth.Birth;
import com.dwarfcraft.sim.history.CivFounded;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.profession.ProfessionTaken;
import com.dwarfcraft.sim.quota.QuotaTopUp;
import com.dwarfcraft.sim.region.RegionStorage;
import com.dwarfcraft.sim.vacancy.Promotion;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * The global figure registry: the only way to turn a {@link FigureId} into what is known about it.
 *
 * <p><b>The resolve contract (§S2.3).</b> {@link #resolve} returns a full {@link Figure}, a
 * {@link Tombstone}, or a well-formed absence. It never returns null, never fails, and never
 * triggers a region load. Two things make the last part structural rather than a promise: both
 * ledgers are always resident (§S6.2), and {@link #resolve} does not read {@link #regions} — the
 * field exists for {@link #mint}, which genuinely must reach region storage.
 *
 * <p>Two files, one lookup: full records live in {@link FigureLedgerData} and stubs in the
 * append-only {@link TombstoneLedgerData}. Callers never learn which file answered — that is the
 * whole point of {@link FigureView}.
 *
 * <p>The consequence is that references are never repaired. There is no load-time sweep and no
 * dangling-reference class of bug, because a reference that has lost its record resolves to an
 * absence rather than to an error path.
 */
public final class FigureLedger {
	private final FigureLedgerData data;
	private final TombstoneLedgerData tombstones;

	/** Reachable from {@link #mint} only. A read path that touched this would be the §S2.3 bug. */
	private final RegionStorage regions;

	public FigureLedger(FigureLedgerData data, TombstoneLedgerData tombstones, RegionStorage regions) {
		this.data = Objects.requireNonNull(data, "data");
		this.tombstones = Objects.requireNonNull(tombstones, "tombstones");
		this.regions = Objects.requireNonNull(regions, "regions");
	}

	/**
	 * What is known about {@code id}: its full record, its stub, or nothing at all. Callers branch
	 * on how much they got, never on whether the call worked — it always works.
	 *
	 * <p>A null id is a caller bug rather than an absence, and is rejected: every other input,
	 * including an id no world ever minted, answers without throwing.
	 */
	public Optional<FigureView> resolve(FigureId id) {
		Optional<Figure> record = data.find(id);
		return record.isPresent()
				? Optional.of(record.get())
				: tombstones.find(id).map(stub -> stub);
	}

	/** Whether anything is recorded under {@code id}, in either shape. Also never loads a region. */
	public boolean isRecorded(FigureId id) {
		return data.contains(id) || tombstones.contains(id);
	}

	/** Everyone the world remembers, in either shape. */
	public int size() {
		return data.size() + tombstones.size();
	}

	/**
	 * Turns a claim into a record and debits the statistical population of its origin site in the
	 * same call (§S3.4) — the person leaves the headcount exactly as they acquire an identity.
	 *
	 * <p><b>This is the only way to obtain a {@link Figure}.</b> There is no path through this
	 * method that records without debiting, and no path outside it that produces a figure at all:
	 * the class has no accessible constructor, so a caller cannot express the mistake of minting
	 * without paying for it.
	 *
	 * <p><b>And there is only one way to reach this method.</b> {@link ProfessionTaken} cannot be
	 * built outside {@link com.dwarfcraft.sim.profession}, so the argument is a capability rather
	 * than a parameter: taking a profession is the single trigger (§S3.2), and code that is not the
	 * trigger cannot call the mint even by accident. Encounter, trade, combat and proximity fail to
	 * compile here, which is a stronger guarantee than failing review.
	 *
	 * <p>Idempotent per person (§S3.5): minting an id the ledger already holds returns the existing
	 * record and debits nothing. Nothing demotes, so a figure is never removed by this class.
	 */
	public Figure mint(ProfessionTaken claim) {
		Objects.requireNonNull(claim, "claim");
		return record(Optional.of(claim.origin()), claim.draft());
	}

	/**
	 * What every door does once it is through: debit, record, hand back. Private, so the only way to
	 * reach it remains a token one of the trigger packages built.
	 *
	 * <p><b>An absent origin debits nothing, and two kinds of person have one.</b> The rule §S3.4
	 * states is that a person and the headcount they leave arrive together — a beast leaves none
	 * because it came out of the wilds, which is not a place this world counts (§A6.5), and a child
	 * leaves none because it was never in a headcount at all (§7.1). The absence is not expressible
	 * by a caller of {@link #mint(ProfessionTaken)}; on the quota door only
	 * {@link QuotaTopUp#outOfTheWilds} produces one, and on the birth door it is the only shape
	 * there is. So "records without debiting" remains a capability two named packages hold rather
	 * than a branch anybody can reach.
	 */
	private Figure record(Optional<SiteId> origin, FigureDraft draft) {
		Optional<Figure> existing = data.find(draft.id());

		if (existing.isPresent()) {
			return existing.get();
		}

		if (tombstones.contains(draft.id())) {
			// Already remembered, already debited. Re-minting would double-count the transfer and
			// un-strip a record nothing points at any more, and there is nothing to hand back: what
			// the ledger holds for this id is a stub. §S3.5 makes minting one-shot per person, so
			// arriving here means a caller lost the flag that enforces it — a defect, said loudly
			// rather than papered over with a record the ledger does not have.
			throw new IllegalStateException("figure " + draft.id().display()
					+ " was already minted and later stripped; re-minting would debit them twice");
		}

		origin.ifPresent(site -> regions.debitPopulation(site, draft.race()));
		Figure figure = Figure.mint(draft);
		data.put(figure);
		return figure;
	}

	/**
	 * The second door (§A6.4): an actor the world was short of, placed at a site that pays for them.
	 *
	 * <p>Everything {@link #mint(ProfessionTaken)} guarantees is guaranteed here too, by being the
	 * same code — the debit, the idempotence, the refusal to re-mint someone already stripped. What
	 * differs is only which fact justified the person: a role they took, or a floor the region fell
	 * below. Both are named types that only their own package can build, so the set of ways the
	 * world produces people is still small, enumerated and enforced by the compiler rather than by
	 * discipline.
	 *
	 * <p>Two doors and not one because the alternative was worse. Routing a quota actor through
	 * profession-taking would have written down a claim nobody made, and a ledger that records
	 * something untrue to satisfy a structural rule has broken the thing the rule was protecting.
	 *
	 * <p><b>And this is the door a beast comes through (§A6.5),</b> which is why the site is an
	 * {@link Optional} here and not on the other one. A hero is a villager the region decided was
	 * one and their village pays for them; a beast was never anybody's neighbour, so nowhere does.
	 */
	public Figure mint(QuotaTopUp topUp) {
		Objects.requireNonNull(topUp, "topUp");
		return record(topUp.site(), topUp.draft());
	}

	/**
	 * The third door (§7.1): a child was born to two people who were already here.
	 *
	 * <p>The same code again, and the same guarantees — the idempotence, the refusal to re-mint
	 * someone already stripped. What differs is who pays, and for a birth the answer is nobody: the
	 * statistical pool is the anonymous residents a name can be drawn <em>from</em>, and a child was
	 * never one of them, so a birth that debited a settlement would delete a stranger from it every
	 * time a couple had a child. There is no site argument here at all, which is what makes that
	 * unexpressible rather than merely undone.
	 *
	 * <p>Three doors and not two for the reason there were two and not one (§A6.4): routing a birth
	 * through profession-taking would record a claim a newborn did not make, and routing it through
	 * the quota would record a floor nothing fell below.
	 */
	public Figure mint(Birth birth) {
		Objects.requireNonNull(birth, "birth");
		return record(Optional.empty(), birth.draft());
	}

	/**
	 * The fourth door (§S3.3.1): a civilization was founded and it is never headless.
	 *
	 * <p>The same code and the same guarantees again, and since F2.9 the same payer as well. A
	 * founding secures its site and seeds its headcount before it names anybody (D1, §59.5), so the
	 * officeholder and the nine founders beside him are withdrawals from a pool that exists — see
	 * {@link CivFounded}, whose site is required rather than optional. What used to be here was the
	 * argument that nobody could pay because no site existed in year 1; D1 moved the site above the
	 * civilization and that argument went with it.
	 *
	 * <p>Idempotent per person like the others, which is what lets a founding that was interrupted and
	 * restarted mint the same rulers over the top of themselves — the ids are derived from the world
	 * seed and the civilization ordinal, so the second founding produces the same people.
	 */
	public Figure mint(CivFounded founding) {
		Objects.requireNonNull(founding, "founding");
		return record(Optional.of(founding.origin()), founding.draft());
	}

	/**
	 * The fifth door (§59.6, D4): a seat fell empty, nobody already named could take it, and one of
	 * the settlement's anonymous residents was given a name.
	 *
	 * <p>The same code and the same guarantees again, and the same payer as the fourth: a promotion
	 * <em>is</em> a withdrawal, which is the whole of what D4 buys. The site is required rather than
	 * optional for that reason — a promoted stranger comes out of a headcount by construction, and
	 * there is no promotion that costs nobody the way a beast does.
	 *
	 * <p><b>This is the door that keeps the world supplied with strangers.</b> A founding cohort
	 * injects ten unrelated people once; this one keeps doing it for as long as a settlement has
	 * anonymous residents left, which is what stops the marriage pool closing over the founding
	 * families by generation 3 (D4, D5).
	 *
	 * <p>Idempotent per person like the others. {@link Promotion} cannot be built outside
	 * {@link com.dwarfcraft.sim.vacancy}, so the set of ways the world produces people is still small,
	 * enumerated and enforced by the compiler rather than by discipline.
	 */
	public Figure mint(Promotion promotion) {
		Objects.requireNonNull(promotion, "promotion");
		return record(Optional.of(promotion.origin()), promotion.draft());
	}

	/**
	 * The sixth door, and the first that revises rather than creates (T4.1b): somebody the world
	 * already has a record of has died.
	 *
	 * <p><b>Why a door at all.</b> A region's people die as drafts and are installed already dead, so
	 * every death the ledger had ever seen arrived through a mint. A world-tier figure never passes
	 * through a draft, which is why nothing in this tree could kill a founding ruler: there was no
	 * write path onto a record that already existed. {@link Death} cannot be built outside this
	 * package, so the set of ways the world buries somebody stays as small and as compiler-enforced
	 * as the set of ways it produces them.
	 *
	 * <h2>Idempotence, which this door has to answer explicitly</h2>
	 *
	 * <p>The mint doors are idempotent because a person is minted once and re-minting hands back what
	 * is already there. That answer does not carry over unchanged, because {@link DraftBook}'s is the
	 * opposite: dying twice throws, on the grounds that a pass stepping someone it has already buried
	 * is a defect in the loop. Both are right about their own tier and this door needs its own
	 * ruling, because an interrupted founding re-mints its rulers over themselves and a re-run year
	 * is a legitimate way to arrive at the same death twice.
	 *
	 * <p><b>So: the same death is free, a different one throws.</b> Recording a death that agrees
	 * with the one already on the record — same year, same cause — returns the record untouched. That
	 * is safe rather than lenient, because the year is derived from the figure's identity and the
	 * cause from the branch that derived it (§A7.2), so a re-run genuinely cannot produce a different
	 * answer; agreement is evidence the same computation ran twice, which is what a re-run is. Two
	 * different deaths for one person is the defect {@link DraftBook} refuses, and it is refused here
	 * too.
	 *
	 * <h2>It hands nothing back, and that is the chokepoint holding</h2>
	 *
	 * <p>{@link Figure} has no accessible constructor and the five mint doors are the only public
	 * methods that produce one, which is what makes "there is no path that records without debiting"
	 * a compiler-enforced statement rather than a reviewed one. A revision that returned the revised
	 * record would be a sixth way to obtain a {@link Figure} and would quietly widen that. Callers
	 * that want to see the result resolve the id, like everybody else.
	 *
	 * @throws IllegalArgumentException if the world has no full record under this id, or if it holds
	 *         a different death for them
	 */
	public void record(Death death) {
		Objects.requireNonNull(death, "death");
		FigureId id = death.figure();
		Optional<Figure> existing = data.find(id);

		if (existing.isEmpty()) {
			// Including the stripped case, deliberately. A stub carries a death year and nothing to
			// revise, so a caller that reached here for one is a pass stepping somebody the world has
			// already reduced to a reference — said loudly rather than absorbed, for the reason
			// re-minting a stripped id is.
			throw new IllegalArgumentException("figure " + id.display() + " died in " + death.year()
					+ " but the ledger holds no full record for them; a pass buries who the world "
					+ "has written down (§A1)");
		}

		Figure record = existing.get();

		if (record.isDead()) {
			boolean sameDeath = record.deathYear().getAsInt() == death.year()
					&& record.deathCause().filter(death.cause()::equals).isPresent();

			if (!sameDeath) {
				throw new IllegalStateException("figure " + id.display() + " died in "
						+ record.deathYear().getAsInt() + " of "
						+ record.deathCause().map(Identifier::toString).orElse("nothing recorded")
						+ ", and something is now recording a death in " + death.year() + " of "
						+ death.cause() + "; two deaths for one person is a pass stepping somebody it "
						+ "has already buried");
			}

			return;
		}

		data.put(record.died(death.year(), death.cause()));
	}

	/**
	 * The full record under {@code id}, for readers inside this package that need what a stub does
	 * not carry.
	 *
	 * <p>In-package and package-private on purpose: {@link FigureView} is what every caller outside
	 * writes against, and reaching a full-record field by downcast is the bug that split exists to
	 * delete. {@link LedgerBook} needs the race and the birth year the universal pass reads, which a
	 * tombstone does not have, so it asks for the shape it needs rather than testing for it.
	 */
	Optional<Figure> full(FigureId id) {
		return data.find(id);
	}

	/**
	 * Replaces a full record with its stub (§S8.3). Nothing in this build calls it: §S8.4 fixes the
	 * eventual trigger as incoming references reaching zero, never age, and until that counter
	 * exists there is no safe moment to strip. Present because callers already handle both shapes,
	 * which is what makes adding the trigger later a no-migration change (§S8.5).
	 *
	 * <p>Returns the stub, or an absence if there was no full record to strip.
	 */
	public Optional<Tombstone> strip(FigureId id, Optional<Tombstone.DeathPlace> deathLocation) {
		Objects.requireNonNull(deathLocation, "deathLocation");

		Optional<Figure> figure = data.find(id);

		if (figure.isEmpty()) {
			return Optional.empty();
		}

		// Append first: the stub is in the append-only ledger before the full record leaves this
		// one, so a crash between the two costs detail, never the reference.
		Tombstone stub = Tombstone.of(figure.get(), deathLocation);
		tombstones.append(stub);
		data.remove(id);
		return Optional.of(stub);
	}
}
