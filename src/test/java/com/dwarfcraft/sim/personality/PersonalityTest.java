package com.dwarfcraft.sim.personality;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureCodecs;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

class PersonalityTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final int FIGURES = 40;

	/**
	 * The done-criterion: save, drop everything, load twice from the same bytes, and every figure
	 * has the temperament they had before — without a byte of it having been written down.
	 */
	@Test
	void theSameFigureYieldsTheSamePersonalityAcrossTwoIndependentLoads() {
		PopulationPoolData pools = new PopulationPoolData();
		pools.establish(ORIGIN, FIGURES);
		pools.credit(ORIGIN, DWARF, FIGURES);

		FigureLedgerData data = new FigureLedgerData();
		FigureLedger ledger = new FigureLedger(data, new TombstoneLedgerData(),
				new PooledRegionStorage(pools));

		Map<FigureId, Personality> beforeSaving = new HashMap<>();

		for (int ordinal = 0; ordinal < FIGURES; ordinal++) {
			Figure minted = mintInto(ledger, draft(ordinal));
			beforeSaving.put(minted.id(), Personalities.derive(minted.id()));
		}

		Tag saved = FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();

		// Two loads that share nothing but the bytes on disk.
		FigureLedgerData first = FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
		FigureLedgerData second = FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();

		assertEquals(FIGURES, first.entries().size());

		for (int i = 0; i < FIGURES; i++) {
			FigureId id = first.entries().get(i).id();

			assertEquals(id, second.entries().get(i).id());

			Personality one = Personalities.derive(id);
			Personality other = Personalities.derive(second.entries().get(i).id());

			assertEquals(one, other, "two loads disagreed about a figure's personality");
			assertEquals(beforeSaving.get(id), one, "personality changed across a save and load");
		}
	}

	/**
	 * §S8.2 against the actual bytes. A field that leaked in would be caught here rather than as a
	 * world file that quietly grew by 43%.
	 */
	@Test
	void personalityAppearsNowhereInTheSaveFormat() {
		PopulationPoolData pools = new PopulationPoolData();
		pools.establish(ORIGIN, 4);
		pools.credit(ORIGIN, DWARF, 4);

		FigureLedgerData data = new FigureLedgerData();
		TombstoneLedgerData stubs = new TombstoneLedgerData();
		FigureLedger ledger = new FigureLedger(data, stubs, new PooledRegionStorage(pools));

		for (int ordinal = 0; ordinal < 4; ordinal++) {
			mintInto(ledger, draft(ordinal));
		}

		ledger.strip(FigureId.of(REGION, 3), Optional.empty());

		String figures = FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow().toString();
		String tombstones = TombstoneLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, stubs).getOrThrow()
				.toString();

		// Stripped figures too: §S8.2 stores it for nobody, alive or dead.
		for (String written : List.of(figures, tombstones)) {
			assertFalse(written.toLowerCase(Locale.ROOT).contains("personality"),
					() -> "a personality field reached the save: " + written);

			for (Facet facet : Facet.values()) {
				assertFalse(written.contains(facet.key()),
						() -> "facet " + facet.key() + " reached the save: " + written);
			}
		}
	}

	/** The structural half: nothing can carry a personality into or out of a save. */
	@Test
	void nothingPersistableExposesOrAcceptsAPersonality() {
		List<Class<?>> persisted = List.of(Figure.class, Tombstone.class, FigureView.class,
				FigureLedgerData.class, TombstoneLedgerData.class, FigureCodecs.class);

		for (Class<?> type : persisted) {
			for (Method method : type.getDeclaredMethods()) {
				assertNotEquals(Personality.class, method.getReturnType(),
						() -> type.getSimpleName() + "." + method.getName() + " hands out a stored "
								+ "personality; §S8.2 says it is derived, not kept");

				for (Class<?> parameter : method.getParameterTypes()) {
					assertNotEquals(Personality.class, parameter,
							() -> type.getSimpleName() + "." + method.getName() + " takes a "
									+ "personality, so something is trying to set one");
				}
			}
		}

		// No codec anywhere in the personality package: there is nothing to serialize it with.
		for (Class<?> type : List.of(Personality.class, Personalities.class, Facet.class)) {
			for (Field field : type.getDeclaredFields()) {
				assertFalse(field.getType().getName().startsWith("com.mojang.serialization"),
						() -> type.getSimpleName() + "." + field.getName() + " is a codec; §S8.2 "
								+ "means there is nothing to encode");
			}
		}

		// And nobody can hand-build one that the derivation would disagree with.
		assertEquals(0, Personality.class.getConstructors().length);

		for (Constructor<?> constructor : Personality.class.getDeclaredConstructors()) {
			assertFalse(Modifier.isPublic(constructor.getModifiers()));
		}
	}

	/**
	 * Pins the derivation. A change here re-rolls every figure in every existing world — which costs
	 * no save migration (nothing is stored) but does silently change who everyone is, so it should
	 * be a decision rather than a diff nobody noticed.
	 */
	@Test
	void derivationIsPinnedToTheSchemeVersion() {
		assertEquals("dwarfcraft:personality:1", Personalities.SCHEME);

		FigureId id = FigureId.fromUuid(new UUID(0x0123_4567_89AB_CDEFL, 0xFEDC_BA98_7654_3210L));
		Personality personality = Personalities.derive(id);

		// Computed independently of this code from the documented scheme, not copied out of a run.
		assertEquals(74, personality.value(Facet.BRAVERY));
		assertEquals(36, personality.value(Facet.TEMPER));
		assertEquals(16, personality.value(Facet.GREED));
		assertEquals(39, personality.value(Facet.LOYALTY));
		assertEquals(90, personality.value(Facet.CURIOSITY));
		assertEquals(12, personality.value(Facet.INDUSTRY));
		assertEquals(65, personality.value(Facet.SOCIABILITY));
		assertEquals(68, personality.value(Facet.PIETY));
	}

	/**
	 * Each facet comes from its own key, so adding a ninth axis later leaves the other eight exactly
	 * as they were. Without this the enum would be frozen in practice.
	 */
	@Test
	void facetsAreDerivedIndependentlyOfEachOther() {
		for (int ordinal = 0; ordinal < 200; ordinal++) {
			FigureId id = FigureId.of(REGION, ordinal);
			Personality personality = Personalities.derive(id);

			for (Facet facet : Facet.values()) {
				assertEquals(personality.value(facet), Personalities.derive(id, facet),
						() -> "facet " + facet.key() + " depends on how it was asked for");
			}
		}
	}

	@Test
	void everyValueIsInRangeAndFiguresDifferFromOneAnother() {
		Set<Personality> distinct = new HashSet<>();
		long[] totals = new long[Facet.values().length];
		int samples = 5000;

		for (int ordinal = 0; ordinal < samples; ordinal++) {
			Personality personality = Personalities.derive(FigureId.of(REGION, ordinal));
			distinct.add(personality);

			for (Facet facet : Facet.values()) {
				int value = personality.value(facet);

				assertTrue(value >= Facet.MIN && value <= Facet.MAX,
						() -> facet.key() + " derived " + value + ", outside the declared range");
				totals[facet.ordinal()] += value;
			}
		}

		assertEquals(samples, distinct.size(), "two figures derived the same personality");

		// A derivation stuck on one part of the range would pass every test above this one.
		for (Facet facet : Facet.values()) {
			double mean = (double) totals[facet.ordinal()] / samples;

			assertTrue(mean > 45 && mean < 55,
					() -> facet.key() + " averages " + mean + "; the draw is not spread over the range");
		}
	}

	@Test
	void aStrippedFigureStillHasATemperament() {
		PopulationPoolData pools = new PopulationPoolData();
		pools.establish(ORIGIN, 1);
		pools.credit(ORIGIN, DWARF, 1);

		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
				new PooledRegionStorage(pools));
		Figure figure = mintInto(ledger, draft(0));
		Personality before = Personalities.derive(figure.id());

		ledger.strip(figure.id(), Optional.empty());
		FigureView stub = ledger.resolve(figure.id()).orElseThrow();

		assertTrue(stub.isStripped());
		assertEquals(before, Personalities.derive(stub.id()),
				"stripping took away the identity the personality is derived from");
	}

	@Test
	void anImpossiblePersonalityIsRefused() {
		assertThrows(NullPointerException.class, () -> Personalities.derive(null));
		assertThrows(NullPointerException.class,
				() -> Personalities.derive(FigureId.of(REGION, 0)).value(null));
	}

	/** Personality is derived from identity, and identity comes from the one trigger (§S3.2). */
	private static Figure mintInto(FigureLedger ledger, FigureDraft draft) {
		return new ProfessionMint(ledger).professionTaken(ORIGIN, draft);
	}

	private static FigureDraft draft(int ordinal) {
		return FigureDraft.living(FigureId.of(REGION, ordinal), NAME, DWARF, 1102,
				Identifier.withDefaultNamespace("weaponsmith"), Optional.of(ORIGIN),
				Genome.EMPTY);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
