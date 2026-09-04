package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.territory.Territory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Which civilization holds the ground a region stands on, asked once per region at commit (V5.1b).
 *
 * <p><b>Why this exists at all.</b> A region's settlements are founded by nobody:
 * {@link RegionSites} draws a people and a headcount and stamps neither a maker nor an entity link,
 * and {@code FigureBook#primaryEntity} records the consequence — a region founds nobody into
 * anything. So every person three centuries of pre-history produced belonged to no polity, which is
 * a fact with one visible effect: the member gate (succession §6.2) refuses them for every seat of
 * every entity, and a heir arm that seats nobody is indistinguishable from a world with no heirs.
 * V5.1a gave a child its mother's affiliation; this is what puts an affiliation on the mother.
 *
 * <p><b>Held, not influenced, and the distinction is the one §59.11 already draws.</b> A founding
 * stamps two things: the region its site stands in, which it <em>holds</em>, and the disc it
 * reaches, which it <em>influences</em>. Ownership is the first. Reading the disc instead would
 * hand every village within six regions of a capital to whichever civilization was nearest, which
 * is a conquest system's answer arrived at without a conquest system — and it would make the
 * membership a figure holds a function of a radius nobody chose for that purpose. The honest cost
 * is that a village outside anybody's held ground belongs to nobody, exactly as it does today. That
 * re-arms when a claim can grow: the day territory spreads with a civilization rather than being
 * stamped once at its founding, more sites fall inside one and this same reader answers for them.
 *
 * <p><b>A contested region is an absence and not a winner.</b> {@link Territory#claimants} is
 * explicit that two civilizations may hold one region and that nothing resolves it, so nothing here
 * resolves it either: picking the first would make a person's polity a function of founding order,
 * and picking by distance would be inventing the contest step §S3.4 says the stamp does not have.
 *
 * <p>Deeply immutable and asked on the commit thread, off a {@link Territory} snapshot the caller
 * read there. Nothing here touches a worker, and nothing here writes.
 */
@FunctionalInterface
public interface RegionOwners {
	/**
	 * The civilization holding {@code region}, or nothing — for ground nobody holds, ground more
	 * than one civilization holds, and every region of a world with no civilizations in it.
	 */
	Optional<CivId> owner(RegionPos region);

	/**
	 * Nobody holds anything. What the play path commits against (§S7.3): a region re-entered after
	 * eviction owes years, not a founding, and seeding somebody recruited in year 305 would be the
	 * second writer this task exists to not have.
	 */
	static RegionOwners nobody() {
		return region -> {
			Objects.requireNonNull(region, "region");
			return Optional.empty();
		};
	}

	/**
	 * The holdings {@code territory} records. One call site, and the guard that says so is
	 * {@code TheGroundIsSeededOnlyByTheFoundingTest}.
	 */
	static RegionOwners holding(Territory territory) {
		Objects.requireNonNull(territory, "territory");

		return region -> {
			List<CivId> claimants = territory.claimants(region);
			return claimants.size() == 1 ? Optional.of(claimants.getFirst()) : Optional.empty();
		};
	}
}
