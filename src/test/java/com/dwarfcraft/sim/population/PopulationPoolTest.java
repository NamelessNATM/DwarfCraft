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

import java.util.List;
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
		assertEquals(0, data.count(UNKNOWN, DWARF));
		assertEquals(0, data.occupancy(UNKNOWN));
		assertEquals(0, data.capacity(UNKNOWN));
		assertEquals(0, data.headroom(UNKNOWN));
		assertEquals(List.of(), data.races(UNKNOWN));
	}

	@Test
	void mutatingAnUnestablishedSiteIsRefused() {
		PopulationPoolData data = new PopulationPoolData();

		assertThrows(IllegalArgumentException.class, () -> data.credit(UNKNOWN, DWARF, 1));
		assertThrows(IllegalArgumentException.class, () -> data.debit(UNKNOWN, DWARF, 1));
		assertThrows(IllegalArgumentException.class, () -> data.setCapacity(UNKNOWN, 10));
		assertFalse(data.isDirty(), "a refused mutation must not schedule a write");
	}

	@Test
	void establishingTwiceIsRefused() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, 40);
		data.credit(HALL, DWARF, 10);

		assertThrows(IllegalStateException.class, () -> data.establish(HALL, 100));
		assertEquals(10, data.count(HALL, DWARF), "a refused re-establish must not clear the pool");
	}

	@Test
	void capacityMustBeInRange() {
		PopulationPoolData data = new PopulationPoolData();

		assertThrows(IllegalArgumentException.class, () -> data.establish(HALL, -1));
		assertThrows(IllegalArgumentException.class,
				() -> data.establish(HALL, PopulationPoolData.MAX_CAPACITY + 1));
		assertFalse(data.isEstablished(HALL));
	}

	@Test
	void creditIsBoundedByCapacityAndReportsWhatItAdmitted() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, 10);

		assertEquals(6, data.credit(HALL, DWARF, 6));
		assertEquals(4, data.headroom(HALL));

		// The site runs out of room mid-batch: four are admitted, two are turned away.
		assertEquals(4, data.credit(HALL, HUMAN, 6));
		assertEquals(0, data.headroom(HALL));
		assertEquals(0, data.credit(HALL, HUMAN, 1), "a full site admits nobody");

		assertEquals(6, data.count(HALL, DWARF));
		assertEquals(4, data.count(HALL, HUMAN));
		assertEquals(10, data.occupancy(HALL));
		assertEquals(List.of(DWARF, HUMAN), data.races(HALL));
	}

	@Test
	void debitTakesPeopleOutAndOverdrawingIsRefused() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, 40);
		data.credit(HALL, DWARF, 3);

		// The §S3.4 shape: one person leaves the headcount as they acquire an identity.
		data.debit(HALL, DWARF, 1);
		assertEquals(2, data.count(HALL, DWARF));
		assertEquals(2, data.occupancy(HALL));

		assertThrows(IllegalArgumentException.class, () -> data.debit(HALL, DWARF, 3));
		assertThrows(IllegalArgumentException.class, () -> data.debit(HALL, HUMAN, 1));
		assertEquals(2, data.count(HALL, DWARF), "a refused debit must not take anyone");

		data.debit(HALL, DWARF, 2);
		assertEquals(0, data.occupancy(HALL));
		assertEquals(List.of(), data.races(HALL), "a race with nobody left is not present");
	}

	@Test
	void negativeAmountsAreRefused() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, 40);

		assertThrows(IllegalArgumentException.class, () -> data.credit(HALL, DWARF, -1));
		assertThrows(IllegalArgumentException.class, () -> data.debit(HALL, DWARF, -1));
	}

	@Test
	void capacityGrowsFreelyAndShrinksOnlyToOccupancy() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, 10);
		data.credit(HALL, DWARF, 8);

		data.setCapacity(HALL, 30);
		assertEquals(22, data.headroom(HALL));

		data.setCapacity(HALL, 8);
		assertEquals(0, data.headroom(HALL));

		assertThrows(IllegalArgumentException.class, () -> data.setCapacity(HALL, 7));
		assertEquals(8, data.capacity(HALL), "a refused shrink must not evict anyone");
	}

	@Test
	void populationSurvivesRoundTrip() {
		PopulationPoolData data = new PopulationPoolData();
		data.establish(HALL, 120);
		data.establish(HAMLET, 5);
		data.credit(HALL, DWARF, 60);
		data.credit(HALL, HUMAN, 7);
		data.debit(HALL, DWARF, 1);

		assertTrue(data.isDirty(), "establishing and crediting must schedule a write");

		PopulationPoolData loaded = decode(encode(data));

		assertEquals(2, loaded.siteCount());
		assertEquals(59, loaded.count(HALL, DWARF));
		assertEquals(7, loaded.count(HALL, HUMAN));
		assertEquals(66, loaded.occupancy(HALL), "occupancy is recomputed on load, never stored");
		assertEquals(120, loaded.capacity(HALL));

		// An established but empty site is still established: it can admit people after a reload.
		assertTrue(loaded.isEstablished(HAMLET));
		assertEquals(5, loaded.headroom(HAMLET));

		// A reloaded pool re-encodes to the same bytes, so an idle save does not rewrite the file.
		assertEquals(encode(data), encode(loaded));
	}

	@Test
	void encodingDoesNotDependOnInsertionOrder() {
		PopulationPoolData one = new PopulationPoolData();
		one.establish(HALL, 50);
		one.establish(HAMLET, 50);
		one.credit(HALL, DWARF, 4);
		one.credit(HALL, HUMAN, 2);

		PopulationPoolData other = new PopulationPoolData();
		other.establish(HAMLET, 50);
		other.establish(HALL, 50);
		other.credit(HALL, HUMAN, 2);
		other.credit(HALL, DWARF, 4);

		assertEquals(encode(one), encode(other));
	}

	@Test
	void corruptOrUnknownSavesAreRejected() {
		assertTrue(parse(save(pool(HALL, 10), pool(HALL, 10))).isError(),
				"two pools for one site must not load silently");
		assertTrue(parse(save(pool(HALL, 10, headcount(DWARF, 3), headcount(DWARF, 4)))).isError(),
				"one race counted twice must not load silently");
		assertTrue(parse(save(pool(HALL, 10, headcount(DWARF, 11)))).isError(),
				"a pool over its bound must not load silently");
		assertTrue(parse(save(pool(HALL, 10, headcount(DWARF, -1)))).isError(),
				"a negative headcount must not load silently");
		assertTrue(parse(save(pool(HALL, 10, headcount(DWARF, 0)))).isError(),
				"a zero headcount must not load silently");
		assertTrue(parse(save(pool(HALL, -1))).isError(),
				"a negative capacity must not load silently");

		CompoundTag fromTheFuture = encode(new PopulationPoolData());
		fromTheFuture.putInt("dataVersion", PopulationPoolData.DATA_VERSION + 1);
		assertTrue(parse(fromTheFuture).isError(), "an unmigratable version must not load silently");
	}

	private static PopulationPoolData.Headcount headcount(Identifier race, int count) {
		return new PopulationPoolData.Headcount(race, count);
	}

	private static PopulationPoolData.SitePool pool(SiteId site, int capacity,
			PopulationPoolData.Headcount... races) {
		return new PopulationPoolData.SitePool(site, capacity, List.of(races));
	}

	/** A save file built by hand, so the validators are tested against bytes and not against setters. */
	private static CompoundTag save(PopulationPoolData.SitePool... pools) {
		ListTag list = new ListTag();

		for (PopulationPoolData.SitePool pool : pools) {
			CompoundTag entry = new CompoundTag();
			entry.putIntArray("site", UUIDUtil.uuidToIntArray(pool.site().uuid()));
			entry.putInt("capacity", pool.capacity());

			ListTag races = new ListTag();

			for (PopulationPoolData.Headcount headcount : pool.races()) {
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

		CompoundTag tag = encode(new PopulationPoolData());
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
