package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.claim.Retraction;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * AR10: <b>destroying the item leaves the record, with a dated destruction event</b> (Artifacts
 * §7.1, §7.2, §7.3, §7.5).
 *
 * <p>This is the whole of what an artifact has instead of immunity. Elsewhere a named object cannot
 * wear out and cannot burn, because there the record and the item share a lifetime and destroying the
 * sword deletes the story. Here they do not share one, so the sword breaks like any other sword and
 * the story stays — <b>which is only true for as long as nothing deletes the entry alongside the
 * item.</b> That is the mutation this file exists to catch: a ledger that dropped the record would
 * pass every other test in this package, would look like tidy housekeeping in a diff, and would
 * silently delete history at exactly the rate the world destroys things.
 *
 * <p>The other half is §7.3. Nothing learns an object is gone by being told globally: destruction
 * files a withdrawal into the pool of whoever was there, and that composes to <em>unknown</em> for
 * them and to nothing at all for everyone else. A test that only checked the record would pass on an
 * implementation that broadcast to the shared prior, which is the one shape §7.3 names and refuses.
 */
class DestructionTest {
	private static final long SEED = 0x0DEA_D0B7_EC70_000AL;
	private static final RegionId REGION = RegionId.of(SEED, 4, 7);

	private static final SiteId HOLD = SiteId.of(REGION, 0);
	private static final SiteId ABBEY = SiteId.of(REGION, 1);

	private static final ArtifactId CROWN = ArtifactId.of(REGION, 0);
	private static final ArtifactId BOOK = ArtifactId.of(REGION, 1);

	private static final WorkId TEXT = WorkId.of(REGION, 1);

	private static final FigureId SMITH = FigureId.of(REGION, 100);
	private static final FigureId BEARER = FigureId.of(REGION, 101);

	/** The hold's own account of things, which is the pool the news of a burning starts in. */
	private static final HolderId THERE = HolderId.of(HOLD);

	/** Somebody a long way off, who is told nothing and must go on believing what the world wrote. */
	private static final HolderId HERMIT = HolderId.of(FigureId.of(REGION, 200));

	private static final int CENSUS_YEAR = 300;
	private static final int FIRE = 340;

	private final ArtifactLedgerData records = new ArtifactLedgerData();
	private final ClaimLedgerData statements = new ClaimLedgerData();
	private final ArtifactLedger ledger = new ArtifactLedger(records);
	private final ClaimLedger beliefs = new ClaimLedger(statements);

	/**
	 * <b>The done criterion.</b> The crown burns, and everything the world knew about it is still
	 * there afterwards — its name, who made it, where it was, who wanted it — with one thing added:
	 * a dated account of how it ended.
	 *
	 * <p>Asserted across a save rather than in this session's object graph, because what has to
	 * outlive the item is the <em>file</em>: a record dropped on write, or a destruction event that
	 * did not survive the codec, would read identically until the next load.
	 */
	@Test
	void aDestroyedObjectStillResolvesAsAThingThatWas() {
		ArtifactRecord crown = censusedCrown();
		ledger.claim(SMITH, CROWN, ClaimKind.treasure(), 320);

		ArtifactRecord ended = ledger.destroy(CROWN, Destruction.inPlay(FIRE), beliefs);

		assertTrue(ended.isDestroyed());
		assertEquals(Optional.of(Destruction.inPlay(FIRE)), ended.destroyed());

		ArtifactRecord reloaded = reload().resolve(CROWN).orElseThrow(
				() -> new AssertionError("the world forgot the crown when the crown burned; the record "
						+ "is what an artifact has instead of immunity (§7.2)"));

		assertEquals(Optional.of(Destruction.inPlay(FIRE)), reloaded.destroyed());
		assertEquals(crown.title(), reloaded.title(), "a thing that was is still nameable");
		assertEquals(crown.creation(), reloaded.creation(), "who made it stopped being true");
		assertEquals(Whereabouts.kept(HOLD), reloaded.where(),
				"the slot no longer says where it was when it went");
		assertEquals(crown.census(), reloaded.census());
		assertEquals(List.of(SMITH), reloaded.claims().figures(),
				"the claim went with the object; wanting a thing that is gone is an ordinary state");
	}

	/**
	 * <b>The second done criterion, and the mutation this whole file is aimed at.</b> The record is
	 * not deleted alongside the item — not from the table, not from the by-work index, and not from
	 * the provenance log.
	 *
	 * <p>Every assertion here is about the row this test created, never about what else happens to be
	 * in the ledger: a size check alone would pass on a fixture that never held anything.
	 */
	@Test
	void theRecordIsNotDeletedAlongsideTheItem() {
		shelvedBook();
		ledger.displace(Displacement.of(records.find(BOOK).orElseThrow(),
				Whereabouts.carriedBy(BEARER), 330));

		assertEquals(1, ledger.size());
		assertEquals(1, ledger.historyOf(BOOK).size());

		ledger.destroy(BOOK, Destruction.inPlay(FIRE), beliefs);

		assertEquals(1, ledger.size(), "the entry went with the item (§7.2)");
		assertTrue(ledger.isRecorded(BOOK));
		assertTrue(ledger.resolve(BOOK).isPresent());
		assertEquals(List.of(BOOK), ledger.objectsOf(TEXT).stream().map(ArtifactRecord::id).toList(),
				"asking after the text stopped resolving, so the book is no longer findable in books");
		assertEquals(1, ledger.historyOf(BOOK).size(),
				"the trail the object left while it existed was dropped with it");
	}

	/**
	 * The same rule as a source scan, because the behavioural half above only sees the one path that
	 * exists today. §7.5: the invariant is declared at the destroy path rather than inherited from a
	 * ledger that happens to have no remover — and the way that stops being true is somebody adding
	 * one for a cull, a debug command or a save repair, which compiles and reads as housekeeping.
	 */
	@Test
	void nothingAnywhereRemovesARecord() {
		String data = read("ArtifactLedgerData.java");

		assertFalse(data.contains("records.remove"), "the record table has a remover (§7.2)");
		assertFalse(data.contains("byWork.remove"), "a destroyed book can be dropped from the index, "
				+ "which unfinds it as surely as deleting the record would");
		assertFalse(read("ArtifactLedger.java").contains("data.remove"),
				"the ledger reaches a removal path on its stored half");
	}

	/**
	 * <b>§7.3.</b> The hold that held the crown knows it is gone and now answers <em>unknown</em>; the
	 * hermit was told nothing and goes on answering with what the world wrote down. One withdrawal,
	 * filed in one pool, and no broadcast.
	 *
	 * <p>The hermit's answer is the assertion that matters. A destroy path that wrote to
	 * {@link HolderId#common()} would move the floor under everyone at once — legible only as
	 * everybody in the world falling silent about the crown in the same instant, which is the outcome
	 * §6.1 and §7.3 both exist to prevent — and every other assertion here would still pass.
	 */
	@Test
	void theWorldLearnsItIsGoneAsARumourAndNotAsABroadcast() {
		censusedCrown();

		assertEquals(Optional.of(new LastSeen(HOLD, CENSUS_YEAR)), ledger.lastSeen(CROWN, THERE, beliefs),
				"the fixture's floor is not where this test thinks it is");

		ledger.destroy(CROWN, Destruction.inPlay(FIRE), beliefs);

		assertEquals(Optional.empty(), ledger.lastSeen(CROWN, THERE, beliefs),
				"the place it burned still says it is on its own shelf");
		assertEquals(Optional.of(new LastSeen(HOLD, CENSUS_YEAR)),
				ledger.lastSeen(CROWN, HERMIT, beliefs),
				"news of the fire reached somebody nothing carried it to (§7.3)");
		assertEquals(Optional.of(new LastSeen(HOLD, CENSUS_YEAR)),
				ledger.lastSeen(CROWN, HolderId.common(), beliefs),
				"the destruction was written into the shared prior, which is the broadcast §7.3 refuses");

		assertEquals(1, beliefs.size(), "destruction filed something other than one withdrawal");

		Retraction filed = beliefs.retractionsBy(THERE).getFirst();

		assertTrue(filed.coversEverything(), "a knower who has learned an object is gone has not "
				+ "merely stopped knowing where it is (§6.4)");
		assertEquals(FIRE, filed.asOf(), "the withdrawal is dated to something other than the year "
				+ "the object went (§6.5)");
		assertEquals(CROWN, filed.about());
	}

	/**
	 * And the news starts with whoever was actually there. A crown on a man's back when it burns is
	 * known to be gone by the man, not by the hold he happens to be standing in — the slot says who
	 * was there, and nothing else can.
	 */
	@Test
	void theNewsStartsWithWhoeverWasThere() {
		censusedCrown();
		ledger.displace(Displacement.of(records.find(CROWN).orElseThrow(),
				Whereabouts.carriedBy(BEARER), 330));

		ledger.destroy(CROWN, Destruction.inPlay(FIRE), beliefs);

		assertEquals(1, beliefs.retractionsBy(HolderId.of(BEARER)).size());
		assertEquals(List.of(), beliefs.retractionsBy(THERE),
				"the site it was last kept at learned of a fire it was not present at");
		assertEquals(Optional.empty(), ledger.lastSeen(CROWN, HolderId.of(BEARER), beliefs));
	}

	/**
	 * An object in no place and no hands files nothing, and that is not a gap: a local pool is where
	 * news starts from, and nobody was there. Filing it somewhere anyway would be the broadcast §7.3
	 * refuses, chosen at random.
	 */
	@Test
	void anObjectNowhereFilesNothing() {
		records.put(ArtifactRecord.unclaimed(CROWN, Named.thing(id("golden_helmet")),
				Optional.<TitleTuple>empty(), Creation.byFigure(SMITH, HOLD, 280),
				Whereabouts.nowhere()));

		assertTrue(ledger.destroy(CROWN, Destruction.inPlay(FIRE), beliefs).isDestroyed());
		assertEquals(0, beliefs.size(), "a withdrawal was filed into a pool nobody was in");
	}

	/**
	 * <b>Nothing moves after it is gone.</b> The slot of a destroyed object is where it was when it
	 * went, permanently — and the writer that would break this is an ordinary one, a founding pass or
	 * a realisation applying a move to an object that stopped existing in between.
	 *
	 * <p>A replay is still a no-op, because the replay tests run first: a region committed twice must
	 * install one history whether or not what it moved has since burned.
	 */
	@Test
	void nothingMovesAfterItIsDestroyed() {
		ArtifactRecord book = shelvedBook();
		Displacement carried = Displacement.of(book, Whereabouts.carriedBy(BEARER), 330);

		ledger.displace(carried);
		ledger.destroy(BOOK, Destruction.inPlay(FIRE), beliefs);

		assertFalse(ledger.displace(carried), "a replayed move threw rather than falling into the "
				+ "no-op, so a re-committed region now fails on anything that has since burned");

		assertThrows(IllegalStateException.class, () -> ledger.displace(Displacement.of(
				records.find(BOOK).orElseThrow(), Whereabouts.scattered(ABBEY), 350)));

		assertEquals(Whereabouts.carriedBy(BEARER), records.find(BOOK).orElseThrow().where());
		assertEquals(1, ledger.historyOf(BOOK).size());
	}

	/**
	 * <b>An object ends once.</b> The identical event twice is a replay and writes nothing; a
	 * different one is a caller that has lost track of what it already filed, and two dated accounts
	 * of one ending is a thing the reader would resolve by whichever was written last.
	 */
	@Test
	void anObjectEndsOnce() {
		censusedCrown();

		Destruction fire = Destruction.inPlay(FIRE);
		ledger.destroy(CROWN, fire, beliefs);

		Tag after = encodeRecords();

		assertEquals(Optional.of(fire), ledger.destroy(CROWN, fire, beliefs).destroyed());
		assertEquals(after, encodeRecords(), "a replayed destruction rewrote the record");

		assertThrows(IllegalStateException.class,
				() -> ledger.destroy(CROWN, Destruction.inPlay(FIRE + 10), beliefs));
		assertThrows(IllegalStateException.class,
				() -> ledger.destroy(CROWN, Destruction.byFigure(BEARER, HOLD, FIRE), beliefs));

		assertEquals(after, encodeRecords(), "a refused destruction wrote anyway");
	}

	/** An object the world never minted has no record to survive it. Loud, rather than a silent mint. */
	@Test
	void anUnrecordedObjectCannotBeDestroyed() {
		assertThrows(IllegalArgumentException.class,
				() -> ledger.destroy(CROWN, Destruction.inPlay(FIRE), beliefs));
		assertEquals(0, beliefs.size());
	}

	/**
	 * <b>A destroyed original is not laid out when its site is realised.</b> The record goes on naming
	 * the place the book was at when it burned, which is what makes it a thing that was — and a
	 * realisation that read the slot literally would put the object back in the room, intact, every
	 * time somebody walked in.
	 */
	@Test
	void aDestroyedOriginalIsNotShelvedWhenItsSiteIsRealised() {
		shelvedBook();

		assertEquals(List.of(BOOK), ledger.originalsAt(HOLD).stream().map(ArtifactRecord::id).toList(),
				"the fixture shelved nothing, so the assertion below would hold over an empty room");
		assertEquals(List.of(TEXT), ledger.originals().at(HOLD));

		ledger.destroy(BOOK, Destruction.inPlay(FIRE), beliefs);

		assertEquals(List.of(), ledger.originalsAt(HOLD), "a burned book was put back on its shelf");
		assertEquals(List.of(), ledger.originals().at(HOLD));
		assertEquals(Whereabouts.kept(HOLD), records.find(BOOK).orElseThrow().where(),
				"the slot was cleared instead, which loses where the thing was when it went");
	}

	/**
	 * <b>§7.4's asymmetry, in the type.</b> The founding is a narrator with full information and
	 * records who and where; play is a world seen from inside it and records only that it happened.
	 * The live form takes an int and nothing else, so there is no argument through which a live path
	 * could attribute one — and the third form is a place and a year with nobody named, so <em>nobody
	 * in particular, here, then</em> is expressible and an empty event is not.
	 */
	@Test
	void theLiveDoorRecordsNoHandAndNoPlace() {
		assertFalse(Destruction.inPlay(FIRE).isAttributed());
		assertEquals(Optional.empty(), Destruction.inPlay(FIRE).at(),
				"the live event names a place, which is a second answer to what the slot already says");

		assertTrue(Destruction.byFigure(BEARER, HOLD, FIRE).isAttributed());
		assertEquals(Optional.of(HOLD), Destruction.byFigure(BEARER, HOLD, FIRE).at());

		assertFalse(Destruction.atSite(HOLD, FIRE).isAttributed());
		assertEquals(Optional.of(HOLD), Destruction.atSite(HOLD, FIRE).at());
		assertEquals(FIRE, Destruction.atSite(HOLD, FIRE).year());
	}

	/**
	 * And the two rules the source has to keep: destruction is not a broadcast (§7.3), and the event
	 * carries no civilization (§7.4) — because nothing in the tree attaches one to a site or a figure,
	 * so the field would have no writer as well as no reader. Both are read as text for the reason the
	 * other scans in this package are: this sees the file the way somebody reading the diff would.
	 */
	@Test
	void theDestroyPathWritesToNoSharedPriorAndNamesNoCivilization() {
		String ledgerSource = read("ArtifactLedger.java");

		assertTrue(ledgerSource.contains("retractEverything("),
				"the destroy path files no withdrawal, or files one this scan no longer recognises");
		assertFalse(ledgerSource.contains("HolderId.common()"),
				"the ledger reaches the shared prior; destruction travels as ordinary news (§7.3)");

		assertFalse(read("Destruction.java").contains(CivId.class.getSimpleName()),
				"the event carries a civilization, which nothing in the tree can fill (§7.4)");
	}

	/**
	 * <b>A save written before AR10 still reads, and its objects all still exist.</b> That is what
	 * those files hold rather than a gap: a v8 world had no destroy path, and an item that burned in
	 * one left no trace anywhere — which is precisely the loss this version exists to stop.
	 */
	@Test
	void aVersionEightSaveLoadsWithNothingDestroyed() {
		ArtifactRecord crown = censusedCrown();

		Tag entry = ArtifactRecord.V8_CODEC.encodeStart(NbtOps.INSTANCE, crown.destroy(
				Destruction.inPlay(FIRE))).getOrThrow();

		assertFalse(keys(entry).contains("destroyed"),
				"the frozen v8 codec wrote a field v8 never had, so this test is round-tripping the "
						+ "current shape and would pass with no migration at all");

		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add(SaveFormat.VERSION_KEY, NbtOps.INSTANCE.createInt(8))
				.add("artifacts", NbtOps.INSTANCE.createList(List.of(entry).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		ArtifactRecord loaded = new ArtifactLedger(
				ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow())
				.resolve(CROWN).orElseThrow();

		assertEquals(Optional.empty(), loaded.destroyed());
		assertFalse(loaded.isDestroyed());
		assertEquals(Whereabouts.kept(HOLD), loaded.where(), "the slot v8 did record was lost");
		assertEquals(crown.census(), loaded.census());
	}

	/**
	 * The transitions that happen to an object after it ends carry the event across untouched, the
	 * same way they carry the creation. A claim filed on a thing that is gone is ordinary — people
	 * want what they cannot have — and the writer that would break this is the well-meaning one,
	 * clearing the field because the object is being written about again.
	 */
	@Test
	void everyLaterTransitionCarriesTheEventAcrossUntouched() {
		censusedCrown();

		ArtifactRecord ended = ledger.destroy(CROWN, Destruction.inPlay(FIRE), beliefs);
		Optional<Destruction> fire = ended.destroyed();

		assertEquals(fire, ended.claimedBy(Claimants.none().withFigure(SMITH)).destroyed());
		assertEquals(fire, ended.movedTo(Whereabouts.scattered(ABBEY)).destroyed());

		ledger.claim(SMITH, CROWN, ClaimKind.treasure(), 350);
		assertEquals(fire, records.find(CROWN).orElseThrow().destroyed());
		assertNotEquals(Optional.empty(), records.find(CROWN).orElseThrow().destroyed());
	}

	/** A crown kept at the hold, and the world's one written-down opinion about where it is. */
	private ArtifactRecord censusedCrown() {
		records.put(ArtifactRecord.unclaimed(CROWN, Named.thing(id("golden_helmet")),
				Optional.of(new TitleTuple(id("regalia"), 3, Binding.FALLBACK, 77L)),
				Creation.byFigure(SMITH, HOLD, CENSUS_YEAR), Whereabouts.kept(HOLD)));

		CensusPass.take(ledger);

		ArtifactRecord crown = records.find(CROWN).orElseThrow();

		assertEquals(Optional.of(new Census(HOLD, CENSUS_YEAR)), crown.census(),
				"the fixture's floor is not where the tests above think it is");

		return crown;
	}

	/** A book on the hold's shelf, uncensused: the shelf tests want a text, not a crown. */
	private ArtifactRecord shelvedBook() {
		ArtifactRecord book = ArtifactRecord.unclaimed(BOOK,
				WorkCarrier.of(TEXT, WorkCarrier.Excerpt.FIRST_VOLUME), Optional.<TitleTuple>empty(),
				Creation.byFigure(SMITH, HOLD, 290), Whereabouts.kept(HOLD));

		records.put(book);
		return book;
	}

	/** The ledger as a later load will find it, rather than as this session happens to hold it. */
	private ArtifactLedger reload() {
		return new ArtifactLedger(
				ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, encodeRecords()).getOrThrow());
	}

	private Tag encodeRecords() {
		return ArtifactLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, records).getOrThrow();
	}

	/** The field names of an encoded map, in the order it wrote them. */
	private static List<String> keys(Tag tag) {
		return NbtOps.INSTANCE.getMap(tag).getOrThrow().entries()
				.map(entry -> NbtOps.INSTANCE.getStringValue(entry.getFirst()).getOrThrow())
				.toList();
	}

	private static String read(String file) {
		Path path = Path.of("src/main/java/com/dwarfcraft/sim/artifact", file);

		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
