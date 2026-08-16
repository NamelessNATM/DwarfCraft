package com.dwarfcraft.sim.marriage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.orientation.Attraction;
import com.dwarfcraft.sim.orientation.Interest;
import com.dwarfcraft.sim.orientation.Orientation;
import com.dwarfcraft.sim.orientation.Orientations;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.sex.Sex;
import com.dwarfcraft.sim.sex.Sexes;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The bucketed candidate pools (§3.1a, §C7).
 *
 * <p><b>What is under test is a scheduler, not a rule.</b> Every claim below is either "the draw
 * does not waste the one roll a site gets" or "the rule is still somewhere else" — and the second
 * matters as much as the first. Bucketing that quietly became the only place orientation was
 * enforced would pass the first three tests and leave the gate free to marry anybody the day
 * somebody changed a bucket.
 */
class CandidatePoolsTest {
	private static final long SEED = 0x0BE7_0BAD_5EEDL;

	private static final RegionId REGION = new RegionPos(3, -2).id(SEED);

	private static final Identifier DWARF = TestRaces.DWARF;
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final SiteId SITE = SiteId.of(REGION, 0);

	private static final Races PEOPLES = Races.of(Map.of(DWARF, TestRaces.DWARVES));

	/** Everybody an adult of one people born the same year: the gate's other four conditions pass. */
	private static final int BORN = -30;

	/** Enough that all six buckets are populated at the shipped odds, and by some margin. */
	private static final int VILLAGERS = 400;

	private static final int DRAWS = 20_000;

	/** The year everything is asked in. Nothing here depends on it beyond the gate's age check. */
	private static final int YEAR = 1;

	/**
	 * <b>The done criterion.</b> Twenty thousand draws over a real pool, and not one of them is a
	 * pair the gate refuses on orientation. Before C7 half the pairs offered were same-sex and under
	 * the shipped odds virtually none of those could marry — two thirds of every site's rolls spent
	 * on pairs that could not work.
	 *
	 * <p>The gate is asked for its <em>reason</em> and not for a boolean, because the pool is one
	 * site of unrelated same-age adults and a refusal on anything else would be a fixture problem
	 * rather than a finding. What is asserted is the one reason bucketing is supposed to have made
	 * unreachable.
	 */
	@Test
	void noPairTheDrawOffersIsEverRefusedOnOrientation() {
		List<Suitor> locals = villagers();
		CandidatePools pools = CandidatePools.of(locals, PEOPLES, YEAR);
		RandomSource random = RandomSource.create(SEED);
		int offered = 0;

		for (int draw = 0; draw < DRAWS; draw++) {
			Optional<CandidatePools.Match> match = pools.draw(random);

			if (match.isEmpty()) {
				continue;
			}

			offered++;
			Optional<Ineligibility> refusal = MarriageGate.refusal(match.get().one().life(),
					match.get().other().life(), PEOPLES, new RelationBook(), YEAR);

			assertNotEquals(Optional.of(Ineligibility.ORIENTATION), refusal,
				match.get().one() + " and " + match.get().other() + " were offered to the gate and "
						+ "refused on orientation; the second draw read a bucket the first cannot "
						+ "pair with (§C7)");
		}

		assertEquals(DRAWS, offered,
			"a pool of " + locals.size() + " villagers failed to offer a pair; the claim above held "
					+ "vacuously for " + (DRAWS - offered) + " of the draws");
	}

	/**
	 * <b>The gate still refuses on orientation, and it is still the only thing that decides.</b> The
	 * pools are handed exactly the pair the gate says no to, so a bucketing that had swallowed the
	 * rule would show up here as a gate that had stopped asking.
	 */
	@Test
	void theGateStillRefusesAPairTheBucketsWouldNeverHaveOffered() {
		List<Suitor> locals = villagers();
		Suitor one = null;
		Suitor other = null;

		// Two of the same sex who would not marry each other: the exact pair the old blind draw kept
		// handing over, found by asking rather than by picking ordinals, since sex is derived.
		search:
		for (Suitor candidate : locals) {
			for (Suitor partner : locals) {
				if (candidate != partner && sexOf(candidate) == sexOf(partner)
						&& !compatible(candidate, partner)) {
					one = candidate;
					other = partner;
					break search;
				}
			}
		}

		assertNotNull(one, "the fixture holds no incompatible same-sex pair at all");

		assertEquals(Optional.of(Ineligibility.ORIENTATION),
			MarriageGate.refusal(one.life(), other.life(), PEOPLES, new RelationBook(), YEAR),
			"the gate allowed a pair orientation forbids; the check has been left to the pools, and "
					+ "the finalisation re-validates against the gate alone (§3.1, §C2)");
	}

	/**
	 * <b>Somebody who would marry neither sex is in no bucket</b> — DF's six are the three non-empty
	 * answers crossed with two sexes, and the fourth answer has no field. They stay on the
	 * {@code single} list, because they are single and §7.2 counts them; they are simply never a
	 * candidate.
	 */
	@Test
	void aFigureWhoWouldMarryNeitherSexIsInNoBucketAndIsNeverDrawn() {
		List<Suitor> locals = villagers();
		CandidatePools pools = CandidatePools.of(locals, PEOPLES, YEAR);

		List<Suitor> marriesNobody = new ArrayList<>();
		int bucketed = 0;

		for (Suitor local : locals) {
			if (bucketOf(local).isEmpty()) {
				marriesNobody.add(local);
			} else {
				bucketed++;
			}
		}

		assertFalse(marriesNobody.isEmpty(),
			"nobody in the fixture would marry neither sex, so nothing below is tested");
		assertEquals(bucketed, pools.size(),
			"the pools hold a different number of candidates than the fixture has bucketable people");

		List<Suitor> inABucket = new ArrayList<>();

		for (CandidatePools.Bucket bucket : CandidatePools.Bucket.values()) {
			inABucket.addAll(pools.in(bucket));
		}

		for (Suitor absent : marriesNobody) {
			assertFalse(inABucket.contains(absent),
				absent + " would marry neither sex and is in a bucket anyway");
		}
	}

	/**
	 * <b>Compatibility is symmetric, and it has to be</b> (§C2). Interest is not assumed mutual, so
	 * a bucket accepts another only when both would marry on the axis their sexes put them on — and
	 * an asymmetry here would mean a figure drawn second could be offered somebody who would not
	 * have been offered them.
	 */
	@Test
	void bucketCompatibilityIsSymmetricAndSexSelectsTheAxis() {
		for (CandidatePools.Bucket one : CandidatePools.Bucket.values()) {
			for (CandidatePools.Bucket other : CandidatePools.Bucket.values()) {
				assertEquals(one.marries(other), other.marries(one),
					one + " accepts " + other + " but not the reverse; interest is not mutual by "
							+ "assumption");
			}
		}

		// The six are exactly two sexes by three answers, which is what makes them DF's six.
		Map<Sex, Integer> perSex = new EnumMap<>(Sex.class);

		for (CandidatePools.Bucket bucket : CandidatePools.Bucket.values()) {
			perSex.merge(bucket.sex(), 1, Integer::sum);
		}

		assertEquals(Map.of(Sex.MALE, 3, Sex.FEMALE, 3), perSex);
	}

	/**
	 * <b>A site can hold two singles and still have no pair to offer</b>, and that is the cost the
	 * census was told to watch (§C7). Two figures of the same sex who each marry only the other sex
	 * are a settlement with nobody to match, and the roll is spent making no match rather than
	 * making one the gate would refuse. The number that matters is marriages scheduled, not rolls
	 * skipped.
	 */
	@Test
	void twoCandidatesWhoShareNoCompatibleBucketOfferNothing() {
		List<Suitor> locals = villagers();
		Suitor one = null;
		Suitor other = null;

		for (Suitor candidate : locals) {
			if (bucketOf(candidate).orElse(null) != CandidatePools.Bucket.MALE_OTHER_SEX) {
				continue;
			}

			if (one == null) {
				one = candidate;
			} else {
				other = candidate;
				break;
			}
		}

		assertNotNull(other, "the fixture holds fewer than two men who marry only women");

		CandidatePools pools = CandidatePools.of(List.of(one, other), PEOPLES, YEAR);

		assertEquals(2, pools.size(), "both are candidates; neither is marriage-incapable");
		assertTrue(pools.draw(RandomSource.create(SEED)).isEmpty(),
			"a pair who would not marry each other was offered anyway");
	}

	/** Whether the pools would ever offer these two to each other. */
	private static boolean compatible(Suitor one, Suitor other) {
		Optional<CandidatePools.Bucket> mine = bucketOf(one);
		Optional<CandidatePools.Bucket> theirs = bucketOf(other);

		return mine.isPresent() && theirs.isPresent() && mine.get().marries(theirs.get());
	}

	private static Optional<CandidatePools.Bucket> bucketOf(Suitor suitor) {
		return CandidatePools.Bucket.of(sexOf(suitor), orientationOf(suitor));
	}

	private static Sex sexOf(Suitor suitor) {
		return Sexes.derive(suitor.life().figure(), TestRaces.DWARVES.sex());
	}

	private static Orientation orientationOf(Suitor suitor) {
		return Orientations.derive(suitor.life().figure(), TestRaces.DWARVES.orientation());
	}

	/** One settlement of unrelated same-age adults, whose sexes and orientations are the seed's. */
	private static List<Suitor> villagers() {
		DraftBook people = new DraftBook();

		for (int ordinal = 0; ordinal < VILLAGERS; ordinal++) {
			people.add(FigureDraft.living(FigureId.of(REGION, ordinal), name(ordinal), DWARF, BORN,
					MASON, Optional.of(SITE), Genome.EMPTY));
		}

		List<Suitor> locals = new ArrayList<>();

		for (FigureBook.Life life : people.living()) {
			locals.add(new Suitor(SITE, life));
		}

		assertFalse(locals.isEmpty(), "the fixture produced nobody");
		assertTrue(locals.stream().anyMatch(local ->
				orientationOf(local).on(Attraction.SAME_SEX) == Interest.MARRY),
			"nobody in the fixture would marry their own sex, so the same-sex buckets are empty and "
					+ "the draw is not being asked the question C7 is about");

		return List.copyOf(locals);
	}

	private static Name name(int ordinal) {
		return new Name(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
				Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
				List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft",
						"concept_" + ordinal),
						Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));
	}
}
