package com.dwarfcraft.sim.quota;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorCategory;
import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * Recruits through the second door and into the ledger: the global-scope {@link ActorMint}.
 *
 * <p>Three things happen per actor, and all three are required for the floor to stay filled:
 * a draft is built, {@link QuotaMint} records it and debits the site (§S3.4), and the roster is
 * told what the new person is (§A3). Skipping the last would mint an actor who is on no list next
 * year — the region would be short again, top up again, and grow a population of people the world
 * has no idea are its monsters.
 *
 * <p><b>Who they turn out to be is {@link ActorDrafts}' problem.</b> A name, a race and an id come
 * from the tier doing the minting — naming needs the world's languages, and ids are allocated
 * against a region — none of which this class should decide. It owns the transaction, not the
 * person.
 */
public final class LedgerActorMint implements ActorMint {
	private final QuotaMint mint;
	private final ActorRosterData roster;
	private final ActorDrafts drafts;

	public LedgerActorMint(QuotaMint mint, ActorRosterData roster, ActorDrafts drafts) {
		this.mint = Objects.requireNonNull(mint, "mint");
		this.roster = Objects.requireNonNull(roster, "roster");
		this.drafts = Objects.requireNonNull(drafts, "drafts");
	}

	@Override
	public Optional<FigureId> recruit(ActorCategory category, SiteId site, int year,
			RandomSource random) {
		Optional<FigureDraft> draft = drafts.draft(category, site, year, random);

		if (draft.isEmpty()) {
			// Nobody at this site to be the person: an exhausted pool, or a race that has died out
			// there. An ordinary outcome (§A6), and the stage moves on.
			return Optional.empty();
		}

		// Where the body came from, which is the only thing the category decides here (§A6.5): a
		// beast is roused out of the wilds and costs nobody, everyone else leaves the site that
		// supplied them. The region-scope twin makes the same one branch, in the same place.
		Figure actor = category.equals(ActorCategories.BEAST)
				? mint.rousedFromTheWilds(draft.get())
				: mint.toppedUp(site, draft.get());

		roster.assign(actor.id(), category, year);
		return Optional.of(actor.id());
	}
}
