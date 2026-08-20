package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

/**
 * F2.5's history guard: <b>clearing a flag archives it</b> (§59.13).
 *
 * <p>DF loses a seat with two writes — {@code former |= (flags & mask); flags &= ~mask} — and
 * touches neither the link's target nor either vector. The seat is recoverable from the archive
 * word forever, and the entry adopts that across the whole link layer rather than only for the
 * capital bit: a lapsed claim is a link with archived flags, never an absent link.
 *
 * <p><b>Written as a round-trip rather than as an absence, for the reason the test bill gives:</b>
 * "nothing deletes links" is trivially green on a tree where nothing clears flags either. So every
 * assertion here clears something first and then reads it back out of the archive.
 */
class NoFlagIsDroppedWithoutBeingArchivedTest {
	private static final RegionId REGION = RegionId.of(0xA4C_417EL, -3, 2);

	private static final SiteId HOLD = SiteId.of(REGION, 0);

	private static final CivId CIV = CivId.of(0xA4C_417EL, 0);

	@Test
	void aClearedFlagIsReadableFromTheArchive() {
		SiteLinks links = new SiteLinks();
		links.stamp(CIV, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE, SiteLinkFlag.CAPITAL);

		EntitySiteLink lapsed = links.clear(CIV, HOLD, SiteLinkFlag.CAPITAL);

		assertFalse(lapsed.carries(SiteLinkFlag.CAPITAL), "the seat was not lost");
		assertTrue(lapsed.everCarried(SiteLinkFlag.CAPITAL),
				"the seat was dropped rather than archived, so this was once the capital is now "
						+ "unanswerable — which is the history layer, not a nicety (§59.13)");
		assertEquals(Set.of(SiteLinkFlag.CAPITAL), lapsed.archived());
	}

	/**
	 * The link itself survives, in both indexes, with its target untouched. Worldgen destruction is
	 * exactly this shape: the capital bit alone, {@code residence} left set, so a ruined site still
	 * has an owner and the ownership predicate still resolves.
	 */
	@Test
	void aRuinStillHasAnOwner() {
		SiteLinks links = new SiteLinks();
		links.stamp(CIV, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE, SiteLinkFlag.CAPITAL);
		links.clear(CIV, HOLD, SiteLinkFlag.CAPITAL);

		assertEquals(1, links.size(), "clearing a flag removed the link");
		assertEquals(1, links.of(CIV).size(), "the entity's index dropped a lapsed link");
		assertEquals(1, links.at(HOLD).size(), "the site's index dropped a lapsed link");
		assertEquals(List.of(CIV), links.holders(HOLD),
				"losing the seat lost the site as well; only the capital bit was cleared");
	}

	/** A flag that was never set is not archived: it was never true, and a history is not invented. */
	@Test
	void clearingAFlagThatWasNeverSetArchivesNothing() {
		SiteLinks links = new SiteLinks();
		links.stamp(CIV, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);

		EntitySiteLink untouched = links.clear(CIV, HOLD, SiteLinkFlag.CAPITAL);

		assertEquals(Set.of(), untouched.archived(),
				"a seat this civilization never held is recorded as one it lost");
		assertFalse(untouched.everCarried(SiteLinkFlag.CAPITAL));
	}

	/**
	 * Held again after lapsing is both, and that is the point of two words rather than one: <em>does
	 * it hold this now</em> and <em>has it ever</em> are different questions over the same link.
	 */
	@Test
	void aReclaimedFlagIsCurrentAndFormer() {
		SiteLinks links = new SiteLinks();
		links.stamp(CIV, HOLD, SiteLinkType.ALL, SiteLinkFlag.CAPITAL);
		links.clear(CIV, HOLD, SiteLinkFlag.CAPITAL);

		EntitySiteLink reclaimed = links.stamp(CIV, HOLD, SiteLinkType.ALL, SiteLinkFlag.CAPITAL);

		assertTrue(reclaimed.carries(SiteLinkFlag.CAPITAL));
		assertTrue(reclaimed.archived().contains(SiteLinkFlag.CAPITAL),
				"regaining a seat erased the record of having lost it");
	}

	/** Clearing off a pair with no link is a caller that lost track of what it was holding. */
	@Test
	void clearingAnAbsentLinkIsRefused() {
		SiteLinks links = new SiteLinks();

		assertThrows(IllegalArgumentException.class,
				() -> links.clear(CIV, HOLD, SiteLinkFlag.CAPITAL),
				"a no-op answered a clear that archived nothing and reported success");
	}

	/** The archive is persisted, or the history it holds lasts until the next save. */
	@Test
	void theArchiveSurvivesASave() {
		SiteLinks links = new SiteLinks();
		links.stamp(CIV, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE, SiteLinkFlag.CAPITAL);
		EntitySiteLink lapsed = links.clear(CIV, HOLD, SiteLinkFlag.CAPITAL);

		String written = EntitySiteLink.CODEC.encodeStart(JsonOps.INSTANCE, lapsed)
				.getOrThrow()
				.toString();

		EntitySiteLink read = EntitySiteLink.CODEC
				.parse(JsonOps.INSTANCE, JsonParser.parseString(written))
				.getOrThrow();

		assertEquals(lapsed, read, "a link does not survive a save intact");
		assertTrue(read.everCarried(SiteLinkFlag.CAPITAL), "the archive word did not persist");
	}
}
