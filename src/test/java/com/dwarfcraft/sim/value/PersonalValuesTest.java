package com.dwarfcraft.sim.value;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;

class PersonalValuesTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier ELF = Identifier.fromNamespaceAndPath("dwarfcraft", "elf");

	private static final Values VALUES = ShippedRegistries.values();

	private static final int FIGURES = 10_000;

	/**
	 * <b>The done criterion, statistical half.</b> A figure holds a few convictions of their own and
	 * inherits the rest (§E4). A profile covering every type would sit above the culture tier for
	 * all of them, and §E6's chain would never report a cultural answer for anybody again.
	 */
	@Test
	void figuresHoldAFewValuesOfTheirOwnAndInheritTheRest() {
		int held = 0;
		long strengths = 0;
		int empty = 0;

		for (int ordinal = 0; ordinal < FIGURES; ordinal++) {
			ValueProfile profile = derive(ordinal, DWARF, SEED);

			held += profile.size();

			if (profile.isEmpty()) {
				empty++;
			}

			for (Identifier type : VALUES.ids()) {
				OptionalInt strength = profile.strength(type);

				if (strength.isPresent()) {
					assertTrue(ValueStrength.isValid(strength.getAsInt()),
							() -> type + " derived " + strength.getAsInt() + ", off the scale");
					strengths += strength.getAsInt();
				}
			}
		}

		double perFigure = (double) held / FIGURES;
		double expected = (double) VALUES.size() / PersonalValues.HELD_ODDS;

		assertTrue(Math.abs(perFigure - expected) < 0.2,
				() -> "figures hold " + perFigure + " values of their own against an expected "
						+ expected + "; the per-type odds are not what " + PersonalValues.HELD_ODDS
						+ " says they are");

		// Sparse, not empty: values are personal (§E1.3), so a world of figures who hold none of
		// their own would be one where the personal tier of §E4's chain never answers.
		double indifferent = (double) empty / FIGURES;

		assertTrue(indifferent < 0.05,
				() -> indifferent + " of figures hold nothing personally");
		assertTrue(perFigure < VALUES.size() / 2.0,
				"the personal tier covers half the registry; culture would never be read again");

		// A draw stuck on one end of the scale would pass everything above this.
		double mean = (double) strengths / held;

		assertTrue(Math.abs(mean) < 1.5,
				() -> "personal strengths average " + mean + "; the draw is not spread over "
						+ ValueStrength.MIN + ".." + ValueStrength.MAX);
	}

	/**
	 * <b>The done criterion, determinism half.</b> Nothing is stored, so the only thing making two
	 * callers agree is that they compute the same function.
	 */
	@Test
	void theSameFigureYieldsTheSameProfileEveryTime() {
		for (int ordinal = 0; ordinal < 500; ordinal++) {
			assertEquals(derive(ordinal, DWARF, SEED), derive(ordinal, DWARF, SEED),
					"a figure's convictions changed between two derivations");
		}
	}

	/** The whole-profile call and the single-type call are the same derivation. */
	@Test
	void oneTypeAloneAgreesWithTheWholeProfile() {
		for (int ordinal = 0; ordinal < 500; ordinal++) {
			FigureId id = FigureId.of(REGION, ordinal);
			ValueProfile profile = derive(ordinal, DWARF, SEED);

			for (Identifier type : VALUES.ids()) {
				assertEquals(profile.strength(type),
						PersonalValues.derive(VALUES, id, DWARF, SEED, type),
						() -> "type " + type + " depends on how it was asked for");
			}
		}
	}

	/**
	 * Each type comes from its own digest, so a datapack adding a thirty-fourth abstraction leaves
	 * every existing figure's existing convictions alone.
	 */
	@Test
	void addingAValueTypeDoesNotRerollTheOnesAlreadyThere() {
		Identifier newType = Identifier.fromNamespaceAndPath("somepack", "hospitality");
		Map<Identifier, ValueType> types = new LinkedHashMap<>();

		for (Identifier type : VALUES.ids()) {
			types.put(type, VALUES.type(type).orElseThrow());
		}

		types.put(newType, new ValueType(newType));

		Values widened = Values.of(types);

		for (int ordinal = 0; ordinal < 500; ordinal++) {
			FigureId id = FigureId.of(REGION, ordinal);

			for (Identifier type : VALUES.ids()) {
				assertEquals(PersonalValues.derive(VALUES, id, DWARF, SEED, type),
						PersonalValues.derive(widened, id, DWARF, SEED, type),
						() -> "adding " + newType + " moved this figure's strength for " + type);
			}
		}
	}

	/** The three declared inputs, each shown to matter. A fourth would have to be argued for. */
	@Test
	void identityRaceAndWorldSeedEachChangeTheAnswer() {
		FigureId id = FigureId.of(REGION, 7);

		assertNotEquals(PersonalValues.derive(VALUES, id, DWARF, SEED),
				PersonalValues.derive(VALUES, id, ELF, SEED),
				"race is in the digest but changes nothing");
		assertNotEquals(PersonalValues.derive(VALUES, id, DWARF, SEED),
				PersonalValues.derive(VALUES, id, DWARF, ~SEED),
				"the world seed is in the digest but changes nothing");
		assertNotEquals(PersonalValues.derive(VALUES, id, DWARF, SEED),
				PersonalValues.derive(VALUES, FigureId.of(REGION, 8), DWARF, SEED));
	}

	/**
	 * §E1: the two systems are parallel and never derived from one another. A parameter or a return
	 * type from the ethics half here would be the convenience §E1 calls a defect.
	 */
	@Test
	void nothingHereTouchesEthics() {
		for (var method : PersonalValues.class.getDeclaredMethods()) {
			assertFalse(method.getReturnType().getName().contains(".ethics."),
					() -> "PersonalValues." + method.getName() + " hands out an ethic (§E1)");

			for (Class<?> parameter : method.getParameterTypes()) {
				assertFalse(parameter.getName().contains(".ethics."),
						() -> "PersonalValues." + method.getName() + " reads an ethic to compute a "
								+ "value (§E1)");
				assertFalse(parameter.getName().contains("figure.Figure"),
						() -> "PersonalValues." + method.getName() + " takes a whole figure; birth "
								+ "year, home site and profession all change, and convictions "
								+ "derived from them would not be derivable from identity (§E5)");
			}
		}

		for (Field field : PersonalValues.class.getDeclaredFields()) {
			assertTrue(Modifier.isStatic(field.getModifiers()) && Modifier.isFinal(field.getModifiers()),
					() -> "PersonalValues." + field.getName() + " is state; a cache keyed by id "
							+ "belongs to the caller that owns the figures, not to the derivation");
		}
	}

	/**
	 * Pins the derivation. A change here rewrites what everybody cares about in every existing world
	 * — no save migration, because nothing is stored, but not a diff to make by accident.
	 */
	@Test
	void derivationIsPinnedToTheSchemeVersion() {
		assertEquals("dwarfcraft:personalvalues:1", PersonalValues.SCHEME);
		assertEquals(8, PersonalValues.HELD_ODDS);

		FigureId id = FigureId.fromUuid(new UUID(0x0123_4567_89AB_CDEFL, 0xFEDC_BA98_7654_3210L));
		ValueProfile profile = PersonalValues.derive(VALUES, id, DWARF, 0L);

		// Computed independently of this code from the documented scheme, not copied out of a run.
		assertEquals(4, profile.size());
		assertEquals(OptionalInt.of(-30), profile.strength(type("law")));
		assertEquals(OptionalInt.of(32), profile.strength(type("merriment")));
		assertEquals(OptionalInt.of(-49), profile.strength(type("self_control")));
		assertEquals(OptionalInt.of(40), profile.strength(type("stoicism")));
	}

	@Test
	void aTypeNobodyRegisteredIsNotHeld() {
		assertEquals(OptionalInt.empty(), PersonalValues.derive(VALUES, FigureId.of(REGION, 0), DWARF,
				SEED, Identifier.fromNamespaceAndPath("somepack", "punctuality")));
	}

	@Test
	void nullsAreCallerBugsRatherThanStates() {
		FigureId id = FigureId.of(REGION, 0);

		assertThrows(NullPointerException.class, () -> PersonalValues.derive(null, id, DWARF, SEED));
		assertThrows(NullPointerException.class, () -> PersonalValues.derive(VALUES, null, DWARF, SEED));
		assertThrows(NullPointerException.class, () -> PersonalValues.derive(VALUES, id, null, SEED));
		assertThrows(NullPointerException.class,
				() -> PersonalValues.derive(VALUES, id, DWARF, SEED, null));
	}

	private static ValueProfile derive(int ordinal, Identifier race, long worldSeed) {
		return PersonalValues.derive(VALUES, FigureId.of(REGION, ordinal), race, worldSeed);
	}

	private static Identifier type(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
