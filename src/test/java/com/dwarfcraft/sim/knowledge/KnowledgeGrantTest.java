package com.dwarfcraft.sim.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The payload half of D1: a category and a mask, addressed to one branch of the tree (§2.5).
 *
 * <p>Every flag here comes off the loaded tree rather than being written out, for the reason the
 * value tests do it: a grant built from a token nothing declares would pass in a world where the
 * tree says nothing of the sort.
 */
class KnowledgeGrantTest {
	private static final KnowledgeFlags FLAGS = ShippedKnowledge.load();

	@Test
	void aFlagIsAGrantOfItsOwnBitInItsOwnBranch() {
		KnowledgeFlag causation = flag("dwarfcraft:philosophy/metaphysics/causation");
		KnowledgeGrant grant = causation.grant();

		assertEquals(causation.category(), grant.category());
		assertEquals(1, grant.size());
		assertTrue(grant.contains(causation));
		assertEquals(List.of(causation), FLAGS.granted(grant));
	}

	/** Reading OR-s the mask in, which is the whole of why the payload is a mask. */
	@Test
	void grantsInOneBranchUnion() {
		KnowledgeFlag wound = flag("dwarfcraft:medicine/surgery/wound_closure");
		KnowledgeFlag bone = flag("dwarfcraft:medicine/surgery/bone_setting");

		KnowledgeGrant both = KnowledgeGrant.of(wound, bone);

		assertEquals(2, both.size());
		assertEquals(List.of(wound, bone), FLAGS.granted(both), "in bit order");
		assertEquals(both, both.union(wound.grant()), "already held, and idempotent");
	}

	/** Two branches are two grants: merging them would need the pool's shape, not a payload's. */
	@Test
	void grantsAcrossBranchesDoNotMerge() {
		KnowledgeGrant surgery = flag("dwarfcraft:medicine/surgery/wound_closure").grant();
		KnowledgeGrant geometry = flag("dwarfcraft:mathematics/geometry/conic_sections").grant();

		assertThrows(IllegalArgumentException.class, () -> surgery.union(geometry));
		assertFalse(surgery.contains(flag("dwarfcraft:mathematics/geometry/conic_sections")));
	}

	/** Same bit, other branch: a mask means nothing without the category it is addressed to. */
	@Test
	void aMaskIsOnlyMeaningfulInItsCategory() {
		KnowledgeFlag lever = flag("dwarfcraft:engineering/mechanics/lever");
		KnowledgeFlag arch = flag("dwarfcraft:engineering/architecture/arch");

		assertEquals(lever.mask(), arch.mask());
		assertFalse(lever.grant().contains(arch));
		assertEquals(List.of(arch), FLAGS.granted(arch.grant()));
	}

	/** A grant that teaches nothing cannot be told apart from a role gate that never fired. */
	@Test
	void anEmptyGrantIsRejected() {
		KnowledgeCategory category = FLAGS.categories().getFirst();

		assertThrows(IllegalArgumentException.class, () -> new KnowledgeGrant(category, 0));
	}

	/**
	 * A bit a pack has since dropped is an absence, not a repair: the grant still carries it, and
	 * what the tree can answer for is what comes back.
	 */
	@Test
	void aBitWithNoFlagBehindItResolvesToWhatIsLeft() {
		KnowledgeFlag arch = flag("dwarfcraft:engineering/architecture/arch");
		KnowledgeGrant stale = new KnowledgeGrant(arch.category(), arch.mask() | 1 << 30);

		assertEquals(2, stale.size(), "the grant is unchanged by what the tree forgot");
		assertEquals(List.of(arch), FLAGS.granted(stale));
	}

	/** The shape a reference will persist it in, once there is a pool to pay it into. */
	@Test
	void aGrantRoundTrips() {
		KnowledgeGrant grant = KnowledgeGrant.of(flag("dwarfcraft:medicine/surgery/wound_closure"),
				flag("dwarfcraft:medicine/surgery/trepanation"));

		Tag written = KnowledgeGrant.CODEC.encodeStart(NbtOps.INSTANCE, grant).getOrThrow();

		assertEquals(grant, KnowledgeGrant.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow());
	}

	private static KnowledgeFlag flag(String id) {
		return FLAGS.flag(Identifier.parse(id)).orElseThrow();
	}
}
