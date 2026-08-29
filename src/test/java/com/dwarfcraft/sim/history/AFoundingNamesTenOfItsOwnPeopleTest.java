package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.deity.Pantheon;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.DeityId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.ethics.ShippedRegistries;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * F2.9: population, offices, cohort — in that order, and the order is the mechanism (§59.5, §59.6,
 * §59.7).
 *
 * <p>A settlement is seeded with ninety to a hundred and ten anonymous people; the vacancy pass
 * takes one of them and makes him the officeholder; the founder cohort takes nine more. What comes
 * out is <b>ten named people including the officeholder</b>, standing on the eighty or ninety who
 * were never named, and the first household in world history forms afterwards through the ordinary
 * marriage scheduler.
 *
 * <p>Each of the four assertions below fails on a different implementation of the same feature:
 * minting the cohort before seating the ruler gives eleven; pairing the founders gives a settlement
 * whose marriage pool is already spent; folding the {@code min} to a nine gives a monument a
 * founding population; and forgetting the membership links gives nine people no roster can see.
 */
class AFoundingNamesTenOfItsOwnPeopleTest {
	private static final long SEED = 0x2F9_0000L;

	private static final Path FOUNDER =
			Path.of("src/main/java/com/dwarfcraft/sim/history/CivFounder.java");

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	private static final Races PEOPLES = ShippedRaces.load();

	// ---- The roster ----

	/**
	 * <b>Ten, officeholder included, and asserted as a roster size rather than as a count of
	 * founders.</b>
	 *
	 * <p>That is the whole of what distinguishes this from an implementation that mints ten founders
	 * and seats a ruler afterwards: such a build produces a perfectly good cohort of ten and a
	 * civilization of eleven named people, and every test written as {@code cohort.size() == 10}
	 * passes on it. DF's {@code 10 −} term subtracts a roster the vacancy pass has already pushed
	 * onto, so the number that has to be checked is the roster's.
	 */
	@Test
	void everyFoundingNamesTenPeopleAndOneOfThemHoldsTheOffice() {
		List<CivFounder.Founding> founded = found();

		assertFalse(founded.isEmpty(), "the founding seated nobody, so nothing below is measured");

		for (CivFounder.Founding founding : founded) {
			assertEquals(CivFounder.FOUNDING_ROSTER, founding.roster().size(),
				"a civilization was founded with " + founding.roster().size() + " named people. "
						+ "Eleven means the cohort was minted before the seat was filled and the "
						+ "officeholder was not charged against the ten (§59.7)");

			assertEquals(founding.ruler(), founding.roster().getFirst(),
				"the officeholder is not the first name on the roster; §59.6 runs before §59.7 and "
						+ "the order is what makes the ten include him");

			assertEquals(CivFounder.FOUNDING_ROSTER - 1, founding.cohort().size(),
				"the cohort came out the wrong size for a roster that is the right size, which "
						+ "means the two are being counted separately");
		}
	}

	/**
	 * <b>And the world's roster query agrees with the founding's own count.</b> The founding counts
	 * drafts it is holding; {@link WorldHistory#rosterOf} rebuilds the same list out of the committed
	 * record, and the two are different code over different data.
	 *
	 * <p>This is the assertion that would catch a cohort minted and committed without its membership
	 * links: the founding would say ten and the world would say one, and everything that reads the
	 * world — {@link Dissolution}, the ageing pass, the work-lists — would agree with the world.
	 */
	@Test
	void theWorldsRosterIsTheFoundingsRoster() {
		List<CivFounder.Founding> founded = found();
		FoundingCommit commit = FoundingCommit.of(founded);
		WorldHistory history = commit.chronicle().state();

		for (CivFounder.Founding founding : founded) {
			List<FigureId> expected = new ArrayList<>();
			founding.roster().forEach(draft -> expected.add(draft.id()));

			assertEquals(expected, history.rosterOf(founding.civilization().id()),
				"the committed world's roster is not the roster the founding minted; a member is on "
						+ "an entity's list through its MEMBER link (§59.7) and nine of these people "
						+ "hold no office to be found by");
		}
	}

	// ---- Who the founders are ----

	/**
	 * <b>Unpaired, unrelated, childless adults of one race</b> (§59.7).
	 *
	 * <p>The family half is asserted as an absence with a presence beside it, because "no founder has
	 * a spouse" is trivially true of a tree that writes no relationships at all: the deity link is
	 * the one relationship the founding <em>does</em> write, so the same walk that finds no kin finds
	 * a god.
	 */
	@Test
	void everyFounderIsAnUnpairedUnrelatedChildlessAdultOfTheSettlementsRace() {
		for (CivFounder.Founding founding : found()) {
			Race people = PEOPLES.get(founding.civilization().race()).orElseThrow();

			for (FigureDraft founder : founding.roster()) {
				assertEquals(founding.civilization().race(), founder.race(),
					"a settlement of " + founding.civilization().race() + " was founded by a "
							+ founder.race() + "; a pool holds one race tag (§59.5), so a cohort of "
							+ "two peoples is not something a founding can pay for");

				int age = CivFounding.FOUNDING_YEAR - founder.birthYear();

				assertTrue(people.isAdult(age),
					() -> "a founder was minted at " + age + ", below " + people.id()
							+ "'s adulthood; the cohort is drawn in the STANDARD adult band");

				people.lifespan().ifPresent(band -> assertTrue(age < band.min(),
					() -> "a founder was minted at " + age + " against a people whose earliest death "
							+ "by age is " + band.min() + "; he is past his own deadline before the "
							+ "world starts"));

				assertEquals(founding.site().id(), founder.homeSite().orElseThrow(
						() -> new AssertionError("a founder lives nowhere, in a settlement that paid "
								+ "for them out of its own headcount (§S3.4)")),
					"a founder was withdrawn from one settlement and lives in another");
			}
		}

		// The absence, said where it can be said: no link kind the founding writes is a kin link, and
		// there is no writer of one on this path at all.
		assertEquals(List.of("MEMBER", "DEITY"),
				List.of(EntityLinkKind.values()).stream().map(Enum::name).toList(),
			"a founding-path link kind was added; if it is kin, §59.7's whole finding is that this "
					+ "path has no MOTHER, FATHER, SPOUSE or CHILD writer and no pairing step");
	}

	/**
	 * <b>Three ties per founder: two memberships and one god.</b>
	 *
	 * <p>The membership count is two because a year-1 founding has exactly two entities to belong to
	 * — the polity and the government of its site. DF allows up to three and writes what it has.
	 */
	@Test
	void everyFounderCarriesItsMembershipsAndOneGod() {
		for (CivFounder.Founding founding : found()) {
			Set<Integer> worshipStrengths = new HashSet<>();
			Set<DeityId> gods = new LinkedHashSet<>();

			Pantheon pantheon = Pantheon.of(founding.civilization().id(),
					PEOPLES.get(founding.civilization().race()).orElseThrow().language(),
					TABLES.requireLexicon(), TABLES.requireGrammar());

			for (FigureDraft figure : founding.roster()) {
				List<FigureEntityLink> held = linksOf(founding, figure.id());
				List<EntityId> members = new ArrayList<>();
				List<FigureEntityLink> worship = new ArrayList<>();

				for (FigureEntityLink link : held) {
					if (link.kind() == EntityLinkKind.MEMBER) {
						members.add(link.entity());
						assertEquals(FigureEntityLink.MAXIMUM, link.strength(),
							"a founding membership was written below the maximum (§59.7)");
					} else {
						worship.add(link);
					}
				}

				assertEquals(List.of(founding.civilization().id(), founding.government().id()),
						members,
					"a founder does not belong to both the civilization and the government of the "
							+ "site it stands on, in that order (§59.7)");

				if (figure.equals(founding.ruler())) {
					assertTrue(worship.isEmpty(),
						"the officeholder was given a deity link. §59.7's one relationship call is "
								+ "inside the cohort loop, and the vacancy pass that mints him runs "
								+ "above it (§59.6)");
					continue;
				}

				assertEquals(1, worship.size(),
					"a founder holds " + worship.size() + " deity links; §59.7 draws exactly one");

				FigureEntityLink god = worship.getFirst();

				assertTrue(god.entity() instanceof DeityId,
					"a worship link points at something that is not a god: " + god.entity());
				assertTrue(pantheon.god((DeityId) god.entity()).isPresent(),
					"a founder worships a god outside their own civilization's pantheon, which means "
							+ "the pantheon is not derivable from the civilization it belongs to");

				assertTrue(god.strength() >= 1 && god.strength() <= FigureEntityLink.MAXIMUM,
					"a worship link at strength " + god.strength() + "; DF draws uniform(0..99) + 1");

				worshipStrengths.add(god.strength());
				gods.add((DeityId) god.entity());
			}

			// The point of drawing per figure rather than per civilization: nine founders of one
			// settlement do not all believe the same thing to the same degree (§59.7).
			assertNotEquals(1, worshipStrengths.size(),
				"every founder of one settlement worships at the same strength, so the draw is per "
						+ "civilization and worship is uniform from year 0");
			assertTrue(gods.size() > 1,
				"every founder of one settlement worships the same god; a pantheon of "
						+ pantheon.size() + " and nine independent draws should not converge");
		}
	}

	// ---- The bound ----

	/**
	 * <b>The min is a min.</b> It never binds on this door — a settlement founded at ninety leaves
	 * forty-four after the officeholder and the nine always wins — which is exactly why an
	 * implementation is tempted to write the nine and delete the arithmetic.
	 *
	 * <p>So it is driven at populations this door cannot produce, which is the only way to test a
	 * clause whose whole point is that it binds somewhere else: DF's lair shrine is founded at five
	 * and gets two founders, and its monument is founded at zero and gets none.
	 */
	@Test
	void theCohortBoundIsTheMinAndNotANine() {
		assertEquals(9, CivFounder.cohortSize(1, 89),
			"a settlement founded at ninety did not seat a full cohort; the left-hand term is what "
					+ "binds on this door");
		assertEquals(9, CivFounder.cohortSize(1, 109),
			"the top of the year-1 band did not seat a full cohort either");

		assertEquals(2, CivFounder.cohortSize(1, 4),
			"a lair shrine founded at five allows two founders (§59.7). Four means the right-hand "
					+ "term was dropped, nine means the whole min was folded to a constant");

		assertEquals(0, CivFounder.cohortSize(1, 0),
			"a monument founded at nothing allows no founders at all, so the cohort loop is skipped "
					+ "outright. Anything above zero here is a founding population invented for a "
					+ "place that was never a settlement");

		assertEquals(0, CivFounder.cohortSize(CivFounder.FOUNDING_ROSTER, 100),
			"a founding whose vacancy pass had already filled the whole roster drew more people "
					+ "anyway; the left-hand term is not being read");
	}

	/**
	 * <b>And the term is read off the roster rather than written as a nine.</b> A source scan,
	 * because the arithmetic above passes on an implementation that computes the right answer from
	 * two hardcoded numbers.
	 */
	@Test
	void theBoundIsWrittenAsArithmeticOverTheRoster() {
		String source = read(FOUNDER);
		int body = source.indexOf("static int cohortSize(");

		assertTrue(body > 0, "cohortSize is gone; the bound moved and this guard is measuring nothing");

		String method = source.substring(body, source.indexOf('}', body));

		assertTrue(method.contains("Math.min("),
			"the cohort bound no longer takes a minimum of two terms (§59.7): " + method);
		assertTrue(method.contains("FOUNDING_ROSTER - rosterSize"),
			"the left-hand term is not ten less the roster; a literal nine would give a monument a "
					+ "founding population the day this door is called for one: " + method);
		assertTrue(method.contains("available / 2"),
			"the right-hand term is not half the remaining headcount: " + method);
	}

	// ---- The headcount ----

	/**
	 * <b>Every name is a withdrawal, and the settlement is short exactly ten afterwards</b> (§S3.4,
	 * D16). Asserted as the pair rather than as a decrement: a pool that went down by ten with nine
	 * figures minted is spurious extinction, and it presents as a dissolution bug in a system that
	 * has nothing to do with it.
	 */
	@Test
	void thePoolIsSeededFirstAndEveryNameComesOutOfIt() {
		List<CivFounder.Founding> founded = found();
		PopulationPoolData pools = FoundingCommit.of(founded).pools();

		for (CivFounder.Founding founding : founded) {
			assertTrue(founding.population() >= CivFounder.YEAR_ONE_POPULATION_MIN
					&& founding.population() <= CivFounder.YEAR_ONE_POPULATION_MAX,
				"a settlement was founded holding " + founding.population() + ", outside year-1 "
						+ "placement's 90–110 family (§59.5)");

			assertEquals(founding.population(), pools.base(founding.site().id()),
				"the settlement's base is not what the founding seeded; the pair is written equal at "
						+ "birth and only current moves (§59.5)");

			assertEquals(founding.roster().size(), pools.withdrawn(founding.site().id()),
				"the settlement is short " + pools.withdrawn(founding.site().id()) + " people and "
						+ founding.roster().size() + " of them have names. An unpaired decrement is "
						+ "spurious extinction (D16)");

			assertEquals(founding.civilization().race(), pools.race(founding.site().id()).orElseThrow(),
				"the settlement's people is not its founder's");
		}
	}

	// ---- fixtures ----

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}

	private static List<FigureEntityLink> linksOf(CivFounder.Founding founding, FigureId figure) {
		List<FigureEntityLink> held = new ArrayList<>();

		for (FigureEntityLink link : founding.bonds()) {
			if (link.figure().equals(figure)) {
				held.add(link);
			}
		}

		return held;
	}

	private static List<CivFounder.Founding> found() {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(SEED, 0, CivilizationCount.CAP, TABLES, TEMPLATES,
					ShippedRegistries.values(), extent(4), RegionSurvey.UNSURVEYED,
					TestGround.EVERYWHERE, stream).placement().founded();
		}
	}

	/** A square civilized world, every region inside it civilized. */
	private static CivilizedExtent extent(int radius) {
		Set<RegionPos> regions = new HashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new RegionPos(x, z));
			}
		}

		return new CivilizedExtent(radius, regions);
	}
}
