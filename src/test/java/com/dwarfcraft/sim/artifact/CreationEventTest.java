package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.actor.ActorRosterData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.ShippedCounters;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.NotabilityFilter;
import com.dwarfcraft.sim.region.RegionCommitter;
import com.dwarfcraft.sim.region.RegionOwners;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.region.SiteDraft;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.Judgement;
import com.dwarfcraft.sim.work.SiteShelf;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * AR4: <b>every mint stamps a dated event — which object, which figure, which site, which year —
 * and the event outlives the figure it names</b> (Artifacts §3.1, §3.3, §7.4).
 *
 * <p>Three things are asserted here and they fail in different ways. <i>Exactly one</i> is mostly a
 * property of the type — the event is a slot on the record and every factory a mint can reach
 * demands one — so what these tests add is that the founding actually fills it and fills it with
 * what happened, rather than with a well-formed placeholder. <i>Attribution</i> is the half §7.4
 * says history owes and play does not, and the failure mode is quiet: a founding that credited
 * nobody would produce records that look exactly like the live path's and would read as a design
 * choice rather than as a mint that forgot. <i>Survival</i> is the one nothing else would catch —
 * the maker is the reference on this record most likely to stop resolving.
 */
class CreationEventTest {
	/** The registry the notability cut reads (§S8.1). */
	private static final Counters DECLARED = ShippedCounters.load();

	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final RegionPos POS = new RegionPos(0, 0);
	private static final RegionId REGION = POS.id(WORLD_SEED);

	private static final SiteId LIBRARY = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier MASON = id("mason");

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/** A place that keeps books, so a proxy starts on the shelf rather than in its author's hands. */
	private static final SiteShelf SHELVES = (site, year) -> 2;

	private final PopulationPoolData pools = new PopulationPoolData();
	private final FigureLedger figures = new FigureLedger(new FigureLedgerData(),
			new TombstoneLedgerData(), new PooledRegionStorage(pools));

	private final ContentLedger content = new ContentLedger(new ContentLedgerData());
	private final ArtifactLedgerData records = new ArtifactLedgerData();
	private final ArtifactLedger artifacts = new ArtifactLedger(records);

	private final RegionCommitter committer = new RegionCommitter(figures,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
			new CopyLedger(content, new CopyLedgerData()), artifacts,
			new RelationLedger(new RelationLedgerData()),
			new MarriageQueue(new MarriageQueueData()),
			new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
			NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());

	/**
	 * <b>The done criterion.</b> A founding runs, and every record it left behind says who made the
	 * thing, where, and in which year — through the ordinary pipeline, not through a mint the test
	 * called itself.
	 *
	 * <p>Asserted against the work's own account of itself rather than against a literal, so this
	 * cannot pass on an event that is merely present: a mint that stamped the pass's freeze year, or
	 * the site the book ended up at, would be caught here and by nothing else.
	 */
	@Test
	void everyRecordAFoundingMintsCarriesOneCreationEventThatSaysWhatHappened() {
		GeneratedRegion region = generate(4);

		assertEquals(4, region.works().size(), "the pass composed nothing, so this test would pass "
				+ "whether or not a mint stamped anything");
		assertEquals(4, committer.commit(region).proxiesRecorded());

		for (WrittenContent work : region.works()) {
			ArtifactRecord proxy = artifacts.objectsOf(work.id()).getFirst();
			Creation made = proxy.creation().orElseThrow(() -> new AssertionError(proxy.id().display()
					+ " was minted by a founding and has no account of how it came to be (AR4)"));

			assertEquals(work.author(), made.by(), "the creation event credits somebody other than "
					+ "the figure who wrote the work");
			assertEquals(Optional.of(work.composedAt()), made.at());
			assertEquals(work.composedYear(), made.year(), "the event is dated to something other "
					+ "than the year the thing was made");
		}
	}

	/**
	 * <b>The founding records who</b> (§7.4). Attribution is asymmetric with play, and the failure
	 * this guards against is a mint that leaves the maker empty on the grounds that the live path
	 * does — which would be a narrator with full information declining to use it.
	 */
	@Test
	void aFoundingThatKnowsTheMakerWritesTheMakerDown() {
		committer.commit(generate(3));

		for (ArtifactRecord proxy : records.entries()) {
			assertTrue(proxy.creation().orElseThrow().isAttributed(),
					proxy.id().display() + " was made by somebody the founding knew and credits "
							+ "nobody (§7.4)");
		}
	}

	/**
	 * And an anonymous act is a place and a year, not an empty event. This is the shape a pass
	 * produces when its whole vocabulary is "this place did one" — the same case
	 * {@link com.dwarfcraft.sim.work.CopyEvent#atSite} exists for — and it is distinct from the live
	 * path, which records no place either.
	 */
	@Test
	void anAnonymousFoundingActStillHasAPlaceAndAYear() {
		WrittenContent anonymous = new WrittenContent(WorkId.of(REGION, 40), Optional.empty(),
				Optional.empty(), id("manuscript"), List.of(), LIBRARY, 802, new Judgement(50));

		Creation made = WorldgenProxyMint.forWorldgen(anonymous, ArtifactId.of(REGION, 40), SHELVES)
				.record().creation().orElseThrow();

		assertFalse(made.isAttributed());
		assertEquals(Optional.of(LIBRARY), made.at());
		assertEquals(802, made.year());
	}

	/**
	 * <b>The second done criterion: the event survives its figure being culled.</b>
	 *
	 * <p>This is the shape §S7.4's cut actually produces — a figure the pass generated and the
	 * commit did not install, so nothing anywhere resolves them. §3.3's default is survive and this
	 * record type does not opt out: the id stays, the lookup fails, and a reader drops the clause.
	 * There is no repair pass to run and nothing to run it over.
	 *
	 * <p>Asserted across a save, because the reference is what has to survive rather than the object
	 * graph in this session: a maker id dropped on write would look identical until the next load.
	 */
	@Test
	void theEventOutlivesAMakerNobodyRemembers() {
		GeneratedRegion region = generate(2);
		committer.commit(region);

		WrittenContent work = region.works().getFirst();
		FigureId author = work.author().orElseThrow();

		assertFalse(figures.isRecorded(author), "the author survived the commit, so this test is "
				+ "asserting nothing about culling");
		assertEquals(Optional.empty(), figures.resolve(author));

		ArtifactRecord reloaded = reload().objectsOf(work.id()).getFirst();

		assertEquals(Optional.of(author), reloaded.creation().orElseThrow().by(),
				"the world forgot who made this when it forgot who they were (§3.3)");
	}

	/**
	 * The other shape of the same rule: a maker who <em>was</em> somebody, stripped to a tombstone.
	 * The event does not notice, and the id now resolves to a stub — which is §3.3's "a maker may be
	 * nothing but a name" reached from the other direction.
	 */
	@Test
	void theEventOutlivesAMakerStrippedToATombstone() {
		FigureId mason = FigureId.of(REGION, 900);
		committer.commit(regionHolding(mason));

		assertTrue(figures.isRecorded(mason), "the fixture installed nobody, so stripping below "
				+ "would strip nothing and the test would pass on an absence it never created");

		WrittenContent work = new WrittenContent(WorkId.of(REGION, 50), Optional.empty(),
				Optional.of(mason), id("manuscript"), List.of(), LIBRARY, 811, new Judgement(50));
		artifacts.register(WorldgenProxyMint.forWorldgen(work, ArtifactId.of(REGION, 50), SHELVES));

		assertTrue(figures.strip(mason, Optional.empty()).isPresent());

		ArtifactRecord reloaded = reload().objectsOf(work.id()).getFirst();

		assertEquals(Optional.of(mason), reloaded.creation().orElseThrow().by());
		assertTrue(figures.resolve(mason).isPresent(), "the stub went too, which is the tombstone "
				+ "ledger's business rather than this one's — but it makes the assertion above "
				+ "weaker than it reads");
	}

	/**
	 * <b>Nothing after the mint rewrites it.</b> An object that moves, is claimed and is written down
	 * by the world has had three things happen to it and still came into existence once — and the
	 * writer who would break this is the well-meaning one, restamping the event when the thing
	 * changes hands.
	 */
	@Test
	void everyLaterTransitionCarriesTheEventAcrossUntouched() {
		Creation made = Creation.byFigure(FigureId.of(REGION, 7), LIBRARY, 640);
		ArtifactRecord proxy = ArtifactRecord.unclaimed(ArtifactId.of(REGION, 60),
				com.dwarfcraft.sim.work.WorkCarrier.of(WorkId.of(REGION, 60),
						com.dwarfcraft.sim.work.WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.<TitleTuple>empty(), made, Whereabouts.kept(LIBRARY));

		records.put(proxy);
		artifacts.displace(Displacement.of(proxy, Whereabouts.carriedBy(FigureId.of(REGION, 8)), 700));

		ArtifactRecord moved = artifacts.resolve(proxy.id()).orElseThrow();

		assertEquals(Optional.of(made), moved.creation());
		assertEquals(Optional.of(made), moved.claimedBy(
				Claimants.none().withFigure(FigureId.of(REGION, 8))).creation());
		assertEquals(Optional.of(made), moved.censused(new Census(LIBRARY, 705)).creation());
	}

	/**
	 * <b>A save written before AR4 still reads, and its objects come back uncreated.</b> That is the
	 * honest reading of a file that never said: what the event would have held is on the work's
	 * content record, which a codec cannot reach, and reconstructing one from the slot would date
	 * every old object to wherever it now lies.
	 */
	@Test
	void aVersionFiveSaveLoadsWithNoCreationEvent() {
		ArtifactRecord proxy = ArtifactRecord.unclaimed(ArtifactId.of(REGION, 70),
				com.dwarfcraft.sim.work.WorkCarrier.of(WorkId.of(REGION, 70),
						com.dwarfcraft.sim.work.WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.<TitleTuple>empty(), Creation.byFigure(FigureId.of(REGION, 9), LIBRARY, 900),
				Whereabouts.kept(LIBRARY));

		Tag entry = ArtifactRecord.V5_CODEC.encodeStart(NbtOps.INSTANCE, proxy).getOrThrow();

		assertFalse(keys(entry).contains("creation"),
				"the frozen v5 codec wrote a field v5 never had, so this test is round-tripping the "
						+ "current shape and would pass with no migration at all");

		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add(SaveFormat.VERSION_KEY, NbtOps.INSTANCE.createInt(5))
				.add("artifacts", NbtOps.INSTANCE.createList(List.of(entry).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		ArtifactRecord loaded = new ArtifactLedger(
				ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow())
				.resolve(proxy.id()).orElseThrow();

		assertEquals(Optional.empty(), loaded.creation());
		assertEquals(Whereabouts.kept(LIBRARY), loaded.where(), "the slot v5 did record was lost");
	}

	/**
	 * <b>§7.4's asymmetry, as a source scan.</b> The live door takes a year and no figure, so it
	 * cannot attribute anything — and the way that stops being true is somebody adding the argument,
	 * which compiles, runs, and produces records that look better rather than wrong.
	 *
	 * <p>Read as text rather than by reflection for the reason the other scans in this package are:
	 * a signature check would pass on a mint that reached a figure some other way, and this sees the
	 * file the way a person reading the diff would.
	 */
	@Test
	void theLiveDoorHasNoWayToNameAMaker() {
		String mint = read(Path.of("src/main/java/com/dwarfcraft/sim/artifact", "ArtifactMint.java"));

		assertFalse(mint.contains("FigureId"), "the live mint can name a figure; the founding "
				+ "records who and play records only that it happened (§7.4)");
		assertTrue(mint.contains("Creation.inPlay("), "the live mint stamps no creation event, or "
				+ "stamps one this scan no longer recognises");
		assertFalse(mint.contains("Creation.byFigure(") || mint.contains("Creation.atSite("),
				"the live mint reaches a founding factory");

		// And the founding half of the same asymmetry, so this pair cannot be satisfied by a mint
		// that attributes nothing anywhere.
		assertTrue(read(Path.of("src/main/java/com/dwarfcraft/sim/artifact", "WorldgenProxyMint.java"))
				.contains("Creation.byFigure("), "no mint anywhere credits a maker (§7.4)");
	}

	/** The ledger as a later load will find it, rather than as this session happens to hold it. */
	private ArtifactLedger reload() {
		Tag saved = ArtifactLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, records).getOrThrow();
		return new ArtifactLedger(ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow());
	}

	/**
	 * A region taken through the real buffer: {@code compositions} works composed by its own scribes
	 * through the {@link com.dwarfcraft.sim.work.Library} seam, then frozen the way a worker hands
	 * one to the commit stage.
	 *
	 * <p>Its authors are figures the pass never drafted, which is the state a culled figure leaves
	 * behind: the commit installs nobody, and every one of these books outlives whoever wrote it.
	 */
	private GeneratedRegion generate(int compositions) {
		RegionScratch scratch = new RegionScratch(POS, REGION, true);
		RandomSource random = RandomSource.create(WORLD_SEED);

		for (int composed = 0; composed < compositions; composed++) {
			scratch.scope().library().compose(FigureId.of(REGION, composed), 0, LIBRARY,
					1000 + composed, random);
		}

		return scratch.freeze();
	}

	/** A region whose commit installs one figure, so that there is somebody to strip afterwards. */
	private GeneratedRegion regionHolding(FigureId figure) {
		RegionScratch scratch = new RegionScratch(POS, REGION, true);

		scratch.addSite(new SiteDraft(LIBRARY, DWARF, 20));
		scratch.addFigure(LIBRARY, FigureDraft.living(figure, NAME, DWARF, 200, MASON,
				Optional.of(LIBRARY), Genome.EMPTY));

		return scratch.freeze();
	}

	/** The field names of an encoded map, in the order it wrote them. */
	private static List<String> keys(Tag tag) {
		return NbtOps.INSTANCE.getMap(tag).getOrThrow().entries()
				.map(entry -> NbtOps.INSTANCE.getStringValue(entry.getFirst()).getOrThrow())
				.toList();
	}

	private static String read(Path path) {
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
