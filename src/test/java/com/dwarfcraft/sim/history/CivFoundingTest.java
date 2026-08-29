package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.NameTypes;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionAlignment;
import com.dwarfcraft.sim.region.RegionCharacter;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.TerrainClass;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.region.TilePos;
import com.dwarfcraft.sim.region.TileProbe;
import com.dwarfcraft.sim.region.TileTerrain;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.site.Site;
import com.dwarfcraft.sim.site.SiteTypes;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.value.ValueTier;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * T3.1: §S3.3's mint, and the loop it was owed.
 *
 * <p>Three built-and-unreachable things close here and each has its own test below: {@link
 * CivPlacement} gains the {@link CivPlacement.Founder} it was built without, {@link FoundingAttempts}
 * gains a real placement to re-roll, and {@code Figure.primaryEntity} gains its first writer.
 *
 * <p>Everything here drives {@link CivFounding#place} — the seam that takes tables, an extent and a
 * stream and has no server, no ledger and no chronicle in reach. That is not a convenience: §S3.2.4
 * requires that a placement write nothing until the verdict is in, and a seam that <em>cannot</em>
 * write is a stronger statement of it than a test that checks nothing was written.
 */
class CivFoundingTest {
	private static final long SEED = 0x3C1F_0001L;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	/**
	 * §S3.3's whole list, read off one founding of the shipped default.
	 *
	 * <p>Steps 1, 3, 4, 5 and 6 are assertions here. Step 2 — the values — is asserted by its
	 * <em>absence</em> from the record and its presence at the read, which is §S3.1.2's storage rule.
	 */
	@Test
	void everyFoundingCivilizationGetsWhatSectionThreeSaysItGets() {
		CivFounding.Roster roster = place(CivilizationCount.CAP, extent(4));
		Values values = ShippedRegistries.values();

		assertEquals(CivilizationCount.CAP, roster.size(), "the dial was not seated");
		assertTrue(roster.report().placed().size() == roster.size());

		Set<RegionPos> seats = new LinkedHashSet<>();

		for (CivFounder.Founding founding : roster.founded()) {
			Civilization civ = founding.civilization();
			Race people = people(civ.race());

			// 1. A template, by reference, and one the pool actually holds.
			assertTrue(TEMPLATES.get(civ.template()).isPresent(),
					civ.template() + " is not a template this world could have drawn");

			// 2. Values, which are nowhere on the record and resolve from the id anyway (§S3.1.2).
			assertEquals(ValueTier.ENTITY, civ.values(values, TEMPLATES).tier());

			// 3. A name, of the civilization type, composed in the tongue of the people that founded
			// it — the class C row that has had no live consumer until this task (§S10.17).
			assertEquals(NameTypes.CIVILIZATION, civ.name().nameType());
			assertEquals(people.language(), civ.name().language());
			assertFalse(civ.name().parts().isEmpty());

			// 4. A founding site: a real settlement, secured before the record above it existed, on a
			// civilized region — and in a world with room, one no other civilization took. Where it
			// stands is the site's position: the record itself has no seat field to disagree with it
			// (F1.1), and where the civilization is seated is the capital bit below.
			RegionPos where = founding.site().position();

			assertTrue(extent(4).contains(where), where + " is outside the civilized world");
			assertTrue(seats.add(where), "two civilizations were seated at " + where
					+ " in a world with room to spread; the crowding penalty is not being applied");
			assertEquals(Optional.of(founding.site().id()), roster.links().seatOf(civ.id()),
					civ.id().display() + " is not seated at the site it founded. The seat is the "
							+ "capital bit on the civ-to-site link and there is no scalar (D14)");
			assertEquals(Optional.of(civ.id()), founding.site().maker(),
					"the site does not record the civilization that built it");
			assertEquals(CivFounding.FOUNDING_YEAR, founding.site().foundedYear());
			assertEquals(people.language(), founding.site().name().language(),
					"a settlement is named in a tongue its founders do not speak");

			// 5. Territory: the disc it reaches and the region it holds, both stamped at that site
			// and clipped to the civilized world (§S3.4, §59.11).
			assertEquals(Set.of(founding.site().position()), founding.claim().territory(),
					civ.id().display() + " holds ground that is not where it was founded");
			assertTrue(founding.claim().influence().contains(where),
					civ.id().display() + " does not reach the region it was founded in");
			assertTrue(extent(4).civilized().containsAll(founding.claim().influence()),
					civ.id().display() + " claims a region outside the civilized world");

			// 6. A ruler, of its people, alive, bound to it, and holding no role they never took.
			FigureDraft ruler = founding.ruler();
			assertEquals(people.id(), ruler.race());
			assertFalse(ruler.isDead());
			assertEquals(ActorDrafts.UNEXPLAINED, ruler.profession());
			assertEquals(civ.id(), founding.reign().civ());
			assertEquals(ruler.id(), founding.reign().ruler());
			assertTrue(founding.reign().ruledIn(CivFounding.FOUNDING_YEAR));
		}
	}

	/**
	 * T1.5's slot, written. It had a mechanism, a resolver and a value chain and no producer at all;
	 * this is the producer, and what it puts there is the civilization the ruler founded.
	 */
	@Test
	void theRulerIsBoundToTheCivilizationTheyFounded() {
		for (CivFounder.Founding founding : place(CivilizationCount.CAP, extent(4)).founded()) {
			EntityId bound = founding.ruler().primaryEntity().orElseThrow(
					() -> new AssertionError("a founding ruler belongs to nothing"));

			assertEquals(founding.civilization().id(), bound);
			assertTrue(bound instanceof CivId, "the slot took something that is not a civilization");
		}
	}

	/**
	 * A ruler is an adult in year 1, so they were born before the world's history starts. Negative
	 * birth years are the honest encoding of that and not an off-by-one — DF's founding figures have
	 * the same property.
	 */
	@Test
	void aFoundingRulerWasBornBeforeTheWorldsHistory() {
		for (CivFounder.Founding founding : place(CivilizationCount.CAP, extent(4)).founded()) {
			FigureDraft ruler = founding.ruler();
			Race people = people(founding.civilization().race());

			assertTrue(ruler.birthYear() < CivFounding.FOUNDING_YEAR,
					"a ruler seated in year 1 was born in year " + ruler.birthYear());
			assertTrue(people.isAdult(ruler.ageIn(CivFounding.FOUNDING_YEAR)),
					"the first ruler of a civilization is a child");
		}
	}

	/**
	 * Rulers are not all the same person and not all the same age. The first is a property of the
	 * ids — a world-scale ordinal per civilization — and the second is the one draw {@link CivFounder}
	 * makes about them.
	 */
	@Test
	void everyRulerIsTheirOwnPerson() {
		List<CivFounder.Founding> founded = place(CivilizationCount.CAP, extent(4)).founded();

		Set<FigureId> ids = new HashSet<>();
		Set<Integer> ages = new HashSet<>();

		for (CivFounder.Founding founding : founded) {
			assertTrue(ids.add(founding.ruler().id()), "two civilizations share a ruler");
			ages.add(founding.ruler().birthYear());
		}

		assertTrue(ages.size() > 1, "every founding ruler in the world is exactly the same age");
	}

	/**
	 * <b>F1.2's rework, at its sharpest case.</b> A world of one civilized region is asked for the
	 * whole dial and founds the whole dial — every civilization seated in that one region, crowded
	 * and complete.
	 *
	 * <p>This used to be the mint's one failure and the whole reason
	 * {@code RejectReason.NO_PLACEMENT_LOCATIONS} was raisable: seats were dealt one to a region, so
	 * a world with fewer regions than the dial ran out and stalled — and {@link CivFounding} had to
	 * refuse such a world outright, before the first attempt, because every derived attempt would
	 * stall identically behind a loading screen with no end. Crowding is a penalty rather than an
	 * exclusion, so there is nothing to run out of, nothing to stall on, and nothing to refuse.
	 */
	@Test
	void aWorldOfOneRegionStillFoundsTheWholeDial() {
		FoundingAttempts.Placed<CivFounding.Roster> placed = placement(CivilizationCount.CAP, extent(0));
		CivFounding.Roster roster = placed.placement();

		assertEquals(1, roster.seats(), "a radius-zero world is the origin region alone");
		assertEquals(CivilizationCount.CAP, roster.size(),
				"a world with one region to spread over founded fewer than it was asked for");
		assertFalse(roster.report().stalled());
		assertEquals(Set.of(), placed.raised(), "a crowded world is a state and not a reason");

		for (CivFounder.Founding founding : roster.founded()) {
			assertEquals(new RegionPos(0, 0), founding.site().position(),
					"a civilization was founded outside the world's one region");
		}
	}

	/**
	 * And the crowding is spread rather than stacked: with room to spare, no region takes a second
	 * civilization while a region with none is still on the table.
	 *
	 * <p>That is what the quartering buys and it is why it is a score rather than an exclusion — an
	 * empty region outranks a settled one at every dial, so the shape of a roomy world is unchanged
	 * from the exclusive pool's, and only the world that used to fail behaves differently.
	 */
	@Test
	void aWorldWithRoomSpreadsBeforeItStacks() {
		Map<RegionPos, Integer> residents = new HashMap<>();

		for (CivFounder.Founding founding : place(CivilizationCount.CAP, extent(4)).founded()) {
			residents.merge(founding.site().position(), 1, Integer::sum);
		}

		assertEquals(CivilizationCount.CAP, residents.size(),
				"two civilizations shared a region in a world with " + extent(4).size()
						+ " of them; the crowding penalty is not being applied");
	}

	/** The dial at its bottom: no civilizations, no seats drawn, and nothing raised. */
	@Test
	void aDialOfNoneFoundsNothingAndRaisesNothing() {
		FoundingAttempts.Placed<CivFounding.Roster> placed =
				placement(CivilizationCount.NONE, extent(4));

		assertTrue(placed.placement().founded().isEmpty());
		assertTrue(placed.raised().isEmpty(), "a world asked for none succeeded at having none");
		assertFalse(placed.placement().report().stalled());
	}

	/**
	 * One seed, one attempt, one world. Everything a founding decides — which template sits where,
	 * what it is called, who rules it — is a function of the seed and the attempt index and of nothing
	 * else, which is what makes a Minecraft seed a promise the re-roll does not break (§S3.2.4).
	 */
	@Test
	void oneSeedAndOneAttemptAlwaysProduceTheSameWorld() {
		assertEquals(place(CivilizationCount.CAP, extent(4)).founded(),
				place(CivilizationCount.CAP, extent(4)).founded());
	}

	/** And a different attempt of the same seed is a different world, which is what a re-roll is for. */
	@Test
	void aLaterAttemptOfOneSeedIsADifferentWorld() {
		assertNotEquals(placeUnder("attempt:0").founded(), placeUnder("attempt:1").founded(),
				"two derived attempts of one seed placed identical worlds, so the re-roll re-rolls "
						+ "nothing");
	}

	/**
	 * <b>The roster is fixed at founding and is not closed.</b> Nothing in §S3.3 adds a civilization
	 * later — but the held underworld-breach path does, and a founder that numbered from zero against
	 * an empty history would have to be unpicked for it. The base is a parameter, and a founding that
	 * continues from three produces the ids a world with three already in it needs.
	 */
	@Test
	void aFoundingCanContinueAWorldThatAlreadyHasCivilizations() {
		List<CivFounder.Founding> first = place(3, extent(4)).founded();
		List<CivFounder.Founding> later = placeFrom(3, 2, extent(4)).placement().founded();

		Set<CivId> ids = new HashSet<>();

		for (CivFounder.Founding founding : first) {
			ids.add(founding.civilization().id());
		}

		for (CivFounder.Founding founding : later) {
			assertTrue(ids.add(founding.civilization().id()),
					"a continued founding re-issued " + founding.civilization().id().display());
		}

		assertEquals(CivId.of(SEED, 3), later.getFirst().civilization().id(),
				"the fourth civilization of a world is not the fourth ordinal");
	}

	// ---- fixtures ----

	/**
	 * The tile's reach into site shaping: a hall founded on highland is dug into it, and one founded
	 * on gentle ground is not (F2.3).
	 *
	 * <p><b>The flag moved down a tier and this test moved with it.</b> F2.10 answered it from the
	 * region's majority, so the contrast here was drawn between two surveys; F2.3 answers it from the
	 * tile the selector actually chose, which is what the site stands on. So the two worlds below
	 * differ in exactly one bit — whether the tile a dwarf may found on is highland — and in nothing
	 * else, not even the biome, so that nothing but the bit can account for the difference.
	 */
	@Test
	void aHallFoundedOnHighlandIsDugIntoItAndOneOnGentleGroundIsNot() {
		CivilizedExtent extent = extent(4);

		List<Site> gentle = placeOver(extent, dwarfCountry(false)).sites();
		List<Site> highland = placeOver(extent, dwarfCountry(true)).sites();

		// The depth is not the tell: year-1 founding stamps (0,1) on every mountain hall whatever its
		// ground (§59.9), which is DF's own behaviour. What the ground decides is what the hall eats.
		assertTrue(halls(gentle).stream().allMatch(site -> site.farming().smallCrops() == 0),
				"a hall founded off a mountain is growing crops underground; it has no underground");

		assertTrue(halls(highland).stream().allMatch(site -> site.farming().smallCrops() > 0),
				"a hall dug into a mountain grows nothing below it, so the chosen tile's mountain "
						+ "answer is not reaching site shaping");

		assertNotEquals(halls(gentle).getFirst().farming(), halls(highland).getFirst().farming(),
				"the same seed founded the same hall on gentle ground and on highland and got the "
						+ "same settlement; terrain is not reaching site shaping at all");
	}

	/**
	 * <b>And with the shipped data one of those two worlds is not generatable, which is the point of
	 * the filter.</b> Every biome the mountain template may found in is highland, so a dwarven hall
	 * founded at year 1 in a real world is always dug into a mountain — the founding list and the
	 * mountain tag agree, and F2.3 is what makes them agree at the same tile. The gentle arm above is
	 * a stated world, reachable by a datapack whose people founds a hall in the meadows.
	 */
	@Test
	void everyHallTheShippedWorldFoundsStandsOnGroundItsFounderNamed() {
		for (Site hall : halls(place(CivilizationCount.CAP, extent(4)).sites())) {
			assertTrue(hall.farming().smallCrops() > 0,
					"a hall founded over ground the mountain template named is not dug in; the "
							+ "founding filter and the mountain tag have come apart");
		}
	}

	private static CivFounding.Roster place(int asked, CivilizedExtent extent) {
		return placement(asked, extent).placement();
	}

	private static FoundingAttempts.Placed<CivFounding.Roster> placement(int asked,
			CivilizedExtent extent) {
		return placeFrom(0, asked, extent);
	}

	private static FoundingAttempts.Placed<CivFounding.Roster> placeFrom(int firstOrdinal, int asked,
			CivilizedExtent extent) {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(SEED, firstOrdinal, asked, TABLES, TEMPLATES,
					ShippedRegistries.values(), extent, RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream);
		}
	}

	private static List<Site> halls(List<Site> sites) {
		return sites.stream().filter(site -> SiteTypes.MOUNTAIN_HALL.equals(site.type())).toList();
	}

	/**
	 * The same founding over a stated world: every tile a biome the dwarves may found in, and
	 * {@code highland} deciding whether it is a mountain.
	 *
	 * <p>One biome everywhere rather than a mix, so the tile the selector settles on is decided by the
	 * scan and not by which of several biomes happened to fall where — the two worlds differ in the
	 * bit and in nothing else.
	 */
	private static TileProbe dwarfCountry(boolean highland) {
		return new TileProbe() {
			@Override
			public TileTerrain surveyOf(TilePos tile) {
				return new TileTerrain(TestGround.PEAKS,
						new TerrainClass(true, highland, false, RegionAlignment.NORMAL));
			}

			@Override
			public boolean buildable(TilePos tile) {
				return true;
			}
		};
	}

	private static CivFounding.Roster placeOver(CivilizedExtent extent, TileProbe ground) {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(SEED, 0, CivilizationCount.CAP, TABLES, TEMPLATES,
					ShippedRegistries.values(), extent, RegionSurvey.UNSURVEYED, ground, stream)
					.placement();
		}
	}

	private static CivFounding.Roster placeUnder(String attempt) {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push(attempt)) {
			return CivFounding.place(SEED, 0, CivilizationCount.CAP, TABLES, TEMPLATES,
					ShippedRegistries.values(), extent(4), RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream).placement();
		}
	}

	/** A square civilized world of the given radius in regions, every region inside it civilized. */
	private static CivilizedExtent extent(int radius) {
		Set<RegionPos> regions = new HashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new RegionPos(x, z));
			}
		}

		return new CivilizedExtent(radius, regions);
	}

	private static Race people(Identifier id) {
		Races races = TABLES.races();
		return races.get(id).orElseThrow(() -> new AssertionError("no people " + id));
	}
}
