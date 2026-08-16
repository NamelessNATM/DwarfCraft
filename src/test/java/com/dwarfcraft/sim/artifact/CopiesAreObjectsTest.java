package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.AnnualPass;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.region.RegionSites;
import com.dwarfcraft.sim.region.RegionState;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.work.ContentForms;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.ShippedContentForms;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * AR11: <b>a copy is a wholly separate artifact</b> (Artifacts §8.1).
 *
 * <p>What this build did before was ship <em>printings</em> — copying handed back the carriers the
 * original was bound from, byte for byte, and the only number that told two copies apart was which
 * volume each held. The claims below are the three §8.1 makes about the replacement: a copy has its
 * own identity, its own generated name and its own dated creation.
 *
 * <p><b>And a fourth, which is what the design is actually for.</b> Neither object points at the
 * other, so destroying either leaves nothing to reconcile — no refcount to decrement, no lineage to
 * repair, no back-reference to null out. That is asserted from the destroy path rather than argued
 * from the absence of fields, because the absence of a field is exactly what a future
 * {@code copiedFrom} would arrive to fix.
 */
class CopiesAreObjectsTest {
	/** The seed and region {@code RegionContentTest} founds against, so this one is populated too. */
	private static final long WORLD_SEED = 0x5EED_0F_DEC1_5105L;

	private static final int FOUNDED_THROUGH = 300;

	private static final RegionPos POS = new RegionPos(0, 0);
	private static final RegionId REGION = POS.id(WORLD_SEED);

	private static final SiteId MONASTERY = SiteId.of(REGION, 0);
	private static final SiteId ABBEY = SiteId.of(REGION, 1);

	/** The one work every case here copies. Its own record is the content ledger's, not this one's. */
	private static final WorkId CHRONICLE = WorkId.of(REGION, 0);

	private static final int WRITTEN = 700;

	/**
	 * <b>Two copies of one work are two objects with two names</b> — §8.1's sentence, asserted on the
	 * thing a player would actually notice.
	 *
	 * <p>The names come from the object register rather than the work's title (§1.0.1): both books
	 * are still <em>the</em> chronicle, by the same author, because the text is one record however
	 * many objects carry it — what differs is what the world calls the two physical things.
	 */
	@Test
	void twoCopiesOfOneWorkAreTwoNamedObjects() {
		withCopies((first, second) -> {
			assertNotEquals(first.id(), second.id(), "two acts of copying made one object");

			assertTrue(first.isTitled() && second.isTitled(),
				"a copy came out unnamed; an object with no name is not a state this system has "
						+ "(§1.0.1), and the mint is where that is supposed to fail");

			assertNotEquals(first.title(), second.title(),
				"both copies drew the same name, so the register is being read at a seed that does "
						+ "not vary per object and every book in a library would be called the same "
						+ "thing");

			// The same text under both names, which is the half that must not have changed: a copy
			// points at the author fact rather than carrying one of its own (§2.1).
			assertEquals(Optional.of(CHRONICLE), first.proxies());
			assertEquals(Optional.of(CHRONICLE), second.proxies());
		});
	}

	/**
	 * And the name is drawn from an object register, never from a book's (§1.0.1) — from copying's
	 * own, since this mod ships one.
	 *
	 * <p><b>The occasion's register rather than the general one, and that is a corpus decision
	 * rather than plumbing.</b> Copying is the largest producer of named objects a founding has, and
	 * the general register names things the way a smith does — <em>Goldbane</em>,
	 * <em>Forgebreaker</em> — which is right for a weapon named in war and wrong for a volume an
	 * abbey copied. The register is the whole of the fix and it is a file (§9.1).
	 */
	@Test
	void aCopyIsNamedAsAnObjectRatherThanTitledAsABook() {
		Identifier register = new ArtifactNames(TextSets.EMPTY).setFor(CopyMint.OCCASION);

		withCopies((first, second) -> {
			for (ArtifactRecord copy : List.of(first, second)) {
				assertEquals(register, copy.title().map(TitleTuple::set).orElseThrow(),
					copy.id().display() + " drew its name from " + copy.title().orElseThrow().set()
							+ "; a copy named out of a book register reads as a book somebody wrote "
							+ "rather than as an object somebody made (§1.0.1)");
			}
		});
	}

	/**
	 * <b>Each copy carries its own dated creation</b> (§8.1), and on this clock it names the place
	 * and nobody (§7.4) — an annual pass has a site and not a person, which is the same vocabulary
	 * the copy event has.
	 */
	@Test
	void eachCopyCarriesItsOwnCreationEvent() {
		withCopies((first, second) -> {
			Creation made = first.creation().orElseThrow(() -> new AssertionError(
					first.id().display() + " was minted by a founding and has no account of how it "
							+ "came to be"));

			assertEquals(Optional.of(MONASTERY), made.at());
			assertEquals(WRITTEN + 1, made.year());
			assertFalse(made.isAttributed(), "the pass named a hand; a generation copy is a year of a "
					+ "place's scribes and there is nobody in it to credit (§7.4)");

			// The second was made elsewhere in another year, and says so. Two objects that shared a
			// creation would be one act recorded twice.
			Creation other = second.creation().orElseThrow();

			assertEquals(Optional.of(ABBEY), other.at());
			assertEquals(WRITTEN + 2, other.year());
			assertNotEquals(made, other);
		});
	}

	/**
	 * <b>Destroying one leaves nothing inconsistent</b> — the done criterion, and the reason §8.1
	 * refuses lineage.
	 *
	 * <p>Everything about the surviving copy is unchanged, the burned one is still recorded and still
	 * named (§7.2), and the work goes on being carried by both: the ledger does not drop a destroyed
	 * object out of the set, because a thing that <em>was</em> is still a thing the world can discuss.
	 */
	@Test
	void destroyingOneCopyLeavesTheOtherUntouched() {
		withCopies((first, second) -> {
			ArtifactLedgerData data = new ArtifactLedgerData();
			ArtifactLedger ledger = new ArtifactLedger(data);

			ledger.register(Proxied.of(CopyMint.OCCASION, first));
			ledger.register(Proxied.of(CopyMint.OCCASION, second));

			ArtifactRecord before = ledger.resolve(second.id()).orElseThrow();

			ledger.destroy(first.id(), Destruction.inPlay(WRITTEN + 40),
					new ClaimLedger(new ClaimLedgerData()));

			assertEquals(before, ledger.resolve(second.id()).orElseThrow(),
				"burning one copy changed the other; the two objects are related by something");

			assertTrue(ledger.resolve(first.id()).orElseThrow().isDestroyed());
			assertTrue(ledger.resolve(first.id()).orElseThrow().isTitled(),
				"the burned copy lost its name; a destroyed object is a thing that was, and the "
						+ "record is what survives it (§7.2)");

			assertEquals(2, ledger.objectsOf(CHRONICLE).size(),
				"the destroyed copy left the work's set of objects, so something is reconciling "
						+ "records against each other (§8.1)");
		});
	}

	/**
	 * <b>The done criterion at founding scale: a real pass mints one object per copy it made.</b>
	 *
	 * <p>Everything above builds its copies by calling the mint. This runs three centuries of a
	 * populated region through the shipped machine and asserts the pipeline does it — that the copy
	 * log and the objects the freeze produced are the same set, one for one, and that every one of
	 * them came out named. **The freeze is the only place the two are joined**, so a mint that ran on
	 * the wrong list, or on none, would show up nowhere else: the region would simply carry fewer
	 * objects than it made books, and nothing counts either.
	 */
	@Test
	void aFoundingMintsAnObjectForEveryCopyItMade() {
		ContentForms forms = ShippedContentForms.load();

		ShippedTextSets.withShipped(sets -> {
			GeneratedRegion region = found(RegionTables.of(ShippedLexicon.load(),
					ShippedNameTypes.load(), ShippedRaces.load(), forms, sets));

			List<CopyEvent> copies = region.copies();

			assertFalse(copies.isEmpty(), "three centuries of a populated region copied nothing, so "
					+ "this case would pass however copying was wired");

			Set<ArtifactId> made = copies.stream()
					.map(copy -> copy.object().orElseThrow(() -> new AssertionError(copy
							+ " names no object; this pass had an object register and every act of "
							+ "copying in it should have made a book (§8.1)")))
					.collect(Collectors.toSet());

			assertEquals(copies.size(), made.size(), "two acts of copying share an object");

			Set<ArtifactId> minted = region.proxies().stream()
					.map(proxied -> proxied.record().id())
					.collect(Collectors.toSet());

			assertTrue(minted.containsAll(made),
				"the freeze minted no record for " + made.stream().filter(id -> !minted.contains(id))
						.count() + " of the " + made.size() + " books this pass copied; the copy log "
						+ "and the objects are supposed to be the same set");

			for (Proxied proxied : region.proxies()) {
				if (made.contains(proxied.record().id())) {
					assertTrue(proxied.record().isTitled(), proxied.record().id().display()
							+ " is a copy that came out unnamed (§1.0.1)");
				}
			}
		});
	}

	/** A populated region taken through the shipped pass, the way a worker builds one. */
	private static GeneratedRegion found(RegionTables tables) {
		Skeleton skeleton = SkeletonGenerator.generate(WORLD_SEED,
				WorldShape.DEFAULT.over(FOUNDED_THROUGH));
		RegionScratch scratch = new RegionScratch(POS, REGION, skeleton.isCivilized(POS), tables);

		try (RandomScope region = RandomScope.root(
				RegionSeeds.derive(WORLD_SEED, POS.x(), POS.z()), POS.toString())) {
			try (RandomScope sites = region.push("sites")) {
				RegionSites.found(scratch, skeleton, sites.random());
			}

			AnnualPass.standard().run(scratch, region,
					new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED_THROUGH));
		}

		return scratch.freeze();
	}

	/**
	 * Two copies of one work, minted the way a pass mints them.
	 *
	 * <p>Through {@link CopyMint} directly rather than through a founding: what is under test is the
	 * object a copy is, and a pass that happened not to copy anything in the years it ran would make
	 * every case here pass on an absence. {@code PerSiteCopyingTest} is where the acts themselves are
	 * asserted against the shipped machine.
	 */
	private static void withCopies(Consumer2 body) {
		ShippedTextSets.withShipped(sets -> {
			ArtifactNames names = new ArtifactNames(sets);

			body.accept(
					CopyMint.forWorldgen(CHRONICLE, MONASTERY, WRITTEN + 1,
							ArtifactId.of(REGION, 10), names).record(),
					CopyMint.forWorldgen(CHRONICLE, ABBEY, WRITTEN + 2,
							ArtifactId.of(REGION, 11), names).record());
		});
	}

	/** Two arguments, because every case here is about a pair. */
	@FunctionalInterface
	private interface Consumer2 {
		void accept(ArtifactRecord first, ArtifactRecord second);
	}
}
