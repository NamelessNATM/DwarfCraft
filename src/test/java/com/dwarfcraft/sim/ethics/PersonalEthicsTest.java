package com.dwarfcraft.sim.ethics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

class PersonalEthicsTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier ELF = Identifier.fromNamespaceAndPath("dwarfcraft", "elf");

	private static final Ethics ETHICS = ShippedRegistries.ethics();

	private static final int FIGURES = 10_000;

	/**
	 * <b>The done criterion, statistical half.</b> §E5's sparseness is a claim about the population,
	 * not about any one figure: most people inherit their conscience whole and override nothing.
	 * Ten thousand figures over the shipped registry is the smallest sample that can tell a rare
	 * override from a broken draw.
	 */
	@Test
	void mostFiguresDeriveNoEthicalOverrideAtAll() {
		int silent = 0;
		int overrides = 0;

		for (int ordinal = 0; ordinal < FIGURES; ordinal++) {
			EthicLayer layer = derive(ordinal, DWARF, SEED);

			if (layer.isEmpty()) {
				silent++;
			}

			overrides += layer.size();
		}

		double untouched = (double) silent / FIGURES;
		double perFigure = (double) overrides / FIGURES;
		double expected = (double) ETHICS.triggerCount() / PersonalEthics.OVERRIDE_ODDS;

		assertTrue(untouched > 0.5,
				() -> "only " + untouched + " of figures override nothing; §E5's personal tier is "
						+ "meant to be empty for nearly everyone");

		// The other side of it: a derivation that simply never fired would pass the line above.
		assertTrue(untouched < 0.95,
				() -> untouched + " of figures override nothing; outlier stances have stopped "
						+ "existing rather than being rare");

		assertTrue(Math.abs(perFigure - expected) < 0.05,
				() -> "figures average " + perFigure + " overrides against an expected " + expected
						+ "; the per-trigger odds are not what " + PersonalEthics.OVERRIDE_ODDS
						+ " says they are");
	}

	/**
	 * <b>The done criterion, determinism half.</b> Nothing is stored, so the only thing making two
	 * callers agree is that they compute the same function — including a caller in a later session
	 * that has nothing but the id.
	 */
	@Test
	void theSameFigureYieldsTheSameOverridesEveryTime() {
		for (int ordinal = 0; ordinal < 500; ordinal++) {
			EthicLayer once = derive(ordinal, DWARF, SEED);
			EthicLayer again = derive(ordinal, DWARF, SEED);

			assertEquals(once, again, "a figure's conscience changed between two derivations");
		}
	}

	/** Every override is a real position: registered, and never the fallback (§E6). */
	@Test
	void everyOverrideIsARegisteredStanceAndNeverTheFallback() {
		for (int ordinal = 0; ordinal < 2000; ordinal++) {
			FigureId id = FigureId.of(REGION, ordinal);
			EthicLayer layer = derive(ordinal, DWARF, SEED);

			for (Identifier trigger : ETHICS.triggers()) {
				Optional<EthicStance> stance = layer.stance(trigger);

				if (stance.isEmpty()) {
					continue;
				}

				assertNotEquals(Ethics.NOT_APPLICABLE, stance.get().id(),
						() -> "figure " + id.display() + " overrides " + trigger + " to the stance "
								+ "§E6 walks down to, which is indistinguishable from having no view");
				assertTrue(ETHICS.stance(stance.get().id()).isPresent());
			}
		}
	}

	/**
	 * The whole-layer call and the single-trigger call are the same derivation. If they were not,
	 * a consumer that asked about one act would disagree with a screen that listed them all.
	 */
	@Test
	void oneTriggerAloneAgreesWithTheWholeLayer() {
		for (int ordinal = 0; ordinal < 500; ordinal++) {
			FigureId id = FigureId.of(REGION, ordinal);
			EthicLayer layer = derive(ordinal, DWARF, SEED);

			for (Identifier trigger : ETHICS.triggers()) {
				assertEquals(layer.stance(trigger),
						PersonalEthics.derive(ETHICS, id, DWARF, SEED, trigger),
						() -> "trigger " + trigger + " depends on how it was asked for");
			}
		}
	}

	/**
	 * Each trigger comes from its own digest, so a datapack adding a twenty-third act leaves every
	 * existing figure's position on the other twenty-two exactly as it was. Without this the
	 * registry would be frozen in practice, which is the opposite of data-driven (§E7).
	 */
	@Test
	void addingATriggerDoesNotRerollTheOnesAlreadyThere() {
		Identifier newAct = Identifier.fromNamespaceAndPath("somepack", "smuggling");

		Map<Identifier, EthicTrigger> triggers = new java.util.LinkedHashMap<>();

		for (Identifier trigger : ETHICS.triggers()) {
			triggers.put(trigger, ETHICS.trigger(trigger).orElseThrow());
		}

		triggers.put(newAct, new EthicTrigger(newAct));

		Ethics widened = Ethics.of(triggers, stanceTable());

		for (int ordinal = 0; ordinal < 500; ordinal++) {
			FigureId id = FigureId.of(REGION, ordinal);

			for (Identifier trigger : ETHICS.triggers()) {
				assertEquals(PersonalEthics.derive(ETHICS, id, DWARF, SEED, trigger),
						PersonalEthics.derive(widened, id, DWARF, SEED, trigger),
						() -> "adding " + newAct + " moved this figure's position on " + trigger);
			}
		}
	}

	/** The three declared inputs, each shown to matter. A fourth would have to be argued for. */
	@Test
	void identityRaceAndWorldSeedEachChangeTheAnswer() {
		Set<EthicLayer> byRace = new HashSet<>();
		Set<EthicLayer> bySeed = new HashSet<>();
		Set<EthicLayer> byFigure = new HashSet<>();

		for (int ordinal = 0; ordinal < 400; ordinal++) {
			byFigure.add(derive(ordinal, DWARF, SEED));
			byRace.add(derive(ordinal, ELF, SEED));
			bySeed.add(derive(ordinal, DWARF, ~SEED));
		}

		// Not "every layer differs" — most are empty, so most are equal. What must differ is the
		// population: the same ids in another world, or another body, are not the same people.
		assertNotEquals(overrideCount(DWARF, SEED), overrideCount(ELF, SEED),
				"race is in the digest but changes nothing");
		assertNotEquals(overrideCount(DWARF, SEED), overrideCount(DWARF, ~SEED),
				"the world seed is in the digest but changes nothing");
		assertTrue(byFigure.size() > 1 && byRace.size() > 1 && bySeed.size() > 1);
	}

	/**
	 * The inputs §E5 rules out are ruled out structurally: the signature has nowhere to put a birth
	 * year, a site or a profession, and no field caches a figure.
	 */
	@Test
	void nothingMutableCanReachTheDerivation() {
		for (var method : PersonalEthics.class.getDeclaredMethods()) {
			for (Class<?> parameter : method.getParameterTypes()) {
				assertFalse(parameter.getName().contains("figure.Figure"),
						() -> "PersonalEthics." + method.getName() + " takes a whole figure; birth "
								+ "year, home site and profession all change, and a conscience that "
								+ "changed with them would not be derivable from identity (§E5)");
			}
		}

		for (Field field : PersonalEthics.class.getDeclaredFields()) {
			assertTrue(java.lang.reflect.Modifier.isStatic(field.getModifiers())
							&& java.lang.reflect.Modifier.isFinal(field.getModifiers()),
					() -> "PersonalEthics." + field.getName() + " is state; a cache keyed by id "
							+ "belongs to the caller that owns the figures, not to the derivation");
		}
	}

	/**
	 * Pins the derivation. A change here rewrites every figure's conscience in every existing world
	 * — which costs no save migration, because nothing is stored, but does silently change who
	 * everyone is, so it should be a decision rather than a diff nobody noticed.
	 */
	@Test
	void derivationIsPinnedToTheSchemeVersion() {
		assertEquals("dwarfcraft:personalethics:1", PersonalEthics.SCHEME);
		assertEquals(64, PersonalEthics.OVERRIDE_ODDS);

		FigureId id = FigureId.fromUuid(
				new java.util.UUID(0x0123_4567_89AB_CDEFL, 0xFEDC_BA98_7654_3210L));

		// Computed independently of this code from the documented scheme, not copied out of a run.
		// In the world seeded 0 this person is nobody unusual at all — the common case.
		assertTrue(PersonalEthics.derive(ETHICS, id, DWARF, 0L).isEmpty());

		// In the world seeded 18 the same id is an outlier on exactly two acts.
		EthicLayer outlier = PersonalEthics.derive(ETHICS, id, DWARF, 18L);

		assertEquals(2, outlier.size());
		assertEquals(Optional.of(stance("punish_reprimand")), outlier.stance(trigger("slavery")));
		assertEquals(Optional.of(stance("punish_exile")), outlier.stance(trigger("treason")));
	}

	@Test
	void aTriggerNobodyRegisteredIsNotAnOverride() {
		assertEquals(Optional.empty(), PersonalEthics.derive(ETHICS, FigureId.of(REGION, 0), DWARF,
				SEED, Identifier.fromNamespaceAndPath("somepack", "jaywalking")));
	}

	@Test
	void nullsAreCallerBugsRatherThanStates() {
		FigureId id = FigureId.of(REGION, 0);

		assertThrows(NullPointerException.class, () -> PersonalEthics.derive(null, id, DWARF, SEED));
		assertThrows(NullPointerException.class, () -> PersonalEthics.derive(ETHICS, null, DWARF, SEED));
		assertThrows(NullPointerException.class, () -> PersonalEthics.derive(ETHICS, id, null, SEED));
		assertThrows(NullPointerException.class,
				() -> PersonalEthics.derive(ETHICS, id, DWARF, SEED, null));
	}

	/** A table with nothing but the fallback in it has no position to hand anyone (§E2). */
	@Test
	void aTableWithOnlyTheFallbackRefusesToDeriveAnything() {
		Map<Identifier, EthicTrigger> triggers = Map.of(trigger("theft"),
				ETHICS.trigger(trigger("theft")).orElseThrow());
		Ethics degenerate = Ethics.of(triggers,
				Map.of(Ethics.NOT_APPLICABLE, ETHICS.notApplicable()));

		// Not every figure draws an override, so this asks the one that certainly does.
		FigureId outlier = firstOverriding(degenerate);

		assertThrows(IllegalArgumentException.class,
				() -> PersonalEthics.derive(degenerate, outlier, DWARF, SEED));
	}

	private static FigureId firstOverriding(Ethics table) {
		for (int ordinal = 0; ordinal < FIGURES; ordinal++) {
			FigureId id = FigureId.of(REGION, ordinal);

			if (!PersonalEthics.derive(ETHICS, id, DWARF, SEED, trigger("theft")).isEmpty()) {
				return id;
			}
		}

		throw new AssertionError("no figure in " + FIGURES + " overrides theft");
	}

	private static int overrideCount(Identifier race, long worldSeed) {
		int total = 0;

		for (int ordinal = 0; ordinal < 2000; ordinal++) {
			total += PersonalEthics.derive(ETHICS, FigureId.of(REGION, ordinal), race, worldSeed).size();
		}

		return total;
	}

	private static Map<Identifier, EthicStance> stanceTable() {
		Map<Identifier, EthicStance> stances = new java.util.LinkedHashMap<>();

		for (EthicStance stance : ETHICS.continuum()) {
			stances.put(stance.id(), stance);
		}

		return stances;
	}

	private static EthicLayer derive(int ordinal, Identifier race, long worldSeed) {
		return PersonalEthics.derive(ETHICS, FigureId.of(REGION, ordinal), race, worldSeed);
	}

	private static EthicStance stance(String path) {
		return ETHICS.stance(Identifier.fromNamespaceAndPath("dwarfcraft", path)).orElseThrow();
	}

	private static Identifier trigger(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
