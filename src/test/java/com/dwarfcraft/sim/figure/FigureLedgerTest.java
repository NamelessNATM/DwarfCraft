package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.ForbiddenRegionStorage;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.region.RegionStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.UUID;

class FigureLedgerTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/**
	 * The §S2.3 contract, asserted against the case that would tempt an implementation to go
	 * looking: ids nobody minted, ids from regions this world has never generated, and ids that
	 * were never derived at all. Every one answers, none throws, none is null.
	 */
	@Test
	void resolvingAnythingAnswersWithoutFailingOrLoading() {
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(), ForbiddenRegionStorage.INSTANCE);
		Random random = new Random(SEED);

		List<FigureId> ids = new ArrayList<>();
		ids.add(FigureId.fromUuid(new UUID(0, 0)));

		for (int region = 0; region < 40; region++) {
			RegionId unvisited = RegionId.of(SEED, region, -region);

			for (int ordinal = 0; ordinal < 50; ordinal++) {
				ids.add(FigureId.of(unvisited, ordinal));
				ids.add(FigureId.fromUuid(new UUID(random.nextLong(), random.nextLong())));
			}
		}

		for (FigureId id : ids) {
			Optional<FigureView> resolved = ledger.resolve(id);

			assertNotNull(resolved, () -> "resolve returned null for " + id.display());
			assertTrue(resolved.isEmpty(), () -> "unminted " + id.display() + " resolved to a record");
			assertFalse(ledger.isRecorded(id));
		}

		assertEquals(0, ledger.size());
	}

	/**
	 * The probe is live. Without this, {@link #resolvingAnythingAnswersWithoutFailingOrLoading}
	 * would pass just as happily against a ledger wired to a storage nobody could reach.
	 */
	@Test
	void theForbiddenStorageActuallyFailsWhenSomethingTouchesIt() {
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(), ForbiddenRegionStorage.INSTANCE);

		assertThrows(AssertionFailedError.class, () -> mintInto(ledger, figure(7, OptionalInt.empty())));
	}

	@Test
	void bothShapesResolveAndNeitherPathTouchesRegionStorage() {
		CountingRegionStorage regions = new CountingRegionStorage();
		FigureLedgerData data = new FigureLedgerData();
		TombstoneLedgerData stubs = new TombstoneLedgerData();
		FigureLedger writable = new FigureLedger(data, stubs, regions);

		Figure alive = mintInto(writable, figure(1, OptionalInt.empty()));
		Figure dead = mintInto(writable, figure(2, OptionalInt.of(1140)));
		writable.strip(dead.id(), Optional.of(new Tombstone.DeathPlace(
				Identifier.withDefaultNamespace("overworld"), new BlockPos(12, 64, -30))));

		// Same records, read through a ledger that cannot reach region storage at all.
		FigureLedger reader = new FigureLedger(data, stubs, ForbiddenRegionStorage.INSTANCE);

		assertEquals(alive, reader.resolve(alive.id()).orElseThrow());
		assertTrue(reader.resolve(dead.id()).orElseThrow() instanceof Tombstone);
		assertTrue(reader.resolve(dead.id()).orElseThrow().isStripped());
		assertEquals(2, reader.size());
	}

	/** §S3.4: the debit and the mint are one call, and §S3.5: minting is idempotent per person. */
	@Test
	void mintingDebitsExactlyOncePerPerson() {
		CountingRegionStorage regions = new CountingRegionStorage();
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(), regions);

		Figure minted = mintInto(ledger, figure(1, OptionalInt.empty()));
		Figure again = mintInto(ledger, figure(1, OptionalInt.empty()));

		assertEquals(minted, again);
		assertEquals(1, regions.debits);
		assertEquals(1, ledger.size());

		// The pool debited is the one the figure's own record names, not one the caller chose.
		assertEquals(DWARF, regions.lastRace);
	}

	/**
	 * §S6.5 against real v1 bytes: a save written before figures carried a race or tallied deeds
	 * still loads, and the fields that did not exist are filled with something honest rather than
	 * guessed. Frozen — if this breaks, an existing world stopped loading.
	 */
	@Test
	void aVersionOneLedgerStillLoads() {
		CompoundTag entry = new CompoundTag();
		entry.putIntArray("id", UUIDUtil.uuidToIntArray(FigureId.of(REGION, 1).uuid()));
		entry.put("name", Name.CODEC.encodeStart(NbtOps.INSTANCE, NAME).getOrThrow());
		entry.putInt("birthYear", 1102);
		entry.putInt("deathYear", 1140);
		entry.putString("profession", "minecraft:weaponsmith");
		entry.putIntArray("homeSite", UUIDUtil.uuidToIntArray(ORIGIN.uuid()));

		entry.put("deeds", SimIdCodecs.EVENT.listOf()
				.encodeStart(NbtOps.INSTANCE, List.of(EventId.of(REGION, 11), EventId.of(REGION, 12)))
				.getOrThrow());

		ListTag figures = new ListTag();
		figures.add(entry);

		CompoundTag ledger = new CompoundTag();
		ledger.putInt("dataVersion", 1);
		ledger.put("figures", figures);

		FigureLedgerData loaded = FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, ledger).getOrThrow();
		Figure figure = loaded.entries().getFirst();

		assertEquals(FigureId.of(REGION, 1), figure.id());
		assertEquals(NAME, figure.name());
		assertEquals(1102, figure.birthYear());
		assertEquals(OptionalInt.of(1140), figure.deathYear());
		assertEquals(Optional.of(ORIGIN), figure.homeSite());

		// None of these fields existed in v1, so none is invented: the race and the cause of death
		// both say nobody wrote it down, and the two untyped deed ids survive as a count under one
		// unattributed tally.
		assertEquals(FigureCodecs.UNRECORDED_RACE, figure.race());
		assertEquals(Optional.of(FigureCodecs.UNRECORDED_CAUSE), figure.deathCause());
		assertEquals(2, figure.deeds().count(FigureCodecs.UNATTRIBUTED_DEED));
		assertEquals(2, figure.deeds().total());

		// Loading v1 does not keep writing v1 (§S6.5): the next save is stamped current.
		CompoundTag rewritten = (CompoundTag) FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, loaded)
				.getOrThrow();
		assertEquals(FigureLedgerData.DATA_VERSION, rewritten.getIntOr("dataVersion", 0));
		assertEquals(List.of(1, 2, 3, 4, 5, 6), FigureLedgerData.FORMAT.readableVersions());
	}

	/**
	 * §S3.5 is one-shot per person, and the flag enforcing it is the caller's. Arriving here with an
	 * id that was minted and later stripped means that flag was lost, so the mint says so instead of
	 * handing back a full record the ledger does not hold — and does not debit a second time.
	 */
	@Test
	void reMintingAStrippedPersonIsRefusedRatherThanChargedAgain() {
		CountingRegionStorage regions = new CountingRegionStorage();
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(), regions);
		Figure figure = mintInto(ledger, figure(1, OptionalInt.of(1140)));
		ledger.strip(figure.id(), Optional.empty());

		assertThrows(IllegalStateException.class,
				() -> mintInto(ledger, figure(1, OptionalInt.of(1140))));
		assertEquals(1, regions.debits, "a refused re-mint must not debit again");
		assertTrue(ledger.resolve(figure.id()).orElseThrow().isStripped());
	}

	/** Stripping is not deletion: the id still resolves, and re-stripping is a no-op. */
	@Test
	void aStrippedFigureStillResolves() {
		CountingRegionStorage regions = new CountingRegionStorage();
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(), regions);
		Figure figure = mintInto(ledger, figure(1, OptionalInt.of(1140)));

		Tombstone stub = ledger.strip(figure.id(), Optional.empty()).orElseThrow();

		assertEquals(figure.name(), stub.name());
		assertEquals(1, ledger.size());
		assertTrue(ledger.isRecorded(figure.id()));
		assertTrue(ledger.strip(figure.id(), Optional.empty()).isEmpty());
		assertEquals(stub, ledger.resolve(figure.id()).orElseThrow());
	}

	@Test
	void theLedgerRoundTripsAndEncodesStably() {
		CountingRegionStorage regions = new CountingRegionStorage();
		FigureLedgerData data = new FigureLedgerData();
		TombstoneLedgerData stubs = new TombstoneLedgerData();
		FigureLedger ledger = new FigureLedger(data, stubs, regions);

		for (int ordinal = 0; ordinal < 12; ordinal++) {
			mintInto(ledger, figure(ordinal, ordinal % 3 == 0 ? OptionalInt.of(1140) : OptionalInt.empty()));
		}

		ledger.strip(FigureId.of(REGION, 3), Optional.empty());

		Tag encoded = FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		Tag encodedStubs = TombstoneLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, stubs).getOrThrow();
		FigureLedgerData reloaded = FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
		TombstoneLedgerData reloadedStubs = TombstoneLedgerData.CODEC.parse(NbtOps.INSTANCE, encodedStubs)
				.getOrThrow();
		FigureLedger reader = new FigureLedger(reloaded, reloadedStubs, ForbiddenRegionStorage.INSTANCE);

		assertEquals(data.entries(), reloaded.entries());
		assertEquals(stubs.entries(), reloadedStubs.entries());
		assertEquals(encoded, FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, reloaded).getOrThrow());
		assertEquals(encodedStubs, TombstoneLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, reloadedStubs)
				.getOrThrow());
		assertEquals(12, reader.size());
		assertTrue(reader.resolve(FigureId.of(REGION, 3)).orElseThrow() instanceof Tombstone);
	}

	@Test
	void aDuplicatedIdIsRefusedRatherThanResolvedAmbiguously() {
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
				new CountingRegionStorage());
		Figure figure = mintInto(ledger, figure(1, OptionalInt.empty()));
		Tag encoded = FigureCodecs.VIEW.encodeStart(NbtOps.INSTANCE, figure).getOrThrow();

		ListTag entries = new ListTag();
		entries.add(encoded);
		entries.add(encoded);

		CompoundTag file = new CompoundTag();
		file.putInt("dataVersion", FigureLedgerData.DATA_VERSION);
		file.put("figures", entries);

		assertTrue(FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, file).error().isPresent());
	}

	/**
	 * Minting from outside {@code com.dwarfcraft.sim.profession} goes through the trigger, because
	 * outside it there is nothing else: taking a profession is the only event that makes a figure
	 * (§S3.2). These tests are about what the ledger does once a person exists, so they take the
	 * short road through the trigger rather than pretending there is another one.
	 */
	private static Figure mintInto(FigureLedger ledger, FigureDraft draft) {
		return new ProfessionMint(ledger).professionTaken(ORIGIN, draft);
	}

	private static FigureDraft figure(int ordinal, OptionalInt deathYear) {
		return new FigureDraft(FigureId.of(REGION, ordinal), NAME, DWARF, 1102, deathYear,
				deathYear.isPresent() ? Optional.of(DeathCauses.OLD_AGE) : Optional.empty(),
				Identifier.withDefaultNamespace("weaponsmith"), Optional.of(ORIGIN), Optional.empty(),
				DeedCounts.EMPTY, Genome.EMPTY);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	private static final class CountingRegionStorage implements RegionStorage {
		private int debits;
		private Identifier lastRace;

		@Override
		public void debitPopulation(SiteId site, Identifier race) {
			debits++;
			lastRace = race;
		}
	}
}
