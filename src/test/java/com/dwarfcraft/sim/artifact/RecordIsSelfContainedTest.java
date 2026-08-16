package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Artifacts §3.1: <b>the record is a self-contained world fact.</b> Who claims it is three lists of
 * bare ids, where the world thinks it is is a frozen snapshot beside the live slot, and the only
 * pointer out of the whole thing is the item it names.
 *
 * <p>What is tested here is the part that a compiler and a running world both miss. The blocks
 * survive a save or every claim in the world is dropped on the next load; a save written before they
 * existed still reads; and the absence of a claimant pointer is checked by reading the source,
 * because a pointer added later would compile, run, and pass every behavioural test right up until
 * a region dropped its claimant side and took a record's meaning with it (Artifacts §3.2).
 */
class RecordIsSelfContainedTest {
	private static final long WORLD_SEED = 0x0FED_CBA9_8765_4321L;
	private static final RegionId REGION = new RegionPos(1, -2).id(WORLD_SEED);

	private static final ArtifactId CROWN = ArtifactId.of(REGION, 0);
	private static final SiteId HOLD = SiteId.of(REGION, 0);
	private static final SiteId RUIN = SiteId.of(REGION, 7);
	private static final CivId MOUNTAINHOMES = CivId.of(WORLD_SEED, 0);
	private static final FigureId HEAD = FigureId.of(REGION, 11);
	private static final FigureId THIEF = FigureId.of(REGION, 12);

	/**
	 * <b>The round trip that AR1 is for.</b> A record with all three claimant kinds filed against it
	 * and a census taken, through the ledger's codec and back, resolved by id on the far side.
	 *
	 * <p>Everything is asserted through {@link ArtifactLedger#resolve}, not through the data's own
	 * entry list: the registry resolving by id is the contract callers have, and a table that
	 * survived a save under a key nothing could look it up by would pass a weaker test.
	 */
	@Test
	void aClaimedAndCensusedRecordSurvivesTheSave() {
		ArtifactLedgerData data = new ArtifactLedgerData();
		ArtifactRecord crown = record(Whereabouts.carriedBy(THIEF))
				.claimedBy(Claimants.none()
						.withCivilization(MOUNTAINHOMES)
						.withFamily(HEAD)
						.withFigure(THIEF))
				.censused(new Census(RUIN, 112));

		data.put(crown);

		ArtifactLedger reloaded = new ArtifactLedger(
				ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, encode(data)).getOrThrow());

		ArtifactRecord loaded = reloaded.resolve(CROWN).orElseThrow();

		assertEquals(crown, loaded, "a record did not come back as it went in");
		assertEquals(List.of(MOUNTAINHOMES), loaded.claims().civilizations());
		assertEquals(List.of(HEAD), loaded.claims().families());
		assertEquals(List.of(THIEF), loaded.claims().figures());
		assertEquals(Optional.of(new Census(RUIN, 112)), loaded.census());

		// And the live slot is still the live slot: truth and belief disagree across the save, which
		// is the state the whole belief layer exists to hold (Artifacts §6.1).
		assertEquals(Whereabouts.carriedBy(THIEF), loaded.where());
	}

	/** Absence round-trips too, and it is the common case: most named objects are wanted by nobody. */
	@Test
	void anUnclaimedRecordCostsNothingAndComesBackUnclaimed() {
		ArtifactRecord bare = record(Whereabouts.kept(HOLD));
		Tag encoded = ArtifactRecord.CODEC.encodeStart(NbtOps.INSTANCE, bare).getOrThrow();

		assertEquals(bare, ArtifactRecord.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());

		// Defaulted away rather than written empty. Two empty blocks per entry is a save that grows
		// for the state everything is minted in.
		assertTrue(!keys(encoded).contains("claims"), "an unclaimed record wrote a claims block");
		assertTrue(!keys(encoded).contains("census"), "an uncensused record wrote a census block");
	}

	/**
	 * <b>A save written before either block existed still reads.</b> It comes back unclaimed and
	 * uncensused, which is the honest reading: a v3 world had no way to file a claim and never took a
	 * census, so there is nothing to reconstruct and nothing to invent.
	 */
	@Test
	void aVersionThreeSaveLoadsUnclaimedAndUncensused() {
		Tag entry = ArtifactRecord.V3_CODEC
				.encodeStart(NbtOps.INSTANCE, record(Whereabouts.kept(HOLD))).getOrThrow();

		assertTrue(!keys(entry).contains("claims"), "the frozen v3 codec wrote a field v3 never had");

		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add(SaveFormat.VERSION_KEY, NbtOps.INSTANCE.createInt(3))
				.add("artifacts", NbtOps.INSTANCE.createList(List.of(entry).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		ArtifactRecord loaded = new ArtifactLedger(
				ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow())
				.resolve(CROWN).orElseThrow();

		assertEquals(Claimants.none(), loaded.claims());
		assertEquals(Optional.empty(), loaded.census());
		assertEquals(Whereabouts.kept(HOLD), loaded.where(), "the slot v3 did record was not carried over");
	}

	/**
	 * Claiming is a set operation on both sides: a civilization that files the same claim twice wants
	 * the thing once, and an unchanged set encodes to identical bytes however it was assembled.
	 */
	@Test
	void claimantsAreASetAndEncodeInOneOrder() {
		Claimants twice = Claimants.none().withCivilization(MOUNTAINHOMES).withCivilization(MOUNTAINHOMES);

		assertEquals(1, twice.size());
		assertEquals(Claimants.none().withCivilization(MOUNTAINHOMES), twice);

		Claimants oneWay = Claimants.none().withFigure(THIEF).withFigure(HEAD);
		Claimants theOther = Claimants.none().withFigure(HEAD).withFigure(THIEF);

		assertEquals(oneWay, theOther, "claimant order leaked into the value");
		assertEquals(encode(oneWay), encode(theOther), "claimant order leaked into the save");
	}

	/**
	 * A hand-edited save carrying a duplicate is repaired on read rather than trusted, in the same
	 * place and for the same reason quality is re-clamped there (Artifacts §11.1): our saves are
	 * long-lived and player-editable, and a repeated id is not a state anything in the code produces.
	 */
	@Test
	void aDuplicateInAFileIsCollapsedOnRead() {
		Tag hand = NbtOps.INSTANCE.mapBuilder()
				.add("figures", NbtOps.INSTANCE.createList(Stream.of(encode(THIEF), encode(THIEF))))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		assertEquals(Claimants.none().withFigure(THIEF),
				Claimants.CODEC.parse(NbtOps.INSTANCE, hand).getOrThrow());
	}

	/**
	 * <b>The census is written once</b> (Artifacts §6.1). It is the floor every knower's belief is
	 * composed over, so a second write would move the floor under everyone at once — and the caller
	 * that would make that mistake is a well-meaning one, refreshing the snapshot when the object
	 * moves, which is exactly the distance the system exists to hold open.
	 */
	@Test
	void theCensusCannotBeTakenTwice() {
		ArtifactRecord censused = record(Whereabouts.kept(HOLD)).censused(new Census(HOLD, 100));

		assertThrows(IllegalStateException.class, () -> censused.censused(new Census(RUIN, 140)));
	}

	/** And a move touches neither block: nobody wrote down that it happened, and nobody stopped wanting it. */
	@Test
	void movingAThingChangesNothingAnyoneBelievesOrWants() {
		ArtifactRecord held = record(Whereabouts.kept(HOLD))
				.claimedBy(Claimants.none().withCivilization(MOUNTAINHOMES))
				.censused(new Census(HOLD, 100));

		ArtifactRecord taken = held.movedTo(Whereabouts.carriedBy(THIEF));

		assertEquals(held.claims(), taken.claims());
		assertEquals(held.census(), taken.census());
		assertEquals(Whereabouts.carriedBy(THIEF), taken.where());
	}

	/**
	 * <b>The absence of a claimant pointer, made unbuildable rather than forbidden.</b> {@link
	 * Claimants} may name id types and nothing else from the simulation, so there is no field on it
	 * that could hold a civilization, a family or a figure and no rule anyone has to remember.
	 *
	 * <p>This is a source scan because the failure it catches is invisible at runtime: a resolved
	 * claimant cached on the record would answer every question correctly in the session that built
	 * it, and would only go wrong once a region dropped and rebuilt its claimant side — at which
	 * point the record means something it did not mean before, which is the property Artifacts §3.2
	 * says the whole system rests on.
	 */
	@Test
	void theClaimantBlockCanNameNothingButIds() {
		Set<String> imported = simulationImportsOf(Path.of("src/main/java/com/dwarfcraft/sim/artifact",
				"Claimants.java"));

		assertEquals(Set.of("com.dwarfcraft.sim.id"), imported,
				"the claimant block reaches outside the id package; a claim is a bare id on both "
						+ "sides, and a resolved claimant here is a pointer a region can invalidate "
						+ "(Artifacts §3.2)");
	}

	/** The same rule for the belief snapshot: a place it thinks something is, by id, never a site. */
	@Test
	void theCensusBlockCanNameNothingButIds() {
		Set<String> imported = simulationImportsOf(Path.of("src/main/java/com/dwarfcraft/sim/artifact",
				"Census.java"));

		assertEquals(Set.of("com.dwarfcraft.sim.id"), imported,
				"the census block reaches outside the id package; a site that unrealises would take "
						+ "the world's memory of where a thing was with it");
	}

	/**
	 * And the same rule for the creation event, where it is the one that matters most: the maker is
	 * the reference this record is most likely to outlive (Artifacts §3.3). A resolved figure cached
	 * here would answer correctly right up until the notability cut dropped them, and would then be
	 * holding a dead object rather than an id that resolves to a tombstone.
	 */
	@Test
	void theCreationEventCanNameNothingButIds() {
		Set<String> imported = simulationImportsOf(Path.of("src/main/java/com/dwarfcraft/sim/artifact",
				"Creation.java"));

		assertEquals(Set.of("com.dwarfcraft.sim.id"), imported,
				"the creation event reaches outside the id package; a maker resolved here is a "
						+ "pointer to somebody the world is allowed to forget (Artifacts §3.3)");
	}

	/** Which {@code com.dwarfcraft} packages a source file imports from, by package name. */
	private static Set<String> simulationImportsOf(Path source) {
		Matcher imports = Pattern.compile("import (com\\.dwarfcraft\\.[\\w.]+)\\.\\w+;").matcher(read(source));
		Set<String> packages = new TreeSet<>();

		while (imports.find()) {
			packages.add(imports.group(1));
		}

		assertTrue(!packages.isEmpty(), "nothing matched in " + source + "; the scan is looking in "
				+ "the wrong place and would pass whatever the file imported");
		return packages;
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}

	/** The field names of an encoded map, in the order it wrote them. */
	private static List<String> keys(Tag tag) {
		return NbtOps.INSTANCE.getMap(tag).getOrThrow().entries()
				.map(entry -> NbtOps.INSTANCE.getStringValue(entry.getFirst()).getOrThrow())
				.toList();
	}

	private static Tag encode(ArtifactLedgerData data) {
		return ArtifactLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}

	private static Tag encode(Claimants claimants) {
		return Claimants.CODEC.encodeStart(NbtOps.INSTANCE, claimants).getOrThrow();
	}

	private static Tag encode(FigureId figure) {
		return SimIdCodecs.FIGURE.encodeStart(NbtOps.INSTANCE, figure).getOrThrow();
	}

	private static ArtifactRecord record(Whereabouts where) {
		return ArtifactRecord.unclaimed(CROWN,
				WorkCarrier.of(WorkId.of(REGION, 0), WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.<TitleTuple>empty(), Creation.byFigure(HEAD, HOLD, 100), where);
	}
}
