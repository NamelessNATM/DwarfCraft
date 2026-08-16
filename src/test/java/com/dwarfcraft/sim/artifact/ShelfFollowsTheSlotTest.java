package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import com.dwarfcraft.sim.work.SiteLibrary;
import com.dwarfcraft.sim.work.SiteShelf;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One answer to what is at a site (§2.4).
 *
 * <p><b>What this class exists to keep true.</b> A place's holdings and the location slot of the
 * books in it are not two structures that have to be kept in step: the holdings are folded out of
 * the slots, so there is no state of the world in which a shelf counts a book whose slot says it is
 * somewhere else. Where a work was <em>composed</em> stays true forever and is provenance; what a
 * place <em>holds</em> is the slot's answer and nothing else's.
 *
 * <p>It lives in this package because this is the only package that can move a book. The slot is
 * written through {@link ArtifactLedgerData#put}, which is not public, so a shelf assembled anywhere
 * else cannot state a location at all — and that is half of why the disagreement is unrepresentable
 * rather than merely untested.
 */
class ShelfFollowsTheSlotTest {
	private static final long SEED = 0x0C0B_1E50_0000_000CL;
	private static final RegionId REGION = RegionId.of(SEED, 5, -1);

	private static final SiteId MONASTERY = SiteId.of(REGION, 0);
	private static final SiteId FAR_HOLD = SiteId.of(REGION, 1);

	private static final WorkId PSALTER = WorkId.of(REGION, 0);
	private static final WorkId CHRONICLE = WorkId.of(REGION, 1);

	private static final FigureId SCRIBE = FigureId.of(REGION, 700);

	/** A place that already kept books when the mint asked, so an original starts on its shelf. */
	private static final SiteShelf KEEPS_BOOKS = (site, year) -> 2;

	/**
	 * <b>The done criterion.</b> Every state the slot can be in, against every place there is: a
	 * work is on the shelf of the site its slot names, and on no other shelf in the world.
	 *
	 * <p><b>This is the exhaustive form, and that is what makes it a claim about representability
	 * rather than about one case.</b> {@link Whereabouts} is sealed to three states and this world
	 * has two sites, so the four rows below are every location a book can be in — there is no fifth
	 * assignment of the slot left over for a shelf to disagree with. The count on {@link
	 * Whereabouts.Kind} is asserted for the same reason: a fourth state added later has to arrive
	 * here and be enumerated, rather than quietly becoming a case nothing checks.
	 */
	@Test
	void aWorkIsHeldWhereItsSlotSaysAndNowhereElse() {
		assertEquals(3, Whereabouts.Kind.values().length,
			"a fourth location state exists and this test still enumerates three; the rows below "
					+ "are meant to be every place a book can be");

		World world = new World();
		world.compose(PSALTER, MONASTERY);
		ArtifactRecord original = world.proxy(PSALTER, 0);

		// Shelved where it was written, which is where the mint left it.
		world.move(original, Whereabouts.kept(MONASTERY));
		world.assertHeld(PSALTER, MONASTERY);

		// Carried off by a scholar. It is on a person, so it is on no shelf — including the shelf of
		// the place that wrote it, which goes on saying it wrote it.
		world.move(original, Whereabouts.carriedBy(SCRIBE));
		world.assertHeld(PSALTER);
		assertEquals(MONASTERY, world.content.resolve(PSALTER).orElseThrow().composedAt(),
			"the composing site moved when the book did; provenance is not a location index");

		// Put down somewhere else — a scholar who settled, or one who died there (§2.4). The far hold
		// holds it, and the monastery still does not.
		world.move(original, Whereabouts.kept(FAR_HOLD));
		world.assertHeld(PSALTER, FAR_HOLD);

		// Lost. In no place the world can name, so on no shelf the world can build.
		world.move(original, Whereabouts.nowhere());
		world.assertHeld(PSALTER);
	}

	/**
	 * <b>A copy is a different object and stays where it was made.</b> Only the first copy is the one
	 * the slot tracks, so a place that copied a book keeps its copy after the original walks out of
	 * the gate — which is what makes copying the thing that spreads a work (§2.4) rather than a
	 * second way of moving one.
	 */
	@Test
	void movingTheOriginalDoesNotMoveTheCopiesMadeOfIt() {
		World world = new World();
		world.compose(PSALTER, MONASTERY);
		world.copies.install(CopyEvent.atSite(PSALTER, MONASTERY, 61));

		ArtifactRecord original = world.proxy(PSALTER, 0);
		assertEquals(2, world.shelf.held(PSALTER, MONASTERY), "the shelf lost the copy or the original");

		world.move(original, Whereabouts.carriedBy(SCRIBE));

		assertEquals(1, world.shelf.held(PSALTER, MONASTERY),
			"the original leaving took the monastery's own copy with it, or took nothing at all");
		assertEquals(2, world.copies.copies(PSALTER),
			"a book moving changed how many copies of it exist; the count is over the events (§2.1)");
	}

	/**
	 * <b>An untracked work is where it was written, permanently.</b> Live composition mints no proxy
	 * (§2.4), so there is no slot to read and nothing has ever said the book left. That is the fold
	 * answering from the only record there is, not a special case beside it.
	 */
	@Test
	void aWorkNothingTracksStaysWhereItWasWritten() {
		World world = new World();
		world.compose(CHRONICLE, MONASTERY);

		assertTrue(world.artifacts.objectsOf(CHRONICLE).isEmpty());
		world.assertHeld(CHRONICLE, MONASTERY);
	}

	/**
	 * <b>The shelf is one number, not two agreeing ones.</b> Whatever a place holds, the volumes it
	 * holds and the works its holdings name are the same fold — asserted across a move, because the
	 * move is what would separate them if either were maintained beside the other.
	 */
	@Test
	void theCountAndTheHoldingsAreTheSameFold() {
		World world = new World();
		world.compose(PSALTER, MONASTERY);
		world.compose(CHRONICLE, MONASTERY);
		ArtifactRecord psalter = world.proxy(PSALTER, 0);
		world.proxy(CHRONICLE, 1);

		assertEquals(Map.of(PSALTER, 1, CHRONICLE, 1), world.shelf.holdings(MONASTERY));
		assertEquals(2, world.shelf.volumes(MONASTERY));

		world.move(psalter, Whereabouts.kept(FAR_HOLD));

		assertEquals(Map.of(CHRONICLE, 1), world.shelf.holdings(MONASTERY));
		assertEquals(1, world.shelf.volumes(MONASTERY), "the count did not follow the holdings");
		assertEquals(Map.of(PSALTER, 1), world.shelf.holdings(FAR_HOLD));
		assertEquals(1, world.shelf.volumes(FAR_HOLD));
	}

	/** The ledgers a shelf is folded out of, with the slots among them rather than beside them. */
	private static final class World {
		private final ContentLedgerData works = new ContentLedgerData();
		private final ContentLedger content = new ContentLedger(works);
		private final CopyLedgerData log = new CopyLedgerData();
		private final CopyLedger copies = new CopyLedger(content, log);
		private final ArtifactLedgerData records = new ArtifactLedgerData();
		private final ArtifactLedger artifacts = new ArtifactLedger(records);

		private final SiteLibrary shelf = new SiteLibrary(content, copies, artifacts.originals());

		private void compose(WorkId id, SiteId site) {
			content.register(new WrittenContent(id, Optional.empty(), Optional.of(SCRIBE),
					Identifier.fromNamespaceAndPath("dwarfcraft", "manuscript"), List.of(), site, 40,
					new Judgement(3)));
		}

		private ArtifactRecord proxy(WorkId work, long ordinal) {
			artifacts.register(WorldgenProxyMint.forWorldgen(content.resolve(work).orElseThrow(),
					ArtifactId.of(REGION, ordinal), KEEPS_BOOKS));

			return artifacts.objectsOf(work).getFirst();
		}

		/** The one writer of the slot, which is the one thing that can move a book. */
		private void move(ArtifactRecord original, Whereabouts destination) {
			records.put(original.movedTo(destination));
		}

		/** That {@code work} is on the shelf of every site named and of no other site in the world. */
		private void assertHeld(WorkId work, SiteId... sites) {
			List<SiteId> held = List.of(sites);

			for (SiteId site : List.of(MONASTERY, FAR_HOLD)) {
				assertEquals(held.contains(site) ? 1 : 0, shelf.held(work, site),
					work.display() + " at " + site.display() + " disagrees with where the slot says "
							+ "it is; a site's holdings are folded out of the slots (§2.4)");
			}
		}
	}
}
