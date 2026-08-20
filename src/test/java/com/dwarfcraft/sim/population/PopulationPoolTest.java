package com.dwarfcraft.sim.population;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.mojang.serialization.DataResult;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;

class PopulationPoolTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);
	private static final SiteId HALL = SiteId.of(REGION, 0);
	private static final SiteId HAMLET = SiteId.of(REGION, 1);
	private static final SiteId UNKNOWN = SiteId.of(RegionId.of(SEED, 99, 99), 0);

	private static final Identifier DWARF = race("dwarf");
	private static final Identifier HUMAN = race("human");

	@Test
	void emptyPoolCostsZeroStorage() {
		PopulationPoolData data = new PopulationPoolData();

		assertFalse(data.isDirty(), "an untouched pool must not schedule a write");
		assertEquals(0, data.siteCount());

		CompoundTag encoded = encode(data);
		assertFalse(encoded.contains("sites"), "empty pool must not emit a field, got " + encoded);
		assertEquals(Set.of("dataVersion"), encoded.keySet());
	}

	/** Queries are total (§S2.3 in spirit): a site nobody established answers, it does not throw. */
	@Test
	void unestablishedSiteAnswersEveryQueryWithNothing() {
		PopulationPoolData data = new PopulationPoolData();

		assertFalse(data.isEstablished(UNKNOWN));
		assertEquals(0, data.population(UNKNOWN));
		assertEquals(0, data.base(UNKNOWN));
		assertEquals(0, data.withdrawn(UNKNOWN));
		assertEquals(Optional.empty(), data.race(UNKNOWN));
	}

	@Test
	void mutatingAnUnestablishedSiteIsRefused() {
		PopulationPoolData data = new PopulationPoolData();

		assertThrows(IllegalArgumentException.class, () -> data.credit(UNKNOWN, DWARF, 1));
		assertThrows(IllegalArgumentException.class, () -> data.debit(UNKNOWN, DWARF, 1));
		assertFalse(data.isDirty(), "a refused mutation must not schedule a write");
	}

	/**
	 * §59.5's whole finding, as a pair of assertions: one call writes the race, the headcount and
	 * the base together, and both halves of the pair are equal at birth.
	 */
	@Test
	void aFoundedSiteIsOneHeadcountOfOnePeopleAndIsBornFull() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, DWARF, 100);

		assertEquals(Optional.of(DWARF), data.race(HALL));
		assertEquals(100, data.population(HALL));
		assertEquals(100, data.base(HALL), "current and base are always equal at birth");
		assertEquals(0, data.withdrawn(HALL), "a site nobody has been drawn out of is full");
	}

	@Test
	void establishingTwiceIsRefused() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, DWARF, 40);
		data.debit(HALL, DWARF, 30);

		assertThrows(IllegalStateException.class, () -> data.establish(HALL, HUMAN, 100));
		assertEquals(10, data.population(HALL), "a refused re-establish must not reset the pool");
		assertEquals(Optional.of(DWARF), data.race(HALL));
	}

	@Test
	void populationMustBeInRange() {
		PopulationPoolData data = new PopulationPoolData();

		assertThrows(IllegalArgumentException.class, () -> data.establish(HALL, DWARF, -1));
		assertThrows(IllegalArgumentException.class,
				() -> data.establish(HALL, DWARF, PopulationPoolData.MAX_POPULATION + 1));
		assertFalse(data.isEstablished(HALL));
	}

	/**
	 * The base is the only thing that moves nothing: withdrawals lower the current count and the
	 * base stays where it was founded, which is what makes "how many have left" answerable at all.
	 */
	@Test
	void withdrawalsMoveCurrentAndNeverTheBase() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, DWARF, 100);

		data.debit(HALL, DWARF, 4);

		assertEquals(96, data.population(HALL));
		assertEquals(100, data.base(HALL), "a withdrawal moved the write-once half of the pair");
		assertEquals(4, data.withdrawn(HALL));
	}

	@Test
	void creditIsBoundedByTheBaseAndReportsWhatItAdmitted() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, DWARF, 10);
		data.debit(HALL, DWARF, 6);

		assertEquals(6, data.credit(HALL, DWARF, 6));
		assertEquals(10, data.population(HALL));
		assertEquals(0, data.credit(HALL, DWARF, 1),
				"a settlement back at what it was founded to hold admits nobody");

		// Room reappears only as people leave, and a batch that overshoots is partly turned away.
		data.debit(HALL, DWARF, 3);
		assertEquals(3, data.credit(HALL, DWARF, 9));
		assertEquals(10, data.population(HALL));
	}

	/** A site's population is one headcount with one race tag: a second people is refused. */
	@Test
	void aSecondPeopleCannotBeCreditedIntoASettlement() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, DWARF, 10);
		data.debit(HALL, DWARF, 5);

		assertThrows(IllegalArgumentException.class, () -> data.credit(HALL, HUMAN, 1));
		assertEquals(5, data.population(HALL), "a refused credit must not admit anyone");
		assertEquals(Optional.of(DWARF), data.race(HALL));
	}

	@Test
	void debitTakesPeopleOutAndOverdrawingIsRefused() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, DWARF, 3);

		// The §S3.4 shape: one person leaves the headcount as they acquire an identity.
		data.debit(HALL, DWARF, 1);
		assertEquals(2, data.population(HALL));

		assertThrows(IllegalArgumentException.class, () -> data.debit(HALL, DWARF, 3));
		assertThrows(IllegalArgumentException.class, () -> data.debit(HALL, HUMAN, 1));
		assertEquals(2, data.population(HALL), "a refused debit must not take anyone");

		// Drained to nobody, and still a settlement of dwarves: the tag outlives the last resident,
		// or the migration that refills the place could not name who lives there.
		data.debit(HALL, DWARF, 2);
		assertEquals(0, data.population(HALL));
		assertEquals(Optional.of(DWARF), data.race(HALL));
	}

	@Test
	void negativeAmountsAreRefused() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, DWARF, 40);

		assertThrows(IllegalArgumentException.class, () -> data.credit(HALL, DWARF, -1));
		assertThrows(IllegalArgumentException.class, () -> data.debit(HALL, DWARF, -1));
	}

	@Test
	void populationSurvivesRoundTrip() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, DWARF, 120);
		data.establish(HAMLET, HUMAN, 5);
		data.debit(HALL, DWARF, 61);

		assertTrue(data.isDirty(), "establishing must schedule a write");

		PopulationPoolData loaded = decode(encode(data));

		assertEquals(2, loaded.siteCount());
		assertEquals(59, loaded.population(HALL));
		assertEquals(120, loaded.base(HALL));
		assertEquals(Optional.of(DWARF), loaded.race(HALL));
		assertEquals(Optional.of(HUMAN), loaded.race(HAMLET));
		assertEquals(5, loaded.population(HAMLET));

		// A reloaded pool re-encodes to the same bytes, so an idle save does not rewrite the file.
		assertEquals(encode(data), encode(loaded));
	}

	@Test
	void encodingDoesNotDependOnInsertionOrder() {
		PopulationPoolData one = new PopulationPoolData();
		one.establish(HALL, DWARF, 50);
		one.establish(HAMLET, HUMAN, 50);

		PopulationPoolData other = new PopulationPoolData();
		other.establish(HAMLET, HUMAN, 50);
		other.establish(HALL, DWARF, 50);

		assertEquals(encode(one), encode(other));
	}

	/**
	 * A world saved by the previous build loads (§S6.5). v1 stored a capacity and a list of per-race
	 * headcounts; the capacity is the base, and the one race in the list is the tag.
	 */
	@Test
	void aVersionOneWorldLoadsAsOneHeadcountWithOneRaceTag() {
		PopulationPoolData loaded = decode(saveV1(
				poolV1(HALL, 120, headcountV1(DWARF, 59)),
				poolV1(HAMLET, 5)));

		assertEquals(2, loaded.siteCount());
		assertEquals(120, loaded.base(HALL));
		assertEquals(59, loaded.population(HALL));
		assertEquals(Optional.of(DWARF), loaded.race(HALL));

		// v1 dropped a race entry when its count reached zero, so a settlement whose every resident
		// had been named arrives with no tag in the bytes at all. It is still an established site.
		assertTrue(loaded.isEstablished(HAMLET));
		assertEquals(5, loaded.base(HAMLET));
		assertEquals(0, loaded.population(HAMLET));
		assertEquals(Optional.empty(), loaded.race(HAMLET));

		// And it upgrades by being played: the first save after the update writes v2.
		assertEquals(PopulationPoolData.DATA_VERSION, encode(loaded).getIntOr("dataVersion", 0));
	}

	/**
	 * The one v1 shape that cannot be migrated. No pass in any build wrote a two-race settlement, and
	 * folding one into a single tag would delete a village's worth of people, so it is refused loudly
	 * rather than silently halved.
	 */
	@Test
	void aVersionOneSiteHoldingTwoRacesIsRefused() {
		assertTrue(parse(saveV1(poolV1(HALL, 10, headcountV1(DWARF, 3), headcountV1(HUMAN, 4))))
				.isError(), "a two-race settlement must not migrate silently");
	}

	@Test
	void corruptOrUnknownSavesAreRejected() {
		assertTrue(parse(save(pool(HALL, DWARF, 10, 1), pool(HALL, DWARF, 10, 1))).isError(),
				"two pools for one site must not load silently");
		assertTrue(parse(save(pool(HALL, DWARF, 10, 11))).isError(),
				"a pool over its base must not load silently");
		assertTrue(parse(save(pool(HALL, DWARF, 10, -1))).isError(),
				"a negative headcount must not load silently");
		assertTrue(parse(save(pool(HALL, null, 10, 4))).isError(),
				"people of no race must not load silently");
		assertTrue(parse(save(pool(HALL, DWARF, -1, 0))).isError(),
				"a negative base must not load silently");

		CompoundTag fromTheFuture = encode(new PopulationPoolData());
		fromTheFuture.putInt("dataVersion", PopulationPoolData.DATA_VERSION + 1);
		assertTrue(parse(fromTheFuture).isError(), "an unmigratable version must not load silently");
	}

	private record StoredPool(SiteId site, Identifier race, int base, int current) {
	}

	private record StoredHeadcountV1(Identifier race, int count) {
	}

	private record StoredPoolV1(SiteId site, int capacity, StoredHeadcountV1... races) {
	}

	private static StoredPool pool(SiteId site, Identifier race, int base, int current) {
		return new StoredPool(site, race, base, current);
	}

	private static StoredHeadcountV1 headcountV1(Identifier race, int count) {
		return new StoredHeadcountV1(race, count);
	}

	private static StoredPoolV1 poolV1(SiteId site, int capacity, StoredHeadcountV1... races) {
		return new StoredPoolV1(site, capacity, races);
	}

	/** A save file built by hand, so the validators are tested against bytes and not against setters. */
	private static CompoundTag save(StoredPool... pools) {
		ListTag list = new ListTag();

		for (StoredPool pool : pools) {
			CompoundTag entry = new CompoundTag();
			entry.putIntArray("site", UUIDUtil.uuidToIntArray(pool.site().uuid()));
			entry.putInt("base", pool.base());
			entry.putInt("current", pool.current());

			if (pool.race() != null) {
				entry.putString("race", pool.race().toString());
			}

			list.add(entry);
		}

		CompoundTag tag = encode(new PopulationPoolData());
		tag.put("sites", list);
		return tag;
	}

	/** The previous build's bytes, written the way it wrote them. */
	private static CompoundTag saveV1(StoredPoolV1... pools) {
		ListTag list = new ListTag();

		for (StoredPoolV1 pool : pools) {
			CompoundTag entry = new CompoundTag();
			entry.putIntArray("site", UUIDUtil.uuidToIntArray(pool.site().uuid()));
			entry.putInt("capacity", pool.capacity());

			ListTag races = new ListTag();

			for (StoredHeadcountV1 headcount : pool.races()) {
				CompoundTag counted = new CompoundTag();
				counted.putString("race", headcount.race().toString());
				counted.putInt("count", headcount.count());
				races.add(counted);
			}

			if (!races.isEmpty()) {
				entry.put("races", races);
			}

			list.add(entry);
		}

		CompoundTag tag = new CompoundTag();
		tag.putInt("dataVersion", 1);
		tag.put("sites", list);
		return tag;
	}

	private static Identifier race(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	private static CompoundTag encode(PopulationPoolData data) {
		return (CompoundTag) PopulationPoolData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}

	private static DataResult<PopulationPoolData> parse(CompoundTag tag) {
		return PopulationPoolData.CODEC.parse(NbtOps.INSTANCE, tag);
	}

	private static PopulationPoolData decode(CompoundTag tag) {
		return parse(tag).getOrThrow();
	}
}
