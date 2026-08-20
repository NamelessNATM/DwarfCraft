package com.dwarfcraft.sim.territory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

/**
 * F2.7's migration: a world saved before the ownership index existed loads, and its one set of
 * regions is read as reach (§S6.5).
 *
 * <p>Version 1 held a single {@code regions} list per civilization, stamped as a radius-6 disc around
 * the seat — this build's influence index under its old name. So it reads as influence, and the
 * ownership index reads as empty. <b>Empty is the honest reading rather than a gap</b>: a v1 world
 * founded no site a civilization holds, so there was no ground it owned, and an absent set says that
 * the same way an absent holding says a civilization claims nothing.
 *
 * <p>The other half is that the field name does not survive. {@code regions} meant the disc and
 * {@code influence} means the disc; had the new layout kept the old name for the new ownership set,
 * every existing save would have silently loaded its reach as ground held.
 */
class AVersionOneClaimLoadsAsInfluenceTest {
	private static final long SEED = 0x3C1F_0009L;

	private static final CivId ONE = CivId.of(SEED, 0);

	private static final List<RegionPos> CLAIMED =
			List.of(new RegionPos(0, 0), new RegionPos(1, 0), new RegionPos(0, 1));

	@Test
	void aVersionOneFileLoadsItsClaimAsReachAndHoldsNothing() {
		TerritoryData loaded = TerritoryData.CODEC.parse(NbtOps.INSTANCE, versionOne()).getOrThrow();
		Territory.Holding holding = loaded.territory().of(ONE).orElseThrow();

		assertEquals(Set.copyOf(CLAIMED), holding.influence(),
				"a version 1 claim was a disc, and it is this build's influence index");
		assertEquals(Set.of(), holding.territory(),
				"a version 1 world founded no site a civilization holds, so it held no ground");
		assertEquals(3, loaded.territory().influencedRegions());
		assertEquals(0, loaded.territory().claimedRegions());
	}

	/** Playing the world upgrades it: the next save is version 2, in the layout with two indexes. */
	@Test
	void theNextSaveIsWrittenAsVersionTwo() {
		TerritoryData loaded = TerritoryData.CODEC.parse(NbtOps.INSTANCE, versionOne()).getOrThrow();
		String rewritten = TerritoryData.CODEC.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow()
				.toString();

		assertTrue(rewritten.contains("dataVersion:" + TerritoryData.DATA_VERSION),
				"the upgraded save was not stamped with the current version: " + rewritten);
		assertTrue(rewritten.contains("influence"), "the upgraded save lost the claim it read");
		assertFalse(rewritten.contains("regions"),
				"the upgraded save still writes version 1's field name");
	}

	/** Both readers are kept, because §S6.5 reads every format ever written. */
	@Test
	void bothVersionsAreStillReadable() {
		assertEquals(List.of(1, 2), TerritoryData.FORMAT.readableVersions());
	}

	/** A version 1 file: one holding, one {@code regions} list, and the version stamp that names it. */
	private static Tag versionOne() {
		Tag holding = NbtOps.INSTANCE.mapBuilder()
				.add("civ", SimIdCodecs.CIV.encodeStart(NbtOps.INSTANCE, ONE).getOrThrow())
				.add("regions", NbtOps.INSTANCE.createList(CLAIMED.stream()
						.map(region -> RegionPos.CODEC.encodeStart(NbtOps.INSTANCE, region)
								.getOrThrow())))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		Tag territory = NbtOps.INSTANCE.mapBuilder()
				.add("holdings", NbtOps.INSTANCE.createList(List.of(holding).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		return NbtOps.INSTANCE.mapBuilder()
				.add("dataVersion", NbtOps.INSTANCE.createInt(1))
				.add("territory", territory)
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();
	}
}
