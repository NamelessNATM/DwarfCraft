package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * F2.5's founding invariant: <b>a year-1 founding leaves exactly two link objects, whether or not
 * the founder's template carries the land-holder flag</b> (§59.9).
 *
 * <p>DF's year-1 path makes three calls into one writer:
 *
 * <ol>
 * <li>the new site government's link, unconditionally, {@code residence} on type {@code All};</li>
 * <li>the civilization's link, {@code land_for_holding} [{@code + central_holding_land}], gated on
 * the template's land-holder flag and on the depth pair;</li>
 * <li>the capital stamp on the civilization's link — <b>a get, not a create</b>.</li>
 * </ol>
 *
 * <p>Where the gate is open, call 3 finds the link call 2 made and ORs the seat into it. Where it is
 * shut, call 2 never happens and call 3 is the one that creates the civilization's link.
 * <b>Three links means the capital stamp appended instead of looking up; one means the government's
 * link is missing.</b> Both are silent — every read still returns something plausible — which is
 * why the count is the assertion.
 *
 * <p><b>Written against the writer, and it stays there now that the door exists.</b> This
 * transcribes the call sequence itself, with a second entity standing where the government goes, so
 * it fails on a change to {@link SiteLinks} rather than on a change to the founding. The same
 * invariant is asserted at the real door in
 * {@code TheYearOnePassSecuresASiteFirstTest.aFoundingWritesExactlyTwoLinksPerSite}, which is what
 * notices if the door stops making these three calls; this is what notices if the third call stops
 * being a get.
 */
class AYear1FoundingWritesTwoLinksTest {
	private static final RegionId REGION = RegionId.of(0xF0D_1E71L, 0, 0);

	private static final SiteId HOLD = SiteId.of(REGION, 0);

	private static final CivId CIV = CivId.of(0xF0D_1E71L, 0);

	/**
	 * The site's government. A separate historical entity derived from the civilization, and the
	 * owner of link 1 — which is why {@link EntitySiteLink#entity()} is typed on {@link EntityId}
	 * and not on a civilization. Standing in as a second civ id until the government mint exists.
	 */
	private static final CivId GOVERNMENT = CivId.of(0xF0D_1E71L, 1);

	@Test
	void aFoundingWithTheLandHolderFlagWritesTwo() {
		SiteLinks links = found(true);

		assertEquals(2, links.size(), "a founding wrote " + links.all() + " rather than two links");
		assertEquals(2, links.at(HOLD).size(), "the site's own index disagrees about how many");

		EntitySiteLink government = links.between(GOVERNMENT, HOLD).orElseThrow();
		EntitySiteLink civ = links.between(CIV, HOLD).orElseThrow();

		assertTrue(government.carries(SiteLinkFlag.RESIDENCE), "the government does not live there");
		assertTrue(civ.carries(SiteLinkFlag.LAND_FOR_HOLDING) && civ.carries(SiteLinkFlag.CAPITAL),
				"the seat and the land-holding are on separate links, so the capital stamp created "
						+ "one instead of getting the one the land-holder arm made");
		assertFalse(government.carries(SiteLinkFlag.CAPITAL),
				"the seat landed on the government's link. A capital is a bit on the civ-to-site link");
	}

	/**
	 * The other arm, and the one that is easy to get wrong the opposite way: with the gate shut
	 * there is no link for the capital stamp to find, so the stamp <em>must</em> create — and the
	 * count is still two.
	 */
	@Test
	void aFoundingWithoutItAlsoWritesTwo() {
		SiteLinks links = found(false);

		assertEquals(2, links.size(), "a founding wrote " + links.all() + " rather than two links");

		EntitySiteLink civ = links.between(CIV, HOLD).orElseThrow();
		assertTrue(civ.carries(SiteLinkFlag.CAPITAL), "the capital stamp minted nothing to stamp");
		assertFalse(civ.carries(SiteLinkFlag.LAND_FOR_HOLDING),
				"a founder with no land-holder flag holds land anyway, so the gate is not read");
	}

	/**
	 * And the site's owner is its government, on both arms. The civilization's link — seat, land and
	 * all — is not a residence, so the civ does not own the site it founded and holds it through the
	 * body that lives there (§59.10).
	 */
	@Test
	void theGovernmentIsWhatHoldsTheSite() {
		for (boolean landHolder : List.of(true, false)) {
			SiteLinks links = found(landHolder);

			assertEquals(List.of((EntityId) GOVERNMENT), links.holders(HOLD),
					"with land-holder " + landHolder + ", the site's holders are not its government");
		}
	}

	/** A civilization's seat: the link in its own list carrying the capital bit, and there is one. */
	@Test
	void theSeatIsAQueryOverTheCivsOwnLinks() {
		SiteLinks links = found(true);

		List<SiteId> seats = links.of(CIV).stream()
				.filter(link -> link.carries(SiteLinkFlag.CAPITAL))
				.map(EntitySiteLink::site)
				.toList();

		assertEquals(List.of(HOLD), seats,
				"a civilization has no seat, or has two. There is no scalar seat on either end: the "
						+ "capital is the bit, and a stamp that does not clear first gives a civ two");
	}

	/**
	 * The year-1 sequence, verbatim. Three calls, one writer, and the order is DF's — the government
	 * first, the conditional land-holder arm second, the seat third.
	 */
	private static SiteLinks found(boolean landHolder) {
		SiteLinks links = new SiteLinks();

		links.tie(GOVERNMENT, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);

		if (landHolder) {
			links.tie(CIV, HOLD, SiteLinkType.ALL, SiteLinkFlag.LAND_FOR_HOLDING,
					SiteLinkFlag.CENTRAL_HOLDING_LAND);
		}

		links.tie(CIV, HOLD, SiteLinkType.ALL, SiteLinkFlag.CAPITAL);
		return links;
	}
}
