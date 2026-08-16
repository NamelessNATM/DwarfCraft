package com.dwarfcraft.sim.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.artifact.WorldgenProxyMint;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.Judgement;
import com.dwarfcraft.sim.work.SiteShelf;
import com.dwarfcraft.sim.work.Volumes;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * §2.4's distribution split, as the two things a realisation asks for (§S9.4).
 *
 * <p><b>What this class exists to keep true.</b> A proxied original is placed from the ledger and an
 * ordinary copy is drawn from the site's own history; the same seed asked twice gives the same book,
 * which is what lets an unopened chest's region be dropped and re-derived; and the original is never
 * also in the chest, because one locatable object cannot be in two places.
 */
class SiteBooksTest {
	private static final long SEED = 0x0C0B_1E50_0000_0005L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 8);

	private static final SiteId MONASTERY = SiteId.of(REGION, 0);
	private static final SiteId TOWN = SiteId.of(REGION, 1);

	private static final WorkId PSALTER = WorkId.of(REGION, 0);
	private static final WorkId CHRONICLE = WorkId.of(REGION, 1);

	private static final FigureId SCRIBE = FigureId.of(REGION, 900);

	/** Long enough to bind into three volumes, so "volume two of three" is a case that can occur. */
	private static final int LONG_WORK = Volumes.PAGES_PER_VOLUME * 2 + 1;

	/**
	 * <b>Proxied originals come from the ledger, and only where the object lies.</b> The ledger says
	 * the object exists, which work it carries and which place holds it; which room it ends up in is
	 * the realisation's to derive, and nothing here hands out a position.
	 */
	@Test
	void anOriginalIsPlacedWhereItLies() {
		World world = new World();
		world.compose(PSALTER, MONASTERY, 1);
		world.compose(CHRONICLE, TOWN, 1);
		world.shelve(PSALTER, 0);

		List<WorkCarrier> originals = world.books.originals(MONASTERY);

		assertEquals(1, originals.size(), "the monastery's own original was not placed there");
		assertTrue(originals.getFirst().carries(PSALTER));

		assertTrue(world.books.originals(TOWN).isEmpty(),
			"a place with no proxied work was given an original; only worldgen composition mints "
					+ "proxies, and most places have none (§2.4)");
	}

	/**
	 * <b>A work its author carried off is not laid out in the place that wrote it.</b> The village
	 * with nowhere to shelve its one manuscript keeps a content record saying the book was composed
	 * there forever — that is provenance, and it is true. What a realisation lays out is what is
	 * <em>there</em>, which is the ledger's location slot, and the two stopped agreeing the moment
	 * the mint could hand a book to its author (§2.4).
	 *
	 * <p>Asked of the carriers rather than of how many came back: a count would pass just as well if
	 * this place had been handed some other site's original by mistake, and the claim is about which
	 * book, not how many.
	 */
	@Test
	void aWorkItsAuthorCarriedOffIsNotLaidOutWhereItWasWritten() {
		World world = new World();
		world.compose(PSALTER, MONASTERY, 1, SCRIBE);
		world.compose(CHRONICLE, MONASTERY, 1, SCRIBE);
		world.carryOff(PSALTER, 0);
		world.shelve(CHRONICLE, 1);

		for (WorkCarrier laid : world.books.originals(MONASTERY)) {
			assertFalse(laid.carries(PSALTER),
				"a manuscript its author walked away with was laid out in the ruin that wrote it; "
						+ "placement read the composing site instead of where the object is (§2.4)");
		}

		// And the shelved one still is, so the assertion above is not passing on an empty list.
		assertEquals(List.of(true), world.books.originals(MONASTERY).stream()
				.map(carrier -> carrier.carries(CHRONICLE)).toList(),
			"the original that stayed on the monastery's shelf was not laid out there");
	}

	/**
	 * <b>The original is not also in the chest.</b> A work proxied out of this site has one copy
	 * accounted for by the original, and a site holding nothing else gives a chest nothing at all —
	 * the book is already in the room.
	 */
	@Test
	void aChestCannotRollTheOriginal() {
		World world = new World();
		world.compose(PSALTER, MONASTERY, 1);
		world.shelve(PSALTER, 0);

		assertEquals(Optional.empty(), world.books.copy(MONASTERY, RandomSource.create(SEED)),
			"a chest rolled the one copy the proxied original accounts for; that would put one "
					+ "locatable object in two places (§2.4)");

		// A second copy made here is an ordinary book, and that one a chest may hold.
		world.copies.install(CopyEvent.atSite(PSALTER, MONASTERY, 41));

		assertTrue(world.books.copy(MONASTERY, RandomSource.create(SEED))
				.orElseThrow().carries(PSALTER));
	}

	/**
	 * <b>The done criterion's re-derivation half.</b> The same site asked with the same seed gives
	 * the same book, every time — which is what makes dropping an unopened chest's region and
	 * re-deriving it produce the chest that was there before (§S6.3).
	 */
	@Test
	void theSameSeedDrawsTheSameBook() {
		World world = new World();
		world.compose(PSALTER, MONASTERY, 1);
		world.compose(CHRONICLE, MONASTERY, 1);
		world.copies.install(CopyEvent.atSite(CHRONICLE, MONASTERY, 61));

		for (long seed = 0; seed < 32; seed++) {
			assertEquals(world.books.copy(MONASTERY, RandomSource.create(seed)),
					world.books.copy(MONASTERY, RandomSource.create(seed)),
				"the same container seed drew a different book the second time");
		}
	}

	/** A place with no books of its own gives a chest nothing rather than the world's literature. */
	@Test
	void aPlaceWithNoHistoryFillsNoChest() {
		World world = new World();
		world.compose(PSALTER, MONASTERY, 1);

		assertEquals(Optional.empty(), world.books.copy(TOWN, RandomSource.create(SEED)),
			"a site with no history of its own was handed a book from somewhere else");
	}

	/**
	 * <b>A chest holds a volume, not a set.</b> Volume two of three in a ruin with nobody alive who
	 * knows where the others went falls out of the draw rather than out of a rule about incomplete
	 * sets (§2.1).
	 */
	@Test
	void aLongWorkReachesAChestOneVolumeAtATime() {
		World world = new World();
		world.compose(PSALTER, MONASTERY, LONG_WORK);

		Set<WorkCarrier> drawn = new HashSet<>();

		for (long seed = 0; seed < 64; seed++) {
			WorkCarrier carrier = world.books.copy(MONASTERY, RandomSource.create(seed)).orElseThrow();

			assertFalse(carrier.isCodex(), "a ruin's chest was handed several works bound together");
			drawn.add(carrier);
		}

		assertEquals(Set.copyOf(Volumes.bind(PSALTER, LONG_WORK)), drawn,
			"a three-volume work did not reach chests as its three volumes");
	}

	/**
	 * <b>What a place copied is what a chest is likely to hold.</b> No rarity flag and no curated
	 * table: the weighting is the copy events, which is the same fold fame is (§2.1).
	 */
	@Test
	void theDrawIsWeightedByWhatThePlaceActuallyHolds() {
		World world = new World();
		world.compose(PSALTER, MONASTERY, 1);
		world.compose(CHRONICLE, MONASTERY, 1);

		for (int year = 41; year < 49; year++) {
			world.copies.install(CopyEvent.atSite(CHRONICLE, MONASTERY, year));
		}

		List<WorkId> drawn = new ArrayList<>();

		for (long seed = 0; seed < 200; seed++) {
			world.books.copy(MONASTERY, RandomSource.create(seed))
					.ifPresent(carrier -> drawn.add(carrier.excerpts().getFirst().work()));
		}

		long chronicles = drawn.stream().filter(CHRONICLE::equals).count();

		assertEquals(200, drawn.size());
		assertTrue(chronicles > drawn.size() / 2,
			"the nine-copy work came out of chests no more often than the one-copy work; the draw "
					+ "is not reading the copy log (was " + chronicles + " of " + drawn.size() + ")");
	}

	/** The three ledgers a distribution reads, and nothing that could write anything. */
	private static final class World {
		private final ContentLedgerData works = new ContentLedgerData();
		private final ContentLedger content = new ContentLedger(works);
		private final CopyLedgerData log = new CopyLedgerData();
		private final CopyLedger copies = new CopyLedger(content, log);
		private final ArtifactLedgerData records = new ArtifactLedgerData();
		private final ArtifactLedger artifacts = new ArtifactLedger(records);

		/**
		 * How long each work here narrates to. Supplied rather than stored on the record: a work is
		 * as long as its author had something to say (§2.3), and a chest asks the same question a
		 * reader does.
		 */
		private final Map<WorkId, Integer> lengths = new HashMap<>();

		private final SiteBooks books = new SiteBooks(content, copies, artifacts,
				work -> lengths.getOrDefault(work, 1));

		private void compose(WorkId id, SiteId site, int pages) {
			compose(id, site, pages, Optional.empty());
		}

		private void compose(WorkId id, SiteId site, int pages, FigureId author) {
			compose(id, site, pages, Optional.of(author));
		}

		private void compose(WorkId id, SiteId site, int pages, Optional<FigureId> author) {
			lengths.put(id, pages);
			content.register(new WrittenContent(id, Optional.empty(), author,
					Identifier.fromNamespaceAndPath("dwarfcraft", "manuscript"), List.of(), site, 40,
					new Judgement(3)));
		}

		/**
		 * A place that already kept books when this one was minted, so the mint leaves the original on
		 * its shelf (§2.4).
		 */
		private void shelve(WorkId work, long ordinal) {
			proxy(work, ordinal, (site, year) -> 2);
		}

		/**
		 * A place whose whole literature was this one manuscript when it was minted, so it had nowhere
		 * to put it and the author walked away with it. The ordinary origin of a book that is not in
		 * the ruin that wrote it, and the reason placement cannot be re-derived from where a work was
		 * composed.
		 */
		private void carryOff(WorkId work, long ordinal) {
			proxy(work, ordinal, (site, year) -> 1);
		}

		private void proxy(WorkId work, long ordinal, SiteShelf shelf) {
			artifacts.register(WorldgenProxyMint.forWorldgen(content.resolve(work).orElseThrow(),
					ArtifactId.of(REGION, ordinal), shelf));
		}
	}
}
