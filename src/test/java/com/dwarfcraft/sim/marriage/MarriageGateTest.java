package com.dwarfcraft.sim.marriage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.orientation.OrientationOdds;
import com.dwarfcraft.sim.orientation.OrientationOdds.Split;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.sex.Sex;
import com.dwarfcraft.sim.sex.SexOdds;
import com.dwarfcraft.sim.sex.Sexes;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * <b>C2's done criterion.</b> Each of the five conditions is asserted on its own, the incest filter
 * is asserted against the links §5.2 will write rather than against a parentage field, and the
 * structural guard (§10.7) asserts the gate reads nothing nothing writes.
 *
 * <p>Sex and orientation are both derived from a {@link FigureId}, so the pairs here are built by
 * asking for a figure of a given sex and then handing their people a degenerate distribution: every
 * test race either marries on an axis or does not, so no assertion below depends on a draw landing
 * a particular way.
 */
class MarriageGateTest {
	private static final RegionId REGION = RegionId.of(0x0DDF_00D5_1234_5678L, 4, -7);

	/** Where everybody in these fixtures lives. Read by nothing the gate does, and that is the point. */
	private static final SiteId HOME = SiteId.of(REGION, 0);

	private static final Identifier LANGUAGE = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish");

	private static final Split MARRIES = new Split(0, 0, 1);

	private static final Split ROMANCES = new Split(0, 1, 0);

	private static final Split NEVER = new Split(1, 0, 0);

	/** Marries on either axis: the pair's sexes then decide nothing, which most tests want. */
	private static final Identifier ANYONE = race("anyone");

	private static final Identifier SAME_SEX_ONLY = race("same_sex_only");

	private static final Identifier OTHER_SEX_ONLY = race("other_sex_only");

	private static final Identifier ROMANCE_ONLY = race("romance_only");

	private static final Identifier NOBODY = race("nobody");

	/** A second people who would marry anyone of their own, for the same-race check. */
	private static final Identifier ELVES = race("elves");

	private static final int ADULT_AGE = 12;

	private static final int YEAR = 200;

	private static final Races RACES = races(
			people(ANYONE, MARRIES, MARRIES),
			people(SAME_SEX_ONLY, MARRIES, NEVER),
			people(OTHER_SEX_ONLY, NEVER, MARRIES),
			people(ROMANCE_ONLY, ROMANCES, ROMANCES),
			people(NOBODY, NEVER, NEVER),
			people(ELVES, MARRIES, MARRIES));

	/**
	 * Figures of each sex, in id order. Sex is derived from identity, so a test that wants a pair of
	 * a particular shape asks for one here rather than declaring it — the same way the marriage
	 * scheduler will have to.
	 */
	private static final Map<Sex, List<FigureId>> BY_SEX = bySex();

	@Test
	void aPairWhoMeetEveryConditionMarry() {
		FigureBook.Life one = adult(Sex.MALE, 0, ANYONE, 30);
		FigureBook.Life other = adult(Sex.FEMALE, 0, ANYONE, 32);

		assertEquals(Optional.empty(), refusal(one, other), "nothing about this pair is wrong");
		assertTrue(MarriageGate.allows(one, other, RACES, Relations.none(), YEAR));
	}

	/**
	 * <b>Both figures are read, not one.</b> A gate that tested only the proposer would marry off
	 * someone who wants nobody, so the mirror is asserted by putting one people who marry and one
	 * who do not either side of the pair and swapping them.
	 *
	 * <p>Two peoples rather than one because a single race declares one distribution and both
	 * figures would read it — there is no way to make one member of a people uninterested while
	 * another is. That the answer is {@link Ineligibility#ORIENTATION} and not
	 * {@link Ineligibility#RACE} is the same assertion doing double duty: orientation is read first.
	 */
	@Test
	void orientationIsCrossCheckedBothWays() {
		FigureBook.Life willing = adult(Sex.MALE, 0, ANYONE, 30);
		FigureBook.Life unwilling = adult(Sex.FEMALE, 0, NOBODY, 30);

		assertEquals(Optional.of(Ineligibility.ORIENTATION), refusal(willing, unwilling));
		assertEquals(Optional.of(Ineligibility.ORIENTATION), refusal(unwilling, willing),
				"the mirror test is not run");
	}

	/** Only the marry bits open a marriage. The romance bits never do — DF's branch that used them
	 * is reachable from nothing. */
	@Test
	void romanceIsNotMarriage() {
		assertEquals(Optional.of(Ineligibility.ORIENTATION),
				refusal(adult(Sex.MALE, 0, ROMANCE_ONLY, 30), adult(Sex.FEMALE, 0, ROMANCE_ONLY, 30)));
	}

	/**
	 * <b>The axis is a property of the pair.</b> Orientation is stated relative to the figure (§C1),
	 * so the same two flags answer differently depending on who is standing opposite — which is the
	 * whole reason the gate needs a sex and a lone figure does not.
	 */
	@Test
	void thePairsSexesChooseWhichAxisIsRead() {
		assertEquals(Optional.empty(),
				refusal(adult(Sex.MALE, 0, SAME_SEX_ONLY, 30), adult(Sex.MALE, 1, SAME_SEX_ONLY, 30)));
		assertEquals(Optional.of(Ineligibility.ORIENTATION),
				refusal(adult(Sex.MALE, 0, SAME_SEX_ONLY, 30), adult(Sex.FEMALE, 0, SAME_SEX_ONLY, 30)));

		assertEquals(Optional.empty(),
				refusal(adult(Sex.MALE, 0, OTHER_SEX_ONLY, 30), adult(Sex.FEMALE, 0, OTHER_SEX_ONLY, 30)));
		assertEquals(Optional.of(Ineligibility.ORIENTATION),
				refusal(adult(Sex.MALE, 0, OTHER_SEX_ONLY, 30), adult(Sex.MALE, 1, OTHER_SEX_ONLY, 30)));
	}

	@Test
	void twoPeoplesDoNotMarryAcross() {
		assertEquals(Optional.of(Ineligibility.RACE),
				refusal(adult(Sex.MALE, 0, ANYONE, 30), adult(Sex.FEMALE, 0, ELVES, 30)));
	}

	/**
	 * <b>Adulthood, not a profession.</b> DF rejects the child and baby professions here; there is no
	 * caste and no such profession in this tree, so the question goes to the people's declared
	 * threshold — and it is inclusive at it, because {@link Race#isAdult} says so and both readers
	 * have to agree about the boundary year.
	 */
	@Test
	void aChildIsNotACandidateAndAnAdultOnTheirBirthdayIs() {
		assertEquals(Optional.of(Ineligibility.CHILD),
				refusal(adult(Sex.MALE, 0, ANYONE, ADULT_AGE), aged(Sex.FEMALE, 0, ANYONE, ADULT_AGE - 1)));
		assertEquals(Optional.of(Ineligibility.CHILD),
				refusal(aged(Sex.FEMALE, 0, ANYONE, ADULT_AGE - 1), adult(Sex.MALE, 0, ANYONE, ADULT_AGE)),
				"the younger figure is only checked in one argument position");

		assertEquals(Optional.empty(),
				refusal(adult(Sex.MALE, 0, ANYONE, ADULT_AGE), adult(Sex.FEMALE, 0, ANYONE, ADULT_AGE)));
	}

	@Test
	void aParentAndTheirChildAreRefusedFromEitherEnd() {
		FigureBook.Life parent = adult(Sex.FEMALE, 0, ANYONE, 60);
		FigureBook.Life child = adult(Sex.MALE, 0, ANYONE, 40);

		Relations links = new RelationBook();
		links.relate(child.figure(), LinkKind.MOTHER, parent.figure(), YEAR - 40);

		assertEquals(Optional.of(Ineligibility.KIN), refusal(parent, child, links));
		assertEquals(Optional.of(Ineligibility.KIN), refusal(child, parent, links),
				"a mother reading her child's link back is the same fact");
	}

	/** Full siblings and half siblings both, because the gate compares each parent separately. */
	@Test
	void siblingsAreRefusedOnEitherSharedParent() {
		FigureBook.Life one = adult(Sex.MALE, 0, ANYONE, 30);
		FigureBook.Life other = adult(Sex.FEMALE, 0, ANYONE, 31);
		FigureId mother = FigureId.of(REGION, 900);
		FigureId father = FigureId.of(REGION, 901);
		FigureId stepfather = FigureId.of(REGION, 902);

		Relations full = new RelationBook();
		full.relate(one.figure(), LinkKind.MOTHER, mother, YEAR - 30);
		full.relate(one.figure(), LinkKind.FATHER, father, YEAR - 30);
		full.relate(other.figure(), LinkKind.MOTHER, mother, YEAR - 31);
		full.relate(other.figure(), LinkKind.FATHER, father, YEAR - 31);

		assertEquals(Optional.of(Ineligibility.KIN), refusal(one, other, full));

		Relations sharedMother = new RelationBook();
		sharedMother.relate(one.figure(), LinkKind.MOTHER, mother, YEAR - 30);
		sharedMother.relate(one.figure(), LinkKind.FATHER, father, YEAR - 30);
		sharedMother.relate(other.figure(), LinkKind.MOTHER, mother, YEAR - 31);
		sharedMother.relate(other.figure(), LinkKind.FATHER, stepfather, YEAR - 31);

		assertEquals(Optional.of(Ineligibility.KIN), refusal(one, other, sharedMother));

		Relations sharedFather = new RelationBook();
		sharedFather.relate(one.figure(), LinkKind.FATHER, father, YEAR - 30);
		sharedFather.relate(other.figure(), LinkKind.FATHER, father, YEAR - 31);

		assertEquals(Optional.of(Ineligibility.KIN), refusal(one, other, sharedFather));
	}

	/**
	 * <b>Two people with no parent links are not siblings.</b> The obvious way to write the shared
	 * parent test is to compare two absences, which reads every orphan in the world as everyone
	 * else's brother — and, until births run, that is the entire population.
	 */
	@Test
	void twoFiguresWithNoRecordedParentsAreNotRelated() {
		assertEquals(Optional.empty(),
				refusal(adult(Sex.MALE, 0, ANYONE, 30), adult(Sex.FEMALE, 0, ANYONE, 30), new RelationBook()));
	}

	/**
	 * <b>The ban is one generation deep, deliberately.</b> DF checks parents and siblings and stops;
	 * cousins, aunts and grandparents marry freely, and a wider ban would be an invention rather
	 * than a translation. Asserted so that widening it is a decision somebody makes on purpose.
	 */
	@Test
	void cousinsAndGrandparentsAreNotChecked() {
		FigureBook.Life one = adult(Sex.MALE, 0, ANYONE, 30);
		FigureBook.Life other = adult(Sex.FEMALE, 0, ANYONE, 31);
		FigureId oneMother = FigureId.of(REGION, 900);
		FigureId otherMother = FigureId.of(REGION, 901);
		FigureId grandmother = FigureId.of(REGION, 902);

		Relations cousins = new RelationBook();
		cousins.relate(one.figure(), LinkKind.MOTHER, oneMother, YEAR - 30);
		cousins.relate(other.figure(), LinkKind.MOTHER, otherMother, YEAR - 31);
		cousins.relate(oneMother, LinkKind.MOTHER, grandmother, YEAR - 60);
		cousins.relate(otherMother, LinkKind.MOTHER, grandmother, YEAR - 61);

		assertEquals(Optional.empty(), refusal(one, other, cousins), "the gate walked a generation up");

		Relations grandchild = new RelationBook();
		grandchild.relate(one.figure(), LinkKind.MOTHER, otherMother, YEAR - 30);
		grandchild.relate(otherMother, LinkKind.MOTHER, other.figure(), YEAR - 60);

		assertEquals(Optional.empty(), refusal(one, other, grandchild));
	}

	/**
	 * <b>A mother's own links do not read as her mother's.</b> The store answers from both ends off
	 * one row, so a filter that read the row rather than the direction would find a figure's
	 * daughter when it asked for her mother — and would then refuse to marry her to anyone that
	 * daughter is unrelated to.
	 */
	@Test
	void aChildLinkIsNotReadAsAParentLink() {
		FigureBook.Life mother = adult(Sex.FEMALE, 0, ANYONE, 60);
		FigureBook.Life father = adult(Sex.MALE, 0, ANYONE, 58);
		FigureId daughter = FigureId.of(REGION, 900);

		Relations links = new RelationBook();
		links.relate(daughter, LinkKind.MOTHER, mother.figure(), YEAR - 20);
		links.relate(daughter, LinkKind.FATHER, father.figure(), YEAR - 20);

		assertEquals(Optional.empty(), refusal(mother, father, links),
				"two people who are the same child's parents are not each other's");
	}

	/**
	 * <b>Ten years, or half the younger one's age, whichever is more — and strictly inside.</b> The
	 * boundary is asserted on both sides at both ends of the formula, because the whole check is one
	 * comparison and an off-by-one in it is invisible in every other test here.
	 */
	@Test
	void theAgeGapToleranceIsTenYearsOrHalfTheYoungerAge() {
		assertEquals(Optional.empty(), refusal(aged(Sex.MALE, 0, ANYONE, 20), aged(Sex.FEMALE, 0, ANYONE, 29)));
		assertEquals(Optional.of(Ineligibility.AGE_GAP),
				refusal(aged(Sex.MALE, 0, ANYONE, 20), aged(Sex.FEMALE, 0, ANYONE, 30)),
				"a gap of exactly the tolerance is outside it");

		assertEquals(Optional.empty(), refusal(aged(Sex.MALE, 0, ANYONE, 60), aged(Sex.FEMALE, 0, ANYONE, 89)));
		assertEquals(Optional.of(Ineligibility.AGE_GAP),
				refusal(aged(Sex.MALE, 0, ANYONE, 60), aged(Sex.FEMALE, 0, ANYONE, 90)));

		assertEquals(Optional.empty(), refusal(aged(Sex.FEMALE, 0, ANYONE, 89), aged(Sex.MALE, 0, ANYONE, 60)),
				"which of the two is the younger does not depend on the argument order");
	}

	/**
	 * The five conditions are independent, so the reason a pair fails is the first one they hit and
	 * nothing downstream may read it as the only thing wrong with them.
	 */
	@Test
	void theOrderOfTheConditionsIsTheOneDfRunsThemIn() {
		FigureBook.Life one = aged(Sex.MALE, 0, NOBODY, 8);
		FigureBook.Life other = aged(Sex.FEMALE, 0, ELVES, 80);

		assertEquals(Optional.of(Ineligibility.ORIENTATION), refusal(one, other),
				"orientation, race, child and age gap all fail; the first is reported");
	}

	/**
	 * <b>Not a rejection.</b> Answering "no" to a figure offered themselves would leave a scheduler
	 * that drew the same person out of both its pools to be discovered by whoever wondered why a
	 * one-person site never grew.
	 */
	@Test
	void aFigureOfferedToThemselvesIsACallerBug() {
		FigureBook.Life one = adult(Sex.MALE, 0, ANYONE, 30);

		assertThrows(IllegalArgumentException.class, () -> refusal(one, one));
	}

	@Test
	void aPeopleThisScopeCannotDescribeFailsLoudly() {
		FigureBook.Life one = adult(Sex.MALE, 0, ANYONE, 30);
		FigureBook.Life stranger = new FigureBook.Life(FigureId.of(REGION, 900), race("nobody_here"),
				YEAR - 30, Optional.of(HOME));

		assertThrows(IllegalStateException.class, () -> refusal(one, stranger));
	}

	/**
	 * <b>§10.7, structurally.</b> Every field the gate reads has something that writes it: the two
	 * link kinds are {@link LinkKind#stored()} and go through {@link Relations#relate}, and the three
	 * fields it reads off a figure are the three a {@link FigureBook.Life} carries, all set at mint.
	 *
	 * <p>The absences are the point. Ghosts, captives and slavery are checks DF's gate makes whose
	 * inputs nothing here writes, and the failure mode this guards is not writing them — it is
	 * writing a check against a flag somebody added a reader for and never a writer, which would sit
	 * there passing every pair forever and look exactly like a working check.
	 */
	@Test
	void theGateReadsNoFieldThatHasNoWriter() {
		String code = SourceScan.code(read(Path.of(
				"src/main/java/com/dwarfcraft/sim/marriage/MarriageGate.java")));

		// Through Descent, which is the one place that knows descent is a link (§5.2). The gate
		// naming a kind directly would be a second reader of the storage shape, and the two of them
		// would be free to disagree about which end a parent link is stored on.
		assertEquals(Set.of("father", "mother"), namesMatching(code, "Descent\\.(\\w+)\\("),
				"the gate reads descent by some route other than the two parent links");
		assertTrue(LinkKind.MOTHER.stored() && LinkKind.FATHER.stored(),
				"the gate reads a link kind that no writer accepts");

		assertEquals(Set.of("ageIn", "birthYear", "figure", "race"),
				namesMatching(code, "\\b(?:one|other|life)\\.(\\w+)\\("),
				"the gate reads something off a figure that a Life does not carry");

		// Four of them now. The home site is the one a Life carries that the gate must not read:
		// co-location is the birth sweep's question (§4.2), and a marriage crosses sites by design.
		assertEquals(4, FigureBook.Life.class.getRecordComponents().length,
				"a Life gained or lost a field; check the gate still reads only what it should");

		assertEquals(Set.of(), namesMatching(code,
				"(?i)\\b(ghost|captive|slave|slavery|lover|caste|homeSite|site|entity|deed)\\w*"),
				"the gate names a system nothing in this tree writes");
	}

	private static Optional<Ineligibility> refusal(FigureBook.Life one, FigureBook.Life other) {
		return refusal(one, other, Relations.none());
	}

	private static Optional<Ineligibility> refusal(FigureBook.Life one, FigureBook.Life other,
			Relations links) {
		return MarriageGate.refusal(one, other, RACES, links, YEAR);
	}

	/** The {@code nth} figure of {@code sex} in the region, aged {@code age} in {@link #YEAR}. */
	private static FigureBook.Life aged(Sex sex, int nth, Identifier race, int age) {
		// Everybody lives somewhere, because everybody the proposal draws does (§3.1). The gate never
		// reads it, and the scan below is what says so.
		return new FigureBook.Life(BY_SEX.get(sex).get(nth), race, YEAR - age, Optional.of(HOME));
	}

	private static FigureBook.Life adult(Sex sex, int nth, Identifier race, int age) {
		if (age < ADULT_AGE) {
			throw new IllegalArgumentException("age " + age + " is a child of the test races");
		}

		return aged(sex, nth, race, age);
	}

	private static Map<Sex, List<FigureId>> bySex() {
		Map<Sex, List<FigureId>> found = new EnumMap<>(Sex.class);

		for (Sex sex : Sex.values()) {
			found.put(sex, new ArrayList<>());
		}

		for (int i = 0; found.values().stream().anyMatch(ids -> ids.size() < 4); i++) {
			FigureId id = FigureId.of(REGION, i);
			found.get(Sexes.derive(id, SexOdds.DEFAULT)).add(id);
		}

		return Map.copyOf(found);
	}

	private static Identifier race(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	private static Race people(Identifier id, Split towardSameSex, Split towardOtherSex) {
		return new Race(id, LANGUAGE, 1, 200, ADULT_AGE, false,
				new OrientationOdds(towardSameSex, towardOtherSex), SexOdds.DEFAULT);
	}

	private static Races races(Race... peoples) {
		Map<Identifier, Race> byId = new LinkedHashMap<>();

		for (Race people : peoples) {
			byId.put(people.id(), people);
		}

		return Races.of(byId);
	}

	private static Set<String> namesMatching(String code, String pattern) {
		Matcher matcher = Pattern.compile(pattern).matcher(code);
		Set<String> found = new TreeSet<>();

		while (matcher.find()) {
			found.add(matcher.group(1));
		}

		return found;
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
