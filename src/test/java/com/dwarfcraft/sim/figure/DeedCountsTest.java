package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.DataResult;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

class DeedCountsTest {
	private static final Identifier KILL = id("kill");
	private static final Identifier WORK = id("work_authored");
	private static final Identifier BATTLE = id("battle_fought");

	@Test
	void tallyingIsBoundedByDeedKindsRatherThanByALifetime() {
		DeedCounts deeds = DeedCounts.EMPTY;

		// A long career: two hundred battles, one number.
		for (int i = 0; i < 200; i++) {
			deeds = deeds.plus(BATTLE, 1);
		}

		assertEquals(200, deeds.count(BATTLE));
		assertEquals(List.of(BATTLE), deeds.kinds());
		assertEquals(1, encodedEntries(deeds).size(), "a lifetime of one deed kind is one entry");
	}

	@Test
	void anUnrecordedDeedIsZeroRatherThanAnAbsence() {
		assertEquals(0, DeedCounts.EMPTY.count(KILL));
		assertTrue(DeedCounts.EMPTY.isEmpty());
		assertEquals(0, DeedCounts.EMPTY.total());
	}

	@Test
	void tallyingIsImmutableAndAdditive() {
		DeedCounts first = DeedCounts.of(KILL, 3);
		DeedCounts second = first.plus(KILL, 4).plus(WORK, 1);

		assertEquals(3, first.count(KILL), "the original value must not change");
		assertEquals(7, second.count(KILL));
		assertEquals(8, second.total());
		assertFalse(second.isEmpty());

		assertEquals(second, first.plus(DeedCounts.of(KILL, 4).plus(WORK, 1)));
		assertSameValue(first, first.plus(KILL, 0));
	}

	@Test
	void impossibleTalliesAreRefusedRatherThanStored() {
		assertThrows(IllegalArgumentException.class, () -> DeedCounts.EMPTY.plus(KILL, -1));
		assertThrows(IllegalArgumentException.class, () -> DeedCounts.of(KILL, DeedCounts.MAX_COUNT + 1));
		assertThrows(IllegalArgumentException.class,
				() -> DeedCounts.of(KILL, DeedCounts.MAX_COUNT).plus(KILL, DeedCounts.MAX_COUNT));

		Map<Identifier, Integer> zeroed = new HashMap<>();
		zeroed.put(KILL, 0);
		assertThrows(IllegalArgumentException.class, () -> new DeedCounts(zeroed));
	}

	@Test
	void encodingIsStableRegardlessOfTallyOrder() {
		DeedCounts one = DeedCounts.of(WORK, 2).plus(BATTLE, 5).plus(KILL, 1);
		DeedCounts other = DeedCounts.of(KILL, 1).plus(WORK, 2).plus(BATTLE, 5);

		assertEquals(one, other);
		assertEquals(encode(one), encode(other));
		assertEquals(List.of(BATTLE, KILL, WORK), one.kinds(), "kinds are sorted, not hash-ordered");
	}

	@Test
	void talliesRoundTrip() {
		DeedCounts deeds = DeedCounts.of(KILL, 7).plus(WORK, 2);
		DeedCounts decoded = FigureCodecs.DEEDS.parse(NbtOps.INSTANCE, encode(deeds)).getOrThrow();

		assertEquals(deeds, decoded);
		assertEquals(encode(deeds), encode(decoded));
	}

	@Test
	void corruptTalliesAreRefusedRatherThanLoaded() {
		assertTrue(parse(tally(KILL, 3), tally(KILL, 4)).isError(), "one deed tallied twice");
		assertTrue(parse(tally(KILL, 0)).isError(), "a deed nobody did is no entry at all");
		assertTrue(parse(tally(KILL, -2)).isError(), "a negative tally");
	}

	private static void assertSameValue(DeedCounts expected, DeedCounts actual) {
		assertEquals(expected, actual);
		assertEquals(expected.kinds(), actual.kinds());
	}

	private static CompoundTag tally(Identifier deed, int count) {
		CompoundTag tag = new CompoundTag();
		tag.putString("deed", deed.toString());
		tag.putInt("count", count);
		return tag;
	}

	private static DataResult<DeedCounts> parse(CompoundTag... tallies) {
		ListTag list = new ListTag();
		list.addAll(List.of(tallies));
		return FigureCodecs.DEEDS.parse(NbtOps.INSTANCE, list);
	}

	private static ListTag encodedEntries(DeedCounts deeds) {
		return (ListTag) encode(deeds);
	}

	private static Tag encode(DeedCounts deeds) {
		return FigureCodecs.DEEDS.encodeStart(NbtOps.INSTANCE, deeds).getOrThrow();
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
