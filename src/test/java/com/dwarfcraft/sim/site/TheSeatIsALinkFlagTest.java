package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * F1.1: <b>a civilization's capital is a bit on its link to a site, and there is no scalar seat on
 * either end</b> (D14, §59.9).
 *
 * <p>The record it came off had a {@code seat} region on it, written at founding and never changed,
 * because until sites were persisted there was nothing for a seat to point at. Now there is, and the
 * scalar would be the second answer: a civilization that moved its capital would move a link flag
 * and leave the field behind, and every reader of the field would be told where the capital was
 * centuries ago. §S3.4 refuses that shape everywhere else and this is the last place it stood.
 *
 * <p>What a flag has to buy back is what the scalar gave for free, and the three tests below are
 * exactly those three things:
 *
 * <ul>
 * <li><b>A move is one clear across every link, then one set.</b> Not a clear of the link the caller
 *     remembers — the sweep is what makes a second capital bit unreachable rather than unlikely.
 * <li><b>At most one link per entity carries the bit</b>, asserted at the writer. Two of them read
 *     as correct from either link alone and the wrong answer is stable across saves.
 * <li><b>The read tolerates absence.</b> A scalar had to hold a region for a civilization that has
 *     no capital; the bit is simply not there, and empty is the answer rather than an error.
 * </ul>
 *
 * <p>The fourth property is the one with no test of its own because it is structural: a capital move
 * touches no {@link Site} record and recomputes no territory, and it cannot, because
 * {@link SiteLinks} holds no sites and no territory to touch.
 */
class TheSeatIsALinkFlagTest {
	private static final RegionId REGION = RegionId.of(0xF0D_1E71L, 0, 0);

	private static final CivId CIV = CivId.of(0xF0D_1E71L, 0);

	/** A second civilization, so that "one seat per entity" is not confused with "one seat". */
	private static final CivId NEIGHBOUR = CivId.of(0xF0D_1E71L, 1);

	private static final SiteId FIRST_HOLD = SiteId.of(REGION, 0);

	private static final SiteId SECOND_HOLD = SiteId.of(REGION, 1);

	/**
	 * The move, in full: the bit leaves the old link into its archive word, lands on the new one, and
	 * the civilization is seated at exactly one place on both sides of the operation.
	 *
	 * <p><b>The old link is not deleted and its other flags are not touched.</b> A civilization that
	 * moves its capital still holds the land it held at the old seat — the clear names
	 * {@link SiteLinkFlag#CAPITAL} and nothing else, which is the caller-decides rule §59.13 states
	 * for every ending.
	 */
	@Test
	void movingASeatIsOneClearAcrossAllLinksAndOneSet() {
		SiteLinks links = new SiteLinks();
		links.tie(CIV, FIRST_HOLD, SiteLinkType.ALL, SiteLinkFlag.LAND_FOR_HOLDING);
		links.seat(CIV, FIRST_HOLD);

		assertEquals(Optional.of(FIRST_HOLD), links.seatOf(CIV));

		links.seat(CIV, SECOND_HOLD);

		EntitySiteLink old = links.between(CIV, FIRST_HOLD).orElseThrow();
		EntitySiteLink now = links.between(CIV, SECOND_HOLD).orElseThrow();

		assertEquals(Optional.of(SECOND_HOLD), links.seatOf(CIV), "the capital did not move");
		assertFalse(old.carries(SiteLinkFlag.CAPITAL), "the old seat kept the bit as well");
		assertTrue(old.everCarried(SiteLinkFlag.CAPITAL),
				"the old seat was forgotten rather than archived; a lapsed claim is a link with an "
						+ "archive word and never an absent one (§59.13)");
		assertTrue(old.carries(SiteLinkFlag.LAND_FOR_HOLDING),
				"the move cleared a flag it was not asked to clear; a civilization that moves its "
						+ "capital still holds the land it held");
		assertTrue(now.carries(SiteLinkFlag.CAPITAL));
	}

	/**
	 * And the clear is a sweep. Handed a book that somehow holds two capital links — which is what
	 * this test has to construct through the archive word, because the writer refuses to make one —
	 * the move ends with one, not with one fewer.
	 *
	 * <p>Constructed rather than hypothesised: a clear that only took the bit off the link the caller
	 * last remembered would pass every test above and leave this one seated twice.
	 */
	@Test
	void theClearSweepsEveryLinkRatherThanTheOneRemembered() {
		SiteLinks links = new SiteLinks();
		links.seat(CIV, FIRST_HOLD);
		links.seat(CIV, SECOND_HOLD);

		assertEquals(List.of(SECOND_HOLD), seated(links),
				"a second seat survived a move, so the clear did not sweep");
	}

	/**
	 * The guard, at the writer rather than at the callers: {@link SiteLinks#tie} is where a second
	 * capital bit would be stamped, and it is where the stamp is refused.
	 *
	 * <p><b>Refused before it lands, so the book is unchanged.</b> A guard that threw after mutating
	 * would leave the two-seated state it exists to prevent, reachable by catching the exception.
	 */
	@Test
	void aSecondSeatIsRefusedAtTheWriterAndChangesNothing() {
		SiteLinks links = new SiteLinks();
		links.seat(CIV, FIRST_HOLD);

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> links.tie(CIV, SECOND_HOLD, SiteLinkType.ALL, SiteLinkFlag.CAPITAL),
				"a civilization was seated twice by going around SiteLinks.seat");

		assertTrue(refused.getMessage().contains("SiteLinks.seat"),
				"the refusal does not name the door that would have worked: " + refused.getMessage());
		assertEquals(Optional.of(FIRST_HOLD), links.seatOf(CIV), "the refused stamp still landed");
		assertEquals(1, links.size(), "the refused stamp minted a link on its way out");
	}

	/** One seat per entity, not one seat per world: two civilizations are seated at once, each once. */
	@Test
	void oneSeatIsPerEntity() {
		SiteLinks links = new SiteLinks();
		links.seat(CIV, FIRST_HOLD);
		links.seat(NEIGHBOUR, SECOND_HOLD);

		assertEquals(Optional.of(FIRST_HOLD), links.seatOf(CIV));
		assertEquals(Optional.of(SECOND_HOLD), links.seatOf(NEIGHBOUR));
	}

	/**
	 * Two civilizations may be seated at <em>one</em> site, and nothing here refuses it. The guard is
	 * about an entity holding two capitals, which is a contradiction; a site that is two
	 * civilizations' capital is a conquest, an exile or a shared hall, and it is expressible with no
	 * null state anywhere — the same shape {@link SiteLinks#holders} keeps for ownership.
	 */
	@Test
	void twoCivilizationsMayBeSeatedAtOneSite() {
		SiteLinks links = new SiteLinks();
		links.seat(CIV, FIRST_HOLD);
		links.seat(NEIGHBOUR, FIRST_HOLD);

		assertEquals(Optional.of(FIRST_HOLD), links.seatOf(CIV));
		assertEquals(Optional.of(FIRST_HOLD), links.seatOf(NEIGHBOUR));
		assertEquals(2, links.at(FIRST_HOLD).size());
	}

	/**
	 * The read tolerates absence, in all three shapes it comes in: an entity with no links at all, an
	 * entity with links but no capital among them, and an entity whose seat has lapsed.
	 *
	 * <p><b>The third is the one a scalar could not express.</b> A sacked capital leaves a link whose
	 * archive word still says it was the seat, and the civilization is seatless now — two facts, one
	 * link, no invented coordinate.
	 */
	@Test
	void theSeatQueryToleratesAbsence() {
		SiteLinks links = new SiteLinks();

		assertEquals(Optional.empty(), links.seatOf(CIV),
				"an entity with no links at all is not seated, and asking is not an error");

		links.tie(CIV, FIRST_HOLD, SiteLinkType.ALL, SiteLinkFlag.LAND_FOR_HOLDING);
		assertEquals(Optional.empty(), links.seatOf(CIV),
				"a civilization holding land it is not seated at came back seated");

		links.seat(CIV, FIRST_HOLD);
		links.clear(CIV, FIRST_HOLD, SiteLinkFlag.CAPITAL);

		assertEquals(Optional.empty(), links.seatOf(CIV), "a lapsed seat still reads as a seat");
		assertTrue(links.between(CIV, FIRST_HOLD).orElseThrow().everCarried(SiteLinkFlag.CAPITAL),
				"the sacked capital was forgotten rather than archived");
	}

	/**
	 * Re-seating where the civilization already sits is legal and idempotent in the only sense that
	 * matters: it stays seated once, at that site, and no link is minted.
	 *
	 * <p>The archive word does gain the bit, and that is a true history rather than a wart — it was
	 * the seat before the call and it is the seat after, so "was this ever the capital" is answered
	 * yes by both words. The count is what a restartable founding relies on (§S3.4).
	 */
	@Test
	void seatingWhereItAlreadySitsLeavesItSeatedOnce() {
		SiteLinks links = new SiteLinks();
		links.seat(CIV, FIRST_HOLD);
		links.seat(CIV, FIRST_HOLD);

		assertEquals(Optional.of(FIRST_HOLD), links.seatOf(CIV));
		assertEquals(1, links.size(), "re-seating minted a second link to the same site");
	}

	/**
	 * The guard runs on load too, because a save is the other way a two-seated book could arrive —
	 * hand-edited, written by a build with a bug, or merged from a founding that was committed twice.
	 * A world that cannot be right is refused at the door rather than answered arbitrarily.
	 */
	@Test
	void aBookThatComesBackTwoSeatedIsRefused() {
		SiteLinks book = new SiteLinks();
		book.seat(CIV, FIRST_HOLD);
		book.seat(CIV, SECOND_HOLD);

		EntitySiteLink lapsed = book.between(CIV, FIRST_HOLD).orElseThrow();

		// The link the sweep cleared, put back as it was before the move: the two-seated state, which
		// no writer will produce and a file could still hold.
		List<EntitySiteLink> forged = List.of(
				book.between(CIV, SECOND_HOLD).orElseThrow(),
				new EntitySiteLink(lapsed.entity(), lapsed.site(), lapsed.type(),
						Set.of(SiteLinkFlag.CAPITAL), lapsed.archived()));

		assertThrows(IllegalStateException.class, () -> SiteLinks.restored(forged),
				"a save holding two capitals for one civilization loaded, and seatOf would have "
						+ "answered whichever was filed first");
	}

	private static List<SiteId> seated(SiteLinks links) {
		return links.of(CIV).stream()
				.filter(link -> link.carries(SiteLinkFlag.CAPITAL))
				.map(EntitySiteLink::site)
				.toList();
	}
}
