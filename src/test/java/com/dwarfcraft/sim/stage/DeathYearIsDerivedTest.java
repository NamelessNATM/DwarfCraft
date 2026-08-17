package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.race.Race;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * <b>A2's done criterion, and the guards that replaced {@code nothingRollsALifespan}.</b>
 *
 * <p>§A7.1 forbade a pre-rolled span outright and was enforced by grepping for the word
 * {@code lifespan} — the word being the concept. §A7.2 amended it: a <em>derived</em> death year is
 * permitted, a real cause landing first wins unconditionally, and the derived year is consulted only
 * for a figure still alive. That makes the word guard useless in both directions — it would forbid a
 * spelling of something now allowed, while a class called {@code DeathYear} would sail past it.
 *
 * <p>Two guards replace it, and neither is satisfied by renaming anything:
 *
 * <ul>
 * <li><b>Nothing persists a death year.</b> Checked as a value and not as a field name: a living
 * figure's derived year is a number, and that number appears nowhere in the bytes a save writes.
 * <li><b>Nothing outside the natural-death check reads one.</b> The load-bearing one — it is what
 * keeps a derived year out of prose, planning, a command and anything else a player can see. The
 * scan is built from {@link Class#getSimpleName()}, so renaming either class renames the pattern
 * with it, and it fails on zero readers as well as on two.
 * </ul>
 *
 * <p>The rest is the positive half: the same figure gets the same year whenever it is asked and
 * whatever the world has done to them since, and the draw covers the range their people declares.
 */
class DeathYearIsDerivedTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);
	private static final SiteId SITE = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final Race DWARVES = new Race(DWARF, id("dwarvish"), 150, 170, 12);
	private static final Race.Lifespan BAND = DWARVES.lifespan().orElseThrow();

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/** No year goes in, so no year can come out different. Asked twice, asked a century apart. */
	@Test
	void theSameFigureYieldsTheSameYear() {
		FigureId figure = FigureId.of(REGION, 7);

		int first = NaturalDeath.yearOf(figure, DWARVES, 1102);
		int again = NaturalDeath.yearOf(figure, DWARVES, 1102);

		assertEquals(first, again);
		assertEquals(first, NaturalDeath.yearOf(FigureId.fromUuid(figure.uuid()), DWARVES, 1102),
			"the year follows the identity, so an id rebuilt from its bytes answers the same");
	}

	/**
	 * And a save round-trip changes nothing, because it carries nothing to change: the record that
	 * comes back out of the bytes derives the year the record that went in did.
	 */
	@Test
	void aSaveRoundTripChangesNothing() {
		FigureLedgerData ledger = ledgerOf(2);
		List<Figure> before = ledger.entries();

		Tag written = FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, ledger).getOrThrow();
		List<Figure> after = FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow()
				.entries();

		assertEquals(before.size(), after.size());

		for (int i = 0; i < before.size(); i++) {
			Figure reloaded = after.get(i);

			assertEquals(OptionalInt.empty(), reloaded.deathYear(),
				"a living figure came back from a save with a death year in it");
			assertEquals(NaturalDeath.yearOf(before.get(i).id(), DWARVES, before.get(i).birthYear()),
				NaturalDeath.yearOf(reloaded.id(), DWARVES, reloaded.birthYear()));
		}
	}

	/**
	 * <b>Guard one: nothing persists a death year.</b> Not "no field is called that" — the years
	 * themselves are looked for in what the save writes, so storing one under any name, in any
	 * shape, in any record fails this.
	 */
	@Test
	void nothingPersistsADeathYear() {
		FigureLedgerData ledger = ledgerOf(40);
		String written = FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, ledger).getOrThrow()
				.toString();

		Set<Integer> leaked = new TreeSet<>();

		for (Figure figure : ledger.entries()) {
			int year = NaturalDeath.yearOf(figure.id(), DWARVES, figure.birthYear());

			// The control: a year that is stored — the birth year — is found by exactly this
			// search, so the negative below is an absence rather than a search that finds nothing.
			assertTrue(contains(written, figure.birthYear()),
				"the guard cannot see a year that is actually written; it would pass over anything");

			if (contains(written, year)) {
				leaked.add(year);
			}
		}

		assertEquals(Set.of(), leaked,
			() -> "a save wrote the year age would kill somebody; it is derived at the point of "
					+ "asking and never recorded, because recording it would make it a prediction "
					+ "the world would then have to reconcile (§A7.2): " + written);
	}

	/**
	 * <b>Guard two, the load-bearing one: nothing outside the natural-death check reads one.</b>
	 *
	 * <p>A derived year that reached a narrator, a planner or a command would be the world telling a
	 * player when somebody is going to die — an oracle, which §2.6 of the literature work spent a
	 * system avoiding. The compiler already blocks every other package, since the derivation is
	 * package-private; this catches a second reader inside this package, and catches the derivation
	 * being deleted or left uncalled just as loudly.
	 */
	@Test
	void onlyTheNaturalDeathCheckReadsADerivedYear() {
		String derivation = NaturalDeath.class.getSimpleName();

		assertEquals(Set.of(derivation + ".java", AgingAndDeathStage.class.getSimpleName() + ".java"),
			SourceScan.filesMatching(Pattern.compile("\\b" + derivation + "\\b")),
			"a derived death year is read outside the natural-death check, or is no longer read at "
					+ "all; it is consulted for a figure still alive and by nothing else (§A7.2)");
	}

	/** The draw is uniform across the declared range, and reaches both of its ends. */
	@Test
	void theDrawCoversTheRaceRange() {
		Set<Integer> ages = new TreeSet<>();

		for (int ordinal = 0; ordinal < 2_000; ordinal++) {
			int age = NaturalDeath.ageOf(FigureId.of(REGION, ordinal), DWARVES);

			assertTrue(age >= BAND.min() && age <= BAND.max(),
				"age " + age + " is outside " + DWARVES);
			ages.add(age);
		}

		assertEquals(BAND.max() - BAND.min() + 1, ages.size(),
			"the draw did not reach every age in the range, ends included: " + ages);
	}

	/** It is that people's range: a race declaring a different band gets a different answer. */
	@Test
	void theRangeIsTheOneTheRaceDeclares() {
		Race mayflies = new Race(id("mayfly"), id("dwarvish"), 2, 4, 1);
		FigureId figure = FigureId.of(REGION, 11);

		int age = NaturalDeath.ageOf(figure, mayflies);

		assertTrue(age >= 2 && age <= 4, "a mayfly drew " + age + " out of a dwarf's range");
		assertNotEquals(NaturalDeath.ageOf(figure, DWARVES), age);
	}

	/**
	 * Two worlds, the same region coordinates, the same ordinal: different people and different
	 * years. The world seed is inside the identity — a {@link FigureId} hangs off a
	 * {@link RegionId}, which is derived from the seed — so the derivation does not have to be
	 * handed a seed the universal pass has no way to obtain.
	 */
	@Test
	void anotherWorldIsAnotherFigureAndAnotherYear() {
		FigureId here = FigureId.of(REGION, 3);
		FigureId elsewhere = FigureId.of(RegionId.of(SEED ^ 0xFFFFL, 3, -2), 3);

		assertNotEquals(here, elsewhere);
		assertNotEquals(NaturalDeath.yearOf(here, DWARVES, 1102),
			NaturalDeath.yearOf(elsewhere, DWARVES, 1102));
	}

	/** Nobody comes into the world with one: a draft is minted alive and uncommitted to an end. */
	@Test
	void nobodyIsMintedWithADeathYear() {
		for (Figure figure : ledgerOf(8).entries()) {
			assertFalse(figure.deathYear().isPresent(),
				figure.id().display() + " was minted with a death year");
		}
	}

	/**
	 * Whether {@code written} holds {@code year} as a whole number: 1252 inside 11252 is a different
	 * number, and a guard that fired on that would be noise rather than a guard.
	 */
	private static boolean contains(String written, int year) {
		return Pattern.compile("(?<![0-9])" + year + "(?![0-9])").matcher(written).find();
	}

	/** A ledger of living dwarves, recorded through the one door that records anybody (§S3.2). */
	private static FigureLedgerData ledgerOf(int people) {
		PopulationPoolData pools = new PopulationPoolData();
		pools.establish(SITE, people);
		pools.credit(SITE, DWARF, people);

		FigureLedgerData ledger = new FigureLedgerData();
		FigureLedger figures = new FigureLedger(ledger, new TombstoneLedgerData(),
				new PooledRegionStorage(pools));
		ProfessionMint mint = new ProfessionMint(figures);

		for (int ordinal = 0; ordinal < people; ordinal++) {
			mint.professionTaken(SITE, FigureDraft.living(FigureId.of(REGION, ordinal), NAME, DWARF,
					1102 + ordinal, MASON, Optional.of(SITE), Genome.EMPTY));
		}

		return ledger;
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
