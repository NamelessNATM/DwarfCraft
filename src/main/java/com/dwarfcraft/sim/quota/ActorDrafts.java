package com.dwarfcraft.sim.quota;

import com.dwarfcraft.sim.actor.ActorCategory;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.util.RandomSource;

import net.minecraft.resources.Identifier;

import java.util.Optional;

/**
 * Who a quota actor turns out to be: their id, name, race, profession and birth year.
 *
 * <p>Separate from {@link LedgerActorMint} because the answer comes from the tier being minted
 * into. An id is allocated against a region (§S2.1), a name is drawn from the world's languages
 * (§S10), and a race is one the site actually holds — none of which the quota system knows or
 * should decide. What the quota system knows is that somebody is needed.
 *
 * <p>Returning an absence means this site cannot supply that person — most often because its
 * statistical pool is empty. Answering with a draft the site cannot pay for would push the failure
 * into the mint, where it becomes a thrown debit rather than an unfilled floor.
 *
 * <p>Nothing implements this yet. The draft that comes back has to be as ordinary as any other
 * person's, and a plausible birth year, name and race for someone the world has just decided exists
 * is its own piece of work — §A6.3 says only where they are placed is arbitrary, not who they are.
 */
@FunctionalInterface
public interface ActorDrafts {
	/**
	 * A person to be recruited as {@code category} at {@code site} in {@code year}, or an absence if
	 * this site cannot supply one.
	 *
	 * <p>{@code year} is the pass's (§A2) and is what the draft's birth year must be derived
	 * against: an actor recruited in year 40 is somebody who was alive in year 40, whatever the
	 * world's clock says elsewhere.
	 */
	Optional<FigureDraft> draft(ActorCategory category, SiteId site, int year, RandomSource random);

	/** A source that never has anybody — what a world with no naming or population wired answers. */
	static ActorDrafts none() {
		return (category, site, year, random) -> Optional.empty();
	}

	/**
	 * The profession somebody who took none is recorded with, until the world explains them (§A6.3).
	 *
	 * <p>Two kinds of person carry it: a quota actor, who filled a floor rather than a workstation,
	 * and a newborn, who has not done anything yet (§5). One marker rather than two, because it says
	 * the same thing about both — nobody claimed a role — and a second identifier meaning the same
	 * absence is a second thing every reader of a profession has to know about.
	 *
	 * <p><b>Not a way of saying "child".</b> Childhood is an age against
	 * {@link com.dwarfcraft.sim.race.Race#adultAge}, which is what the marriage gate reads; a
	 * profession that also answered it would be a second answer that can disagree with the first.
	 */
	Identifier UNEXPLAINED = com.dwarfcraft.DwarfCraft.id("unexplained");
}
