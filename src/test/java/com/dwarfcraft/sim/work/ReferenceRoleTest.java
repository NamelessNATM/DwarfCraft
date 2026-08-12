package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.DataResult;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * §2.1's ten roles and §2.5's role gate.
 *
 * <p>The gate is asserted as a partition rather than role by role. Its two halves are a design
 * decision — what a work asserts against who happens to be in it — and a decision that lives in a
 * boolean argument is the kind that gets flipped in passing by whoever adds the eleventh role. A
 * test naming both halves makes the flip fail here, where the reasoning is written down, rather than
 * silently changing what every existing book teaches on the next load.
 */
class ReferenceRoleTest {
	/** What a work asserts: its subject, the entries it recounts, its lesson, its argument (§2.5). */
	private static final Set<ReferenceRole> GRANTS = EnumSet.of(ReferenceRole.SUBJECT,
			ReferenceRole.CHAPTER, ReferenceRole.MORAL_LESSON, ReferenceRole.VALUE_AGENDA);

	/** Who happens to be in it, and what it happens to carry. Being mentioned teaches nobody. */
	private static final Set<ReferenceRole> MENTIONS = EnumSet.of(ReferenceRole.NARRATOR,
			ReferenceRole.CHARACTER, ReferenceRole.WRITER, ReferenceRole.RECIPIENT,
			ReferenceRole.ASSOCIATED_POEM, ReferenceRole.ASSOCIATED_MUSICAL_COMPOSITION);

	/** Ten, adopted whole (§2.1). A eleventh would be one nothing reads. */
	@Test
	void thereAreTenRoles() {
		assertEquals(10, ReferenceRole.values().length);
	}

	/**
	 * <b>B2's done-criterion.</b> The gate is a property of the role, answerable for every role, and
	 * these are its two halves.
	 */
	@Test
	void theRoleGateIsThisPartition() {
		Set<ReferenceRole> granting = Arrays.stream(ReferenceRole.values())
				.filter(ReferenceRole::grantsKnowledge)
				.collect(Collectors.toCollection(() -> EnumSet.noneOf(ReferenceRole.class)));

		assertEquals(GRANTS, granting, "the role gate moved; §2.5 grants on what a work asserts and "
				+ "not on who is named in it, and changing that changes what every book already in "
				+ "every save teaches");
		assertEquals(EnumSet.allOf(ReferenceRole.class), EnumSet.copyOf(union()),
				"a role answers neither half, so the grant loop has a role it cannot decide");
	}

	/** Some roles grant and some do not: a gate that is all of one is not a gate. */
	@Test
	void bothHalvesArePopulated() {
		assertTrue(GRANTS.stream().allMatch(ReferenceRole::grantsKnowledge));
		assertFalse(MENTIONS.stream().anyMatch(ReferenceRole::grantsKnowledge));
	}

	/**
	 * Serialized names are save data. Renaming one silently reroles every reference that carries it
	 * — including, once the gate has a payload, what those works teach.
	 */
	@Test
	void everyRoleRoundTripsUnderItsSerializedName() {
		for (ReferenceRole role : ReferenceRole.values()) {
			Tag written = ReferenceRole.CODEC.encodeStart(NbtOps.INSTANCE, role).getOrThrow();

			assertEquals(role, ReferenceRole.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow());
			assertEquals(role.name().toLowerCase(java.util.Locale.ROOT), role.getSerializedName());
		}
	}

	/** An unknown role fails the parse rather than resolving to the first constant. */
	@Test
	void anUnknownRoleIsRefused() {
		DataResult<ReferenceRole> parsed =
				ReferenceRole.CODEC.parse(NbtOps.INSTANCE, net.minecraft.nbt.StringTag.valueOf("epigraph"));

		assertTrue(parsed.isError(), "an unrecognised role parsed as " + parsed.result());
	}

	private static Set<ReferenceRole> union() {
		Set<ReferenceRole> all = EnumSet.copyOf(GRANTS);
		all.addAll(MENTIONS);
		return all;
	}
}
