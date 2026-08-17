package com.dwarfcraft.sim.value;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * §E4's chain over the shipped value types, now that it is three tiers deep.
 *
 * <p>The tier this file used to be mostly about is gone. BELIEF was reserved so that religion could
 * land without moving the paths above it, and religion turned out to be an entity that belongs in
 * the slot below — so the reservation bought a pass-through in every chain the game ever built and
 * nothing else. What replaces those cases is the shape assertion here and
 * {@link PrimaryEntityValuesTest}, which exercises the slot the tier collapsed into.
 */
class ValueResolutionTest {
	private static final Values VALUES = shippedValues();

	private static final Identifier LAW = id("law");
	private static final Identifier TRUTH = id("truth");
	private static final Identifier SACRIFICE = id("sacrifice");
	private static final Identifier POWER = id("power");

	/**
	 * The chain is three tiers and the walk is §E6's, entity last.
	 *
	 * <p>Asserted over {@link ValueTier#values()} rather than over the three names, so that a fourth
	 * tier reintroduced anywhere fails here — which is the whole content of the belief decision, and
	 * the only place it can be stated as a fact rather than as a comment.
	 */
	@Test
	void theChainIsThreeTiersAndTheEntityTierIsTheBottomOfTheWalk() {
		assertEquals(List.of(ValueTier.ENTITY, ValueTier.CULTURE, ValueTier.PERSONAL),
				List.of(ValueTier.values()), "§E4's chain is three tiers; there is no belief tier");
		assertEquals(List.of(ValueTier.PERSONAL, ValueTier.CULTURE, ValueTier.ENTITY),
				ValueResolution.ORDER, "§E6's walk runs personal, culture, entity");
		assertEquals(ValueTier.values().length, ValueResolution.ORDER.size(),
				"a tier the walk never visits is a tier that answers for nobody");

		ValueChain chain = new ValueChain(VALUES,
				entity(Map.of(LAW, 20, TRUTH, 10, SACRIFICE, -5)),
				culture(Map.of(LAW, -30, TRUTH, 40)),
				personal(Map.of(LAW, 45)));

		assertResolves(chain, LAW, 45, ValueTier.PERSONAL);
		assertResolves(chain, TRUTH, 40, ValueTier.CULTURE);
		assertResolves(chain, SACRIFICE, -5, ValueTier.ENTITY);
		assertResolves(ValueChain.of(VALUES, entity(Map.of())), POWER, ValueStrength.NEUTRAL);
	}

	/**
	 * A tier that states neutral explicitly still answers — that is why the entry is stored (§E4).
	 * "This entity has no position on law" and "nobody in the chain considered it" are the same
	 * strength from different sources, and the source is what legibility renders.
	 */
	@Test
	void anExplicitNeutralAnswersRatherThanFallingThrough() {
		ValueChain indifferent = new ValueChain(VALUES,
				entity(Map.of(LAW, ValueStrength.NEUTRAL)),
				ValueProfile.empty(ValueTier.CULTURE),
				ValueProfile.empty(ValueTier.PERSONAL));

		assertResolves(indifferent, LAW, ValueStrength.NEUTRAL, ValueTier.ENTITY);
		assertFalse(ValueResolution.of(indifferent, LAW).isDefault());

		assertTrue(ValueResolution.of(ValueChain.of(VALUES, entity(Map.of())), LAW).isDefault());
	}

	/** §E6: resolution never fails. Nothing registered, nothing held, nothing thrown. */
	@Test
	void anythingAtAllResolvesToNeutralRatherThanFailing() {
		ValueChain chain = new ValueChain(VALUES, entity(Map.of(LAW, 20)),
				culture(Map.of(TRUTH, 40)), personal(Map.of(POWER, -50)));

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
					() -> ValueProfile.of(ValueTier.ENTITY, VALUES, Map.of(LAW, strength)),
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
		assertThrows(IllegalArgumentException.class, () -> new ValueChain(VALUES,
				ValueProfile.empty(ValueTier.CULTURE), ValueProfile.empty(ValueTier.CULTURE),
				ValueProfile.empty(ValueTier.PERSONAL)));

		assertThrows(IllegalArgumentException.class, () -> new ValueChain(VALUES, entity(Map.of()),
				ValueProfile.empty(ValueTier.PERSONAL), ValueProfile.empty(ValueTier.PERSONAL)));

		assertThrows(IllegalArgumentException.class, () -> new ValueChain(VALUES, entity(Map.of()),
				ValueProfile.empty(ValueTier.CULTURE), ValueProfile.empty(ValueTier.ENTITY)));
	}

	/** The bare chain is a baseline and nothing above it. */
	@Test
	void theConvenienceChainLeavesEverythingAboveTheEntityTierEmpty() {
		ValueChain bare = ValueChain.of(VALUES, entity(Map.of(LAW, 5)));

		assertEquals(ValueTier.ENTITY, bare.entity().tier());
		assertEquals(bare.entity(), bare.profile(ValueTier.ENTITY));
		assertTrue(bare.culture().isEmpty());
		assertTrue(bare.personal().isEmpty());
		assertResolves(bare, LAW, 5, ValueTier.ENTITY);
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

	private static ValueProfile entity(Map<Identifier, Integer> strengths) {
		return ValueProfile.of(ValueTier.ENTITY, VALUES, strengths);
	}

	private static ValueProfile culture(Map<Identifier, Integer> strengths) {
		return ValueProfile.of(ValueTier.CULTURE, VALUES, strengths);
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
