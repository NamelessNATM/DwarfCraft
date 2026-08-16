package com.dwarfcraft.sim.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** What a reader ends up holding (§2.5), and what the file that holds it may not say. */
class KnowledgePoolTest {
	private static final KnowledgeFlags FLAGS = ShippedKnowledge.load();

	private static final RegionId REGION = new RegionId(UUID.nameUUIDFromBytes("d2".getBytes()));
	private static final FigureId READER = FigureId.of(REGION, 1);

	private static final KnowledgeFlag BONE = flag("dwarfcraft:medicine/surgery/bone_setting");
	private static final KnowledgeFlag WOUND = flag("dwarfcraft:medicine/surgery/wound_closure");
	private static final KnowledgeFlag CONIC = flag("dwarfcraft:mathematics/geometry/conic_sections");

	/** Taking a grant is an OR, which is the whole reason the payload is a mask. */
	@Test
	void takingAGrantIsAnOrIntoItsBranch() {
		KnowledgePool pool = KnowledgePool.EMPTY.with(BONE.grant()).with(WOUND.grant());

		assertEquals(2, pool.size());
		assertEquals(List.of(WOUND, BONE), FLAGS.granted(pool.grants().getFirst()),
				"one branch, one mask, in bit order");
		assertTrue(pool.holds(BONE));
		assertFalse(pool.holds(CONIC));
	}

	/** Already held is not a change, and the identity is what keeps a re-read off the disk. */
	@Test
	void takingWhatIsAlreadyHeldChangesNothing() {
		KnowledgePool pool = KnowledgePool.EMPTY.with(BONE.grant());

		assertSame(pool, pool.with(BONE.grant()));
		assertTrue(pool.holds(BONE.grant()));
		assertFalse(pool.holds(KnowledgeGrant.of(BONE, WOUND)), "half of it is not all of it");
	}

	/** Two branches are two entries; nothing merges them, because a mask means nothing alone. */
	@Test
	void branchesStaySeparate() {
		KnowledgePool pool = KnowledgePool.EMPTY.with(BONE.grant()).with(CONIC.grant());

		assertEquals(2, pool.categories().size());
		assertEquals(CONIC.mask(), pool.mask(CONIC.category()));
		assertEquals(0, pool.mask(new KnowledgeCategory(Identifier.parse("dwarfcraft:no/branch"))),
				"a branch this reader knows nothing of is zero, not an absent answer");
	}

	/** Knowing nothing of a branch and never having heard of it are one state, so there is one. */
	@Test
	void aBranchIsNeverHeldAtZero() {
		KnowledgeCategory branch = BONE.category();

		assertThrows(IllegalArgumentException.class, () -> new KnowledgePool(Map.of(branch, 0)));
		assertTrue(KnowledgePool.EMPTY.isEmpty());
	}

	/** A bit whose flag a pack dropped is still held; the tree answers with what is left. */
	@Test
	void aBitWithNoFlagBehindItIsKeptAndNotReported() {
		KnowledgePool pool = KnowledgePool.EMPTY
				.with(new KnowledgeGrant(BONE.category(), BONE.mask() | 1 << 30));

		assertEquals(2, pool.size());
		assertEquals(List.of(BONE), pool.flags(FLAGS));
	}

	@Test
	void aPoolRoundTrips() {
		KnowledgePool pool = KnowledgePool.EMPTY.with(BONE.grant()).with(CONIC.grant());

		Tag written = KnowledgePool.CODEC.encodeStart(NbtOps.INSTANCE, pool).getOrThrow();

		assertEquals(pool, KnowledgePool.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow());
	}

	/** Two entries for one branch is a file two writers disagreed about; picking one is guessing. */
	@Test
	void aFileNamingOneBranchTwiceIsRefused() {
		Tag written = KnowledgeGrant.CODEC.listOf()
				.encodeStart(NbtOps.INSTANCE, List.of(BONE.grant(), WOUND.grant()))
				.getOrThrow();

		assertTrue(KnowledgePool.CODEC.parse(NbtOps.INSTANCE, written).error().isPresent());
	}

	/** The store, whose bytes must not depend on the order anybody happened to read anything. */
	@Test
	void theStoreRoundTripsAndEncodesStably() {
		KnowledgePoolData pools = new KnowledgePoolData();

		assertTrue(pools.grant(READER, BONE.grant()));
		assertFalse(pools.grant(READER, BONE.grant()), "nothing new the second time");
		assertTrue(pools.grant(READER, CONIC.grant()));

		Tag written = KnowledgePoolData.CODEC.encodeStart(NbtOps.INSTANCE, pools).getOrThrow();
		KnowledgePoolData loaded = KnowledgePoolData.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow();

		assertEquals(pools.pools(), loaded.pools());
		assertTrue(loaded.holds(READER, CONIC));
		assertEquals(written, KnowledgePoolData.CODEC.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow());
	}

	/** A figure who has read nothing has a pool, and it costs nothing to have. */
	@Test
	void anUnreadFigureHasAnEmptyPoolAndNoEntry() {
		KnowledgePoolData pools = new KnowledgePoolData();

		assertEquals(KnowledgePool.EMPTY, pools.pool(FigureId.of(REGION, 99)));
		assertEquals(0, pools.size());
	}

	/**
	 * The distinction §2.4 refuses on: a stranger and a figure who has learned nothing know exactly
	 * the same amount, and only one of them composes.
	 */
	@Test
	void anAbsentRecordIsNotAnEmptyOne() {
		KnowledgePoolData pools = new KnowledgePoolData();
		FigureId stranger = FigureId.of(REGION, 99);

		assertEquals(KnowledgePool.EMPTY, pools.pool(READER));
		assertTrue(pools.record(READER).isEmpty(), "nobody has opened a record for them");

		assertTrue(pools.enroll(READER));
		assertFalse(pools.enroll(READER), "enrolment is idempotent");

		assertEquals(Optional.of(KnowledgePool.EMPTY), pools.record(READER));
		assertEquals(pools.pool(READER), pools.pool(stranger), "the pools are indistinguishable");
		assertTrue(pools.record(stranger).isEmpty(), "the records are not");
	}

	/** Enrolling somebody who already knows something must not forget what they know. */
	@Test
	void enrolmentNeverClobbersAPool() {
		KnowledgePoolData pools = new KnowledgePoolData();

		assertTrue(pools.grant(READER, BONE.grant()));
		assertFalse(pools.enroll(READER));
		assertTrue(pools.holds(READER, BONE));
	}

	/** An empty record is a state the save has to keep, or enrolment ends at the next world load. */
	@Test
	void anEmptyRecordSurvivesTheSave() {
		KnowledgePoolData pools = new KnowledgePoolData();
		pools.enroll(READER);

		Tag written = KnowledgePoolData.CODEC.encodeStart(NbtOps.INSTANCE, pools).getOrThrow();
		KnowledgePoolData loaded = KnowledgePoolData.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow();

		assertEquals(Optional.of(KnowledgePool.EMPTY), loaded.record(READER));
	}

	private static KnowledgeFlag flag(String id) {
		return FLAGS.flag(Identifier.parse(id)).orElseThrow();
	}
}
