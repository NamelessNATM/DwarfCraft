package com.dwarfcraft.sim.value;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * §E4's chain over the shipped value types, and the reserved belief tier in particular.
 *
 * <p>The two cases that matter are the pair on {@link ValueTier#BELIEF}: one that the tier is walked
 * and contributes nothing while it is empty, and one that a profile placed in it resolves like any
 * other tier's. The first alone would pass against a slot that is never read; the second is what
 * proves the reservation is live rather than decorative.
 */
class ValueResolutionTest {
	private static final Values VALUES = shippedValues();

	private static final Identifier LAW = id("law");
	private static final Identifier TRUTH = id("truth");
	private static final Identifier SACRIFICE = id("sacrifice");
	private static final Identifier POWER = id("power");

	/**
	 * The reserved tier is traversed and contributes nothing (§E4). Traversal is asserted against
	 * §E6's declared order, and "contributes nothing" against a chain whose other three tiers
	 * disagree at every level — an empty belief profile must move no strength and must never be the
	 * tier that answered.
	 */
	@Test
	void theEmptyBeliefTierIsWalkedAndChangesNothing() {
		assertEquals(List.of(ValueTier.PERSONAL, ValueTier.BELIEF, ValueTier.CULTURE, ValueTier.CIV),
				ValueResolution.ORDER, "§E6's walk must pass through the reserved belief tier");

		ValueChain chain = new ValueChain(VALUES,
				civ(Map.of(LAW, 20, TRUTH, 10, SACRIFICE, -5)),
				culture(Map.of(LAW, -30, TRUTH, 40)),
				ValueProfile.empty(ValueTier.BELIEF),
				personal(Map.of(LAW, 45)));

		assertTrue(chain.belief().isEmpty());

		assertResolves(chain, LAW, 45, ValueTier.PERSONAL);
		assertResolves(chain, TRUTH, 40, ValueTier.CULTURE);
		assertResolves(chain, SACRIFICE, -5, ValueTier.CIV);

		for (Identifier type : VALUES.ids()) {
			assertNotEquals(Optional.of(ValueTier.BELIEF), ValueResolution.of(chain, type).tier(),
					() -> "an empty belief profile answered for " + type);
		}

		assertResolves(ValueChain.of(VALUES, civ(Map.of())), POWER, ValueStrength.NEUTRAL);
	}

	/**
	 * The same chain with the reserved tier populated. This is the case that proves the slot is
	 * live: religion arriving must be a profile placed here and nothing else — no new tier, no edit
	 * to the walk, and no resolution path above it moved.
	 */
	@Test
	void aPopulatedBeliefTierChangesResolution() {
		ValueProfile civ = civ(Map.of(LAW, 20, TRUTH, 10, SACRIFICE, -5));
		ValueProfile culture = culture(Map.of(LAW, -30, TRUTH, 40));
		ValueProfile personal = personal(Map.of(LAW, 45));

		ValueChain without = new ValueChain(VALUES, civ, culture,
				ValueProfile.empty(ValueTier.BELIEF), personal);
		ValueChain with = new ValueChain(VALUES, civ, culture,
				belief(Map.of(TRUTH, -15, SACRIFICE, 50, LAW, 0)), personal);

		// Below the belief tier: the answer moves, and belief is what answered.
		assertResolves(without, SACRIFICE, -5, ValueTier.CIV);
		assertResolves(with, SACRIFICE, 50, ValueTier.BELIEF);

		assertResolves(without, TRUTH, 40, ValueTier.CULTURE);
		assertResolves(with, TRUTH, -15, ValueTier.BELIEF);

		// Above it: the personal profile still wins, so the tier sits where §E6 says it does.
		assertResolves(with, LAW, 45, ValueTier.PERSONAL);

		// A tier that states neutral explicitly still answers — that is why it is stored (§E4).
		ValueChain devout = new ValueChain(VALUES, civ, culture,
				belief(Map.of(LAW, ValueStrength.NEUTRAL)), ValueProfile.empty(ValueTier.PERSONAL));

		assertResolves(devout, LAW, ValueStrength.NEUTRAL, ValueTier.BELIEF);
		assertFalse(ValueResolution.of(devout, LAW).isDefault());
	}

	/** §E6: resolution never fails. Nothing registered, nothing held, nothing thrown. */
	@Test
	void anythingAtAllResolvesToNeutralRatherThanFailing() {
		ValueChain chain = new ValueChain(VALUES, civ(Map.of(LAW, 20)),
				culture(Map.of(TRUTH, 40)), ValueProfile.empty(ValueTier.BELIEF),
				personal(Map.of(POWER, -50)));

		List<Identifier> strangers = List.of(id("no_such_value"), id("law2"),
				Identifier.parse("minecraft:law"), Identifier.parse("othermod:truth"), id("theft"));

		for (Identifier stranger : strangers) {
			ValueResolution resolved = ValueResolution.of(chain, stranger);

			assertTrue(resolved.isDefault(), () -> stranger + " resolved to a real position");
			assertEquals(ValueStrength.NEUTRAL, resolved.strength());
			assertEquals(stranger, resolved.type());
		}
	}

	/** §E1.2: an ethic trigger is not a value type, and a profile cannot hold one. */
	@Test
	void aProfileReferencingSomethingUnregisteredIsRejected() {
		for (ValueTier tier : ValueTier.values()) {
			assertThrows(IllegalArgumentException.class,
					() -> ValueProfile.of(tier, VALUES, Map.of(id("theft"), 10)),
					() -> tier + " accepted an ethic trigger as a value type");
		}
	}

	/** The scale is one constant (§E9.3); both ends of it are enforced where strengths enter. */
	@Test
	void strengthsOutsideTheScaleAreRejected() {
		assertEquals(ValueStrength.EXTENT, ValueStrength.MAX);
		assertEquals(-ValueStrength.EXTENT, ValueStrength.MIN);

		for (int strength : new int[] {ValueStrength.MAX + 1, ValueStrength.MIN - 1, 1000, -1000}) {
			assertThrows(IllegalArgumentException.class,
					() -> ValueProfile.of(ValueTier.BELIEF, VALUES, Map.of(LAW, strength)),
					() -> strength + " was accepted onto the scale");
		}

		assertEquals(ValueStrength.MAX,
				ValueProfile.of(ValueTier.PERSONAL, VALUES, Map.of(LAW, ValueStrength.MAX))
						.strength(LAW).orElseThrow());
		assertEquals(ValueStrength.MIN,
				ValueProfile.of(ValueTier.PERSONAL, VALUES, Map.of(LAW, ValueStrength.MIN))
						.strength(LAW).orElseThrow());
	}

	/** Which tier a profile is decides what resolution reports, so a slot cannot take another's. */
	@Test
	void aProfileCannotSitInAnotherTiersSlot() {
		assertThrows(IllegalArgumentException.class, () -> new ValueChain(VALUES, civ(Map.of()),
				ValueProfile.empty(ValueTier.BELIEF), ValueProfile.empty(ValueTier.CULTURE),
				ValueProfile.empty(ValueTier.PERSONAL)));

		assertThrows(IllegalArgumentException.class, () -> new ValueChain(VALUES, civ(Map.of()),
				ValueProfile.empty(ValueTier.CULTURE), ValueProfile.empty(ValueTier.PERSONAL),
				ValueProfile.empty(ValueTier.BELIEF)));
	}

	/** Every chain the game builds today reserves the tier empty (§E4). */
	@Test
	void theConvenienceChainsLeaveTheBeliefTierEmpty() {
		ValueChain bare = ValueChain.of(VALUES, civ(Map.of(LAW, 5)));
		ValueChain figure = ValueChain.of(VALUES, civ(Map.of(LAW, 5)), culture(Map.of(TRUTH, 5)),
				personal(Map.of(POWER, 5)));

		for (ValueChain chain : List.of(bare, figure)) {
			assertTrue(chain.belief().isEmpty());
			assertEquals(ValueTier.BELIEF, chain.belief().tier());
			assertEquals(chain.belief(), chain.profile(ValueTier.BELIEF));
		}

		assertTrue(bare.culture().isEmpty());
		assertTrue(bare.personal().isEmpty());
	}

	private static void assertResolves(ValueChain chain, Identifier type, int strength,
			ValueTier tier) {
		ValueResolution resolved = ValueResolution.of(chain, type);

		assertEquals(strength, resolved.strength(), () -> "strength for " + type);
		assertEquals(Optional.of(tier), resolved.tier(), () -> "answering tier for " + type);
		assertEquals(type, resolved.type());
	}

	private static void assertResolves(ValueChain chain, Identifier type, int strength) {
		ValueResolution resolved = ValueResolution.of(chain, type);

		assertEquals(strength, resolved.strength(), () -> "strength for " + type);
		assertTrue(resolved.isDefault(), () -> type + " resolved to a real position");
	}

	private static ValueProfile civ(Map<Identifier, Integer> strengths) {
		return ValueProfile.of(ValueTier.CIV, VALUES, strengths);
	}

	private static ValueProfile culture(Map<Identifier, Integer> strengths) {
		return ValueProfile.of(ValueTier.CULTURE, VALUES, strengths);
	}

	private static ValueProfile belief(Map<Identifier, Integer> strengths) {
		return ValueProfile.of(ValueTier.BELIEF, VALUES, strengths);
	}

	private static ValueProfile personal(Map<Identifier, Integer> strengths) {
		return ValueProfile.of(ValueTier.PERSONAL, VALUES, strengths);
	}

	private static Values shippedValues() {
		return ShippedRegistries.values();
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
