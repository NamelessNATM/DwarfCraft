package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.Judgement;
import com.dwarfcraft.sim.work.SiteShelf;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Artifacts §5.1 and §5.2: <b>a locatable object is at a site or on a person, and a thing at a site
 * carries one flag saying which of the two things last happened to it.</b>
 *
 * <p>The partition is asked of the producers rather than restated here, the way
 * {@link ClaimPartitionTest} asks §4.1's. A test naming the states and counting them would pass
 * unchanged the day a fourth arrived through a factory nobody added to the list, so what is checked
 * is what the sealed type permits, what its factories build, what its tags write, and which files
 * are allowed to write which — those have to be the same answer.
 *
 * <p><b>Three states, not two, and the third is deliberate.</b> §5.1's two are what a <em>placement
 * writer</em> may produce; {@link Whereabouts#nowhere()} is the reading of a save that predates the
 * slot and of a holder who lived at no site (§2.4), and it is asserted below to have no writer
 * outside those two places. Being lost is not a third way to be somewhere.
 *
 * <p><b>The flag has no reader yet</b> — nothing realises a site — so what is exercised here is its
 * production, both ways, and the fact that the difference survives a save. That is the whole of why
 * it exists now rather than with its consumer: an entry written without it cannot be worked out
 * afterwards, as the migration case below is the standing proof of.
 */
class PlacementFlagTest {
	private static final long WORLD_SEED = 0x0BAD_F00D_1234_5678L;
	private static final RegionId REGION = new RegionPos(2, -3).id(WORLD_SEED);

	private static final SiteId ABBEY = SiteId.of(REGION, 0);
	private static final SiteId HAMLET = SiteId.of(REGION, 1);
	private static final FigureId SCHOLAR = FigureId.of(REGION, 0);

	/** A place that keeps books, so the mint has somewhere to shelve one. */
	private static final SiteShelf SHELVES = (site, year) -> 2;

	/** Every state anything builds, built the only ways anything builds one. */
	private static final List<Whereabouts> PRODUCED = List.of(
			Whereabouts.kept(ABBEY),
			Whereabouts.scattered(ABBEY),
			Whereabouts.carriedBy(SCHOLAR),
			Whereabouts.nowhere());

	/**
	 * <b>The states tile exactly: every one has a factory, every factory lands in one of them, and
	 * every one is tagged apart on disk.</b> A case with no factory could never be built; a case with
	 * no tag would encode as whatever its neighbour did; and two factories landing in one case would
	 * be a state the world can reach by two names and distinguish by none.
	 */
	@Test
	void theStatesTileExactly() {
		Set<Class<?>> permitted = Set.of(Whereabouts.class.getPermittedSubclasses());
		Set<Class<?>> built = new LinkedHashSet<>();
		Set<Whereabouts.Kind> tagged = new LinkedHashSet<>();

		for (Whereabouts where : PRODUCED) {
			built.add(where.getClass());
			tagged.add(where.kind());
		}

		assertEquals(permitted, built, "a permitted state has no factory, or the other way round");
		assertEquals(Set.of(Whereabouts.Kind.values()), tagged, "a tag names no state, or a state no tag");

		// And the two placements are one state with a flag, not two states: the same case, told apart
		// by the flag alone. A reader switching over the kind must not think it has covered them.
		assertEquals(Whereabouts.Kind.AT_SITE, Whereabouts.kept(ABBEY).kind());
		assertEquals(Whereabouts.Kind.AT_SITE, Whereabouts.scattered(ABBEY).kind());
		assertNotEquals(Whereabouts.kept(ABBEY), Whereabouts.scattered(ABBEY));
	}

	/**
	 * <b>Only a thing at a site can be scattered, and nothing carried or lost can be.</b> This is the
	 * property that made the flag a component of the state rather than a field beside it (§5.2):
	 * <em>carried and scattered</em> is not a state anything has to refuse, because it cannot be
	 * written down.
	 */
	@Test
	void onlyAThingAtASiteCarriesTheFlag() {
		assertTrue(Whereabouts.scattered(ABBEY).isScattered());
		assertFalse(Whereabouts.kept(ABBEY).isScattered());
		assertFalse(Whereabouts.carriedBy(SCHOLAR).isScattered());
		assertFalse(Whereabouts.nowhere().isScattered());

		assertEquals(2, Whereabouts.Placement.values().length,
				"the flag grew a third value; it answers a question with two answers (§5.2)");

		// The flag is on the file, under its own key, and only where there is a site to qualify.
		assertEquals(List.of("site", "placement"), keys(where(Whereabouts.kept(ABBEY))));
		assertEquals(List.of("site", "placement"), keys(where(Whereabouts.scattered(ABBEY))));
		assertEquals(List.of("holder"), keys(where(Whereabouts.carriedBy(SCHOLAR))));

		assertEquals("kept", placement(Whereabouts.kept(ABBEY)));
		assertEquals("scattered", placement(Whereabouts.scattered(ABBEY)));
	}

	/** And both survive a save, or the difference would last exactly one session. */
	@Test
	void bothPlacementsRoundTripThroughNbt() {
		for (Whereabouts where : PRODUCED) {
			assertEquals(where, Whereabouts.CODEC
					.parse(NbtOps.INSTANCE, Whereabouts.CODEC.encodeStart(NbtOps.INSTANCE, where)
							.getOrThrow()).getOrThrow(),
					where + " did not survive a save");
		}
	}

	/**
	 * <b>The two rewrites are written by disjoint sets of callers</b> (§5.2), asked of the source. The
	 * mint puts a book in a place that keeps books and raises the flag for nothing; a death puts one
	 * where somebody fell and lowers it for nothing. That is what makes the flag a state machine
	 * rather than a field two writers both guess at.
	 *
	 * <p>The ledger's own table is the third name on the raising side and is not a placement writer at
	 * all: it is the reader for saves written before the flag existed, and it raises the flag for the
	 * rows that prove a death (see {@code ArtifactLedgerData}). Listed rather than exempted, because
	 * "a migration" is exactly what a second real writer would call itself.
	 *
	 * <p><b>The raising side grew by one, and the addition is a mint</b> (Artifacts §8.1). Copying
	 * makes an object, and the place that copied a book keeps it — so {@code CopyMint} shelves what it
	 * mints for the same reason the proxy mint does, and it raises the flag for nothing, which is the
	 * property this side of the scan is actually about. What would break the state machine is a
	 * <em>second</em> writer of an object that already exists; both names here write the slot once, at
	 * the moment the object comes into being, and never again.
	 *
	 * <p><b>The scattering side moved file and did not grow</b> (Artifacts §5.4). The pass now has
	 * three movers rather than one, and they live in {@code Movers} — which is what keeps this scan
	 * meaningful at the granularity it asks the question at: the other two write
	 * {@link Whereabouts#carriedBy}, so a file naming both rewrites would have made the two sets
	 * overlap and the disjointness would have become a claim about lines rather than about callers.
	 */
	@Test
	void theTwoRewritesHaveDisjointWriters() {
		assertEquals(Set.of("Movers.java", "ArtifactLedgerData.java"),
				SourceScan.filesMatching(Pattern.compile("Whereabouts\\.scattered\\(|::scattered")),
				"something other than a death scatters an object; §5.2's flag is a state machine, and "
						+ "a second raiser is how it stops being one");

		assertEquals(Set.of("WorldgenProxyMint.java", "CopyMint.java"),
				SourceScan.filesMatching(Pattern.compile("Whereabouts\\.kept\\(|::kept")),
				"something other than the two mints puts an object into a place's keeping");
	}

	/**
	 * <b>The done criterion: an object placed both ways, through the two writers, comes back saying
	 * which happened.</b> One book shelved by the mint at a place that keeps books, one moved to a
	 * site by the ledger the way a death moves it — the first is kept, the second is scattered, and
	 * both are still at their site for a realisation to have to place.
	 *
	 * <p>The founding-scale half of this runs where a real pass does:
	 * {@code DeathDisplacesTest.aCarriedWorkFollowsItsHolderToWhereTheyDied} asserts that the pass's
	 * own grave is scattered, which is the writer this only calls.
	 */
	@Test
	void anObjectPlacedBothWaysRecordsWhichHappened() {
		ArtifactLedgerData data = new ArtifactLedgerData();
		ArtifactLedger ledger = new ArtifactLedger(data);

		ArtifactId shelved = ArtifactId.of(REGION, 0);
		ArtifactId dropped = ArtifactId.of(REGION, 1);

		ledger.register(WorldgenProxyMint.forWorldgen(work(0, ABBEY), shelved, SHELVES));
		data.put(record(dropped, 1, Whereabouts.carriedBy(SCHOLAR)));

		assertFalse(ledger.resolve(shelved).orElseThrow().where().isScattered(),
				"the mint scattered a book across a library that had a shelf for it");

		assertTrue(ledger.displace(new Displacement(dropped, Whereabouts.carriedBy(SCHOLAR),
				Whereabouts.scattered(HAMLET), 1043)));

		Whereabouts grave = ledger.resolve(dropped).orElseThrow().where();

		assertEquals(Whereabouts.scattered(HAMLET), grave);
		assertTrue(grave.isScattered(), "a book its holder died carrying was put away by nobody");

		// Both are at a site, so both are a realisation's problem; the flag says how, not whether.
		assertEquals(List.of(shelved), ids(ledger.originalsAt(ABBEY)));
		assertEquals(List.of(dropped), ids(ledger.originalsAt(HAMLET)));

		// And the flag is a slot like the one it rides on: found and put away, it clears.
		data.put(ledger.resolve(dropped).orElseThrow().movedTo(Whereabouts.kept(HAMLET)));
		assertFalse(ledger.resolve(dropped).orElseThrow().where().isScattered());
	}

	/**
	 * <b>A save from before the flag reads its deaths as scattered and everything else as kept</b>,
	 * which is the one migration in this file that is evidence rather than a default. A v7 entry says
	 * a book is at a hold; the row that put it there says a man died carrying it in, and in every
	 * version this reads a displacement to a site is a death (§5.4). A book with no row is where the
	 * mint shelved it.
	 */
	@Test
	void aSaveFromBeforeTheFlagReadsItsDeathsAsScattered() {
		ArtifactId shelved = ArtifactId.of(REGION, 0);
		ArtifactId dropped = ArtifactId.of(REGION, 1);

		// The old shape: both at a site, because that is all a v7 file could say about either.
		Tag stayed = ArtifactRecord.V7_CODEC
				.encodeStart(NbtOps.INSTANCE, record(shelved, 0, Whereabouts.kept(ABBEY))).getOrThrow();
		Tag fell = ArtifactRecord.V7_CODEC
				.encodeStart(NbtOps.INSTANCE, record(dropped, 1, Whereabouts.kept(HAMLET))).getOrThrow();

		assertFalse(keys(field(stayed, "where")).contains("placement"),
				"the frozen v7 codec wrote a field v7 never had");

		Displacement death = new Displacement(dropped, Whereabouts.carriedBy(SCHOLAR),
				Whereabouts.kept(HAMLET), 1043);

		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add(SaveFormat.VERSION_KEY, NbtOps.INSTANCE.createInt(7))
				.add("artifacts", NbtOps.INSTANCE.createList(List.of(stayed, fell).stream()))
				.add("displacements", NbtOps.INSTANCE.createList(List.of(
						Displacement.V7_CODEC.encodeStart(NbtOps.INSTANCE, death).getOrThrow()).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		ArtifactLedgerData loaded = ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow();
		ArtifactLedger ledger = new ArtifactLedger(loaded);

		assertEquals(Whereabouts.kept(ABBEY), ledger.resolve(shelved).orElseThrow().where(),
				"a book nothing ever moved was read as lying on the abbey floor");
		assertEquals(Whereabouts.scattered(HAMLET), ledger.resolve(dropped).orElseThrow().where(),
				"a book a death put at a hold was read as having been shelved there");

		// Both halves, or the history would contradict the present it produced.
		assertEquals(List.of(new Displacement(dropped, Whereabouts.carriedBy(SCHOLAR),
				Whereabouts.scattered(HAMLET), 1043)), ledger.historyOf(dropped));

		// And the world writes the flag back out the first time it saves.
		assertEquals(10, ArtifactLedgerData.FORMAT.writeVersion());
		assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10),
				ArtifactLedgerData.FORMAT.readableVersions());

		ArtifactLedgerData resaved = ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE,
				ArtifactLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow()).getOrThrow();

		assertEquals(loaded.entries(), resaved.entries());
		assertEquals(loaded.displacements(), resaved.displacements());
	}

	private static List<ArtifactId> ids(List<ArtifactRecord> records) {
		return records.stream().map(ArtifactRecord::id).toList();
	}

	/** The encoded slot, as the record writes it. */
	private static Tag where(Whereabouts location) {
		return Whereabouts.CODEC.encodeStart(NbtOps.INSTANCE, location).getOrThrow();
	}

	private static String placement(Whereabouts location) {
		return NbtOps.INSTANCE.getStringValue(field(where(location), "placement")).getOrThrow();
	}

	private static Tag field(Tag tag, String key) {
		return NbtOps.INSTANCE.getMap(tag).getOrThrow().get(key);
	}

	/** The field names of an encoded map, in the order it wrote them, minus the state's own tag. */
	private static List<String> keys(Tag tag) {
		return NbtOps.INSTANCE.getMap(tag).getOrThrow().entries()
				.map(entry -> NbtOps.INSTANCE.getStringValue(entry.getFirst()).getOrThrow())
				.filter(key -> !key.equals("kind"))
				.toList();
	}

	/** The work is named per record: two entries proxying one work is a book with two places to be. */
	private static ArtifactRecord record(ArtifactId id, int work, Whereabouts where) {
		return ArtifactRecord.unclaimed(id,
				WorkCarrier.of(WorkId.of(REGION, work), WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.<TitleTuple>empty(), Creation.byFigure(SCHOLAR, ABBEY, 1000), where);
	}

	private static WrittenContent work(int ordinal, SiteId composedAt) {
		return new WrittenContent(WorkId.of(REGION, ordinal), Optional.empty(),
				Optional.of(SCHOLAR), Identifier.fromNamespaceAndPath("dwarfcraft", "manuscript"),
				List.of(), composedAt, 1000, new Judgement(50));
	}
}
