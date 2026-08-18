package com.dwarfcraft.sim.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.gene.Mixing;
import com.dwarfcraft.sim.gene.Trait;
import com.dwarfcraft.sim.gene.Traits;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.orientation.OrientationOdds;
import com.dwarfcraft.sim.sex.SexOdds;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

class RaceLoaderTest {
	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");

	@Test
	void theShippedPackLoadsThroughTheRealReload() {
		Races races = ShippedRaces.load();

		assertTrue(races.get(DWARF).isPresent(), "the shipped pack has no dwarves in it: " + races);
		assertEquals(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
				races.get(DWARF).orElseThrow().language());
	}

	/**
	 * A1's done criterion, as amended by §A7.3 and §A7.4: a shipped people declares two ages in
	 * order, and a lifespan if age kills it at all. The band's own order is checked where a band
	 * exists — an absent one is a people age never kills and has no order to be in.
	 */
	@Test
	void everyShippedRaceDeclaresItsAgesInOrder() {
		Races races = ShippedRaces.load();

		for (Identifier id : races.ids()) {
			Race race = races.get(id).orElseThrow();

			assertTrue(race.maturityAge() >= race.adultAge(),
					() -> race + " finishes growing up before it is an adult; the pair is the wrong "
							+ "way round (§A7.4)");

			race.lifespan().ifPresent(band -> {
				assertTrue(band.min() < band.max(), () -> race + " has an age band with no width");
				assertTrue(race.adultAge() < band.max(),
						() -> race + " reaches adulthood no earlier than certain death");
				assertTrue(race.maturityAge() < band.max(),
						() -> race + " finishes growing up no earlier than certain death");
			});
		}
	}

	@Test
	void idsAreSortedSoASeededPickReproduces() {
		// A hash-ordered table would give the same seed a different world on a different JVM, which
		// is the one bug class worldgen determinism cannot absorb.
		Races races = Races.of(java.util.Map.of(
				id("zircon"), race("zircon"),
				id("aardvark"), race("aardvark")));

		assertEquals(List.of(id("aardvark"), id("zircon")), races.ids());
	}

	/**
	 * <b>The two ages, as shipped</b> (T4.1b, §A7.4). Social adulthood is the legal threshold and is
	 * what every reader in the tree means; biological maturity is the later one and is read by
	 * nothing. Pinned here because they are the numbers the founding draw and the marriage gate are
	 * built on, and a pack that moved them would move both several systems away.
	 */
	@Test
	void everyShippedPeopleDeclaresBothAges() {
		Races races = ShippedRaces.load();

		assertEquals(36, races.get(DWARF).orElseThrow().adultAge());
		assertEquals(50, races.get(DWARF).orElseThrow().maturityAge());
		assertEquals(68, races.get(id("elf")).orElseThrow().adultAge());
		assertEquals(94, races.get(id("elf")).orElseThrow().maturityAge());
		assertEquals(4, races.get(id("goblin")).orElseThrow().adultAge());
		assertEquals(6, races.get(id("goblin")).orElseThrow().maturityAge());
	}

	/**
	 * <b>Biological maturity has no consumer, and this is what keeps it that way.</b> It ships as
	 * declared data with a named trigger, in the pattern of the race evil flag: its plausible readers
	 * are personality settledness and value drift, both unbuilt (§A7.4). A reader added to justify
	 * the field would be a system invented backwards from a number, which is how a simulation
	 * acquires mechanics nobody designed.
	 *
	 * <p>Fails on the commit that adds one, which is the point — and the fix is to bring the system
	 * that reads it, not to delete this test.
	 */
	@Test
	void nothingReadsBiologicalMaturity() {
		// The accessor is a record component and the codec names it as a method reference, so
		// nothing in the tree calls it — not even the file that declares it.
		Set<String> readers = SourceScan.filesMatching(Pattern.compile("maturityAge\\s*\\("));

		assertEquals(Set.of(), readers,
			"biological maturity acquired a reader. If a settledness or value-drift system landed, "
					+ "replace this with a test of what it does with the age; if something merely "
					+ "needed an adulthood, it wanted adultAge — the legal threshold — instead");
	}

	@Test
	void adulthoodIsInclusiveAtTheThreshold() {
		// The marriage gate's not-a-child check reads this, so the boundary year is settled here
		// rather than at each call site: a figure is an adult in the year they turn adultAge.
		Race dwarf = ShippedRaces.load().get(DWARF).orElseThrow();

		assertFalse(dwarf.isAdult(dwarf.adultAge() - 1));
		assertTrue(dwarf.isAdult(dwarf.adultAge()));
	}

	@Test
	void aPackWithNoRacesFailsTheReloadRatherThanEmptyingTheWorld(@TempDir Path empty) {
		// Not a world of empty villages: a world whose settlements cannot be populated at all. It
		// would present as regions that generate and produce nobody, three tiers away from the pack
		// that caused it.
		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(empty)));
	}

	@Test
	void anUnknownFieldIsATypoAndFailsTheReload(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", "{\"language\": \"dwarfcraft:elvish\", \"langauge\": \"oops\"}");

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("langauge"), refused.getMessage());
	}

	@Test
	void aRaceWithNoLanguageFailsRatherThanDefaulting(@TempDir Path pack) throws IOException {
		// Defaulting would name a people in a tongue nobody chose for them, and the names would look
		// exactly like names — there is no downstream symptom to notice.
		write(pack, "elf.json", "{}");

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	/**
	 * Adulthood is mandatory. Defaulting it would hand a people an adulthood nobody chose, and that
	 * is invisible from outside: the population simply stops pairing off, decades of simulation away
	 * from the file that decided it. The lifespan is the one age that may be absent, and its absence
	 * is a statement rather than a default (§A7.3) — {@code AbsentLifespanTest} holds that half.
	 */
	@Test
	void aRaceMissingItsAdultAgeFailsRatherThanDefaulting(@TempDir Path pack) throws IOException {
		for (String missing : List.of("adult_age", "maturity_age")) {
			write(pack, "elf.json", elf(missing));

			IllegalStateException refused = assertThrows(IllegalStateException.class,
					() -> ShippedRaces.load(List.of(pack)),
					"a race with no " + missing + " loaded anyway");

			assertTrue(refused.getMessage().contains(missing),
					() -> "the failure never says which field is missing: " + refused.getMessage());
		}
	}

	/**
	 * An inverted band is the loud failure A1 asks for. It is not a tuning mistake that degrades —
	 * it is a people for whom the hazard curve has no width, which is a fixed death year for every
	 * member and exactly the pre-rolled span §A7.1 refuses.
	 */
	@Test
	void anInvertedAgeBandFailsLoudlyAndNamesTheFile(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", "{\"language\": \"dwarfcraft:elvish\", \"lifespan\": {\"min\": 170, "
				+ "\"max\": 150}, \"adult_age\": 12, \"maturity_age\": 20}");

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("elf.json"),
				() -> "the failure does not name the file to fix: " + refused.getMessage());
		assertTrue(refused.getMessage().contains("170") && refused.getMessage().contains("150"),
				() -> "the failure does not quote the numbers: " + refused.getMessage());
	}

	/** A band of zero width is the same failure, and is the one an off-by-one actually produces. */
	@Test
	void anAgeBandWithNoWidthIsRefused(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", "{\"language\": \"dwarfcraft:elvish\", \"lifespan\": {\"min\": 150, "
				+ "\"max\": 150}, \"adult_age\": 12, \"maturity_age\": 20}");

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	/**
	 * Adulthood after certain death is a people that can never marry. Refused at load rather than
	 * discovered as a civilisation that stopped reproducing for no stated reason.
	 */
	@Test
	void adulthoodAtOrAfterCertainDeathIsRefused(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", "{\"language\": \"dwarfcraft:elvish\", \"lifespan\": {\"min\": 150, "
				+ "\"max\": 170}, \"adult_age\": 170, \"maturity_age\": 170}");

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("elf.json"), refused.getMessage());
	}

	/**
	 * A people age never kills declares no lifespan, and that loads (§A7.3). The half this file
	 * holds is that the field really is optional; {@code AbsentLifespanTest} holds what the absence
	 * then means to the universal pass.
	 */
	@Test
	void aRaceMayDeclareNoLifespanAtAll(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", "{\"language\": \"dwarfcraft:elvish\", \"adult_age\": 12, "
				+ "\"maturity_age\": 20}");

		Race elf = ShippedRaces.load(List.of(pack)).get(id("elf")).orElseThrow();

		assertTrue(elf.lifespan().isEmpty(), () -> elf + " was given a band nobody declared");
	}

	/**
	 * <b>The flat {@code min_age} / {@code max_age} pair is refused by name.</b> It is the spelling
	 * every race file used before the band became one optional field, and the quiet reading of it is
	 * the worst one available: an unknown field ignored would load the people as one age never
	 * kills, which is now a meaningful state and would be arrived at by a typo.
	 */
	@Test
	void theFlatAgePairIsRefusedRatherThanReadAsAPeopleAgeNeverKills(@TempDir Path pack)
			throws IOException {
		write(pack, "elf.json", "{\"language\": \"dwarfcraft:elvish\", \"min_age\": 150, "
				+ "\"max_age\": 170, \"adult_age\": 12, \"maturity_age\": 20}");

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("min_age"), refused.getMessage());
	}

	/** And a typo inside the band is a typo, for the reason a misspelled value range is. */
	@Test
	void anUnknownFieldInsideTheLifespanIsRefused(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", "{\"language\": \"dwarfcraft:elvish\", \"lifespan\": {\"min\": 150, "
				+ "\"max\": 170, \"mx\": 190}, \"adult_age\": 12, \"maturity_age\": 20}");

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("mx"), refused.getMessage());
	}

	@Test
	void aNegativeAgeIsRefused(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", "{\"language\": \"dwarfcraft:elvish\", \"lifespan\": {\"min\": -1, "
				+ "\"max\": 170}, \"adult_age\": 12, \"maturity_age\": 20}");

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	@Test
	void aPackMayAddAPeopleWithoutTouchingJava(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", elf());

		Races races = ShippedRaces.load(List.of(TestPacks.SHIPPED, pack));

		assertTrue(races.get(DWARF).isPresent());
		assertEquals(Identifier.fromNamespaceAndPath("dwarfcraft", "elvish"),
				races.get(id("elf")).orElseThrow().language());
	}

	/**
	 * C1's done criterion on the data side: the distribution a figure's orientation is drawn against
	 * is race data, and a file that says nothing about it gets the documented default rather than an
	 * absent case every caller has to handle.
	 */
	@Test
	void aRaceDeclaringNoOrientationGetsTheDocumentedDefault() {
		for (Identifier id : ShippedRaces.load().ids()) {
			assertEquals(OrientationOdds.DEFAULT, ShippedRaces.load().get(id).orElseThrow()
					.orientation(), () -> id + " is not on the default distribution");
		}
	}

	@Test
	void aPackMayDeclareItsOwnOrientationDistribution(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", elf("orientation", "{\"same_sex\": {\"uninterested\": 30, "
				+ "\"romance\": 20, \"marry\": 50}}"));

		Race elf = ShippedRaces.load(List.of(pack)).get(id("elf")).orElseThrow();

		assertEquals(new OrientationOdds.Split(30, 20, 50), elf.orientation().towardSameSex());
		// An axis the file leaves out keeps its default rather than dragging the whole block along:
		// a people that differs from the default in one direction says so in one direction.
		assertEquals(OrientationOdds.DEFAULT.towardOtherSex(), elf.orientation().towardOtherSex());
	}

	@Test
	void anOrientationSplitWithNoWeightInItIsRefused(@TempDir Path pack) throws IOException {
		// A people none of whose members can be drawn into any bucket. Refused at load, because the
		// symptom otherwise is a marriage gate that rejects everybody for no stated reason.
		write(pack, "elf.json", elf("orientation", "{\"other_sex\": {\"uninterested\": 0, "
				+ "\"romance\": 0, \"marry\": 0}}"));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("elf.json"),
				() -> "the failure does not name the file to fix: " + refused.getMessage());
	}

	@Test
	void anOrientationSplitMissingABucketIsRefused(@TempDir Path pack) throws IOException {
		// Declaring an axis means stating all three shares: a defaulted bucket would mean the file
		// had said something about a number it never wrote.
		write(pack, "elf.json", elf("orientation", "{\"other_sex\": {\"marry\": 100}}"));

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	/**
	 * C1b's done criterion on the data side: the distribution a figure's sex is drawn against is
	 * race data, and a file that says nothing about it gets the even split rather than an absent
	 * case every caller has to handle.
	 */
	@Test
	void aRaceDeclaringNoSexOddsGetsTheEvenSplit() {
		Races races = ShippedRaces.load();

		for (Identifier id : races.ids()) {
			assertEquals(SexOdds.DEFAULT, races.get(id).orElseThrow().sex(),
					() -> id + " is not on the even split");
		}
	}

	@Test
	void aPackMayDeclareASkewedSexDistribution(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", elf("sex", "{\"male\": 3, \"female\": 1}"));

		assertEquals(new SexOdds(3, 1), ShippedRaces.load(List.of(pack)).get(id("elf"))
				.orElseThrow().sex());
	}

	@Test
	void aSexSplitWithNoWeightInItIsRefused(@TempDir Path pack) throws IOException {
		// A people none of whose members can be drawn into either sex. Refused at load, because the
		// symptom otherwise is a derivation that throws somewhere far away from the file at fault.
		write(pack, "elf.json", elf("sex", "{\"male\": 0, \"female\": 0}"));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("elf.json"),
				() -> "the failure does not name the file to fix: " + refused.getMessage());
	}

	@Test
	void aSexSplitMissingASideIsRefused(@TempDir Path pack) throws IOException {
		// Declaring the field means stating both shares: a defaulted side would mean the file had
		// said something about a number it never wrote, as with an orientation axis.
		write(pack, "elf.json", elf("sex", "{\"male\": 3}"));

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	/**
	 * D1's done criterion, the half that is about the shipped pack: an empty trait table loads
	 * without error. Every race ships one, because shape traits need models and colour traits need
	 * greyscale overlays and neither exists yet (§6.1).
	 */
	@Test
	void everyShippedRaceDeclaresAnEmptyTraitTableWithoutError() {
		Races races = ShippedRaces.load();

		for (Identifier id : races.ids()) {
			assertTrue(races.get(id).orElseThrow().traits().isEmpty(),
					() -> id + " ships traits, which needs art that does not exist yet");
		}
	}

	/**
	 * D1's other half: a trait is a row in a file. Nothing in Java names {@code beard_colour}, and
	 * nothing had to be touched for this test to declare it.
	 */
	@Test
	void aPackMayDeclareATraitWithoutTouchingJava(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", elf("traits",
				"{\"dwarfcraft:beard_colour\": {\"min\": 0, \"max\": 255},"
				+ "\"dwarfcraft:hair_colour\": {\"min\": 10, \"max\": 20, \"mixing\": \"allele\"}}"));

		Traits traits = ShippedRaces.load(List.of(pack)).get(id("elf")).orElseThrow().traits();

		assertEquals(new Trait(0, 255, Mixing.BLEND),
				traits.get(id("beard_colour")).orElseThrow());
		assertEquals(new Trait(10, 20, Mixing.ALLELE), traits.get(id("hair_colour")).orElseThrow());
		// Sorted, because a child's genes are derived by walking this table and a hash-ordered walk
		// would give the same parents a different child on a different JVM.
		assertEquals(List.of(id("beard_colour"), id("hair_colour")), traits.ids());
	}

	/** Blend is the model shipped content needs, so a row that says nothing gets it (§6). */
	@Test
	void aTraitDeclaringNoMixingBlends(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", elf("traits", "{\"dwarfcraft:eye_colour\": {\"min\": 0, "
				+ "\"max\": 7}}"));

		assertEquals(Mixing.BLEND, ShippedRaces.load(List.of(pack)).get(id("elf")).orElseThrow()
				.traits().get(id("eye_colour")).orElseThrow().mixing());
	}

	@Test
	void aTraitMissingAnEndOfItsRangeIsRefused(@TempDir Path pack) throws IOException {
		// The range is the distribution a parentless figure is drawn from (§6), so a defaulted end
		// would be a band nobody chose and the symptom is an appearance, which looks like an
		// appearance.
		for (String missing : List.of("min", "max")) {
			write(pack, "elf.json", elf("traits", "{\"dwarfcraft:eye_colour\": {\"" + missing
					+ "\": 3}}"));

			assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)),
					"a trait with no " + missing + " loaded anyway");
		}
	}

	@Test
	void anInvertedTraitRangeIsRefusedAndNamesTheFile(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", elf("traits", "{\"dwarfcraft:eye_colour\": {\"min\": 9, "
				+ "\"max\": 2}}"));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("elf.json"),
				() -> "the failure does not name the file to fix: " + refused.getMessage());
	}

	/** A band of one value is a people whose beards are all one colour, which is legal to ship. */
	@Test
	void aTraitRangeOfOneValueIsAllowed(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", elf("traits", "{\"dwarfcraft:eye_colour\": {\"min\": 4, "
				+ "\"max\": 4}}"));

		assertEquals(1, ShippedRaces.load(List.of(pack)).get(id("elf")).orElseThrow().traits()
				.get(id("eye_colour")).orElseThrow().width());
	}

	@Test
	void aTraitRangeWiderThanAByteIsRefused(@TempDir Path pack) throws IOException {
		// Genes are stored as unsigned bytes by both mixing models, so the upper half of a wider
		// band would wrap: a people whose darkest beards came out lightest, and nothing said so.
		write(pack, "elf.json", elf("traits", "{\"dwarfcraft:eye_colour\": {\"min\": 0, "
				+ "\"max\": 256}}"));

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	@Test
	void anUnknownMixingModelIsRefused(@TempDir Path pack) throws IOException {
		// A model no code applies. Refused at load rather than becoming a child whose appearance
		// came out of nowhere in particular.
		write(pack, "elf.json", elf("traits", "{\"dwarfcraft:eye_colour\": {\"min\": 0, "
				+ "\"max\": 7, \"mixing\": \"dominant\"}}"));

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	@Test
	void aTypoInsideATraitRowFailsTheReload(@TempDir Path pack) throws IOException {
		// The one field whose typo would otherwise be silent: a misspelled mixing takes the default
		// and the trait inherits the wrong way with nothing having reported it.
		write(pack, "elf.json", elf("traits", "{\"dwarfcraft:eye_colour\": {\"min\": 0, "
				+ "\"max\": 7, \"mixng\": \"allele\"}}"));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("mixng"), refused.getMessage());
		assertTrue(refused.getMessage().contains("eye_colour"), refused.getMessage());
	}

	/** A well-formed elf: every field a race must declare. */
	private static String elf() {
		return elf(null);
	}

	/** The same elf with {@code missing} left out, or whole when {@code missing} is null. */
	private static String elf(String missing) {
		return elf(missing, null, null);
	}

	/** A whole elf that also declares {@code field}. */
	private static String elf(String added, String value) {
		return elf(null, added, value);
	}

	private static String elf(String missing, String added, String value) {
		Map<String, String> fields = new LinkedHashMap<>();
		fields.put("language", "\"dwarfcraft:elvish\"");
		fields.put("lifespan", "{\"min\": 150, \"max\": 170}");
		fields.put("adult_age", "12");
		fields.put("maturity_age", "20");
		fields.remove(missing);

		if (added != null) {
			fields.put(added, value);
		}

		return fields.entrySet().stream()
				.map(field -> "\"" + field.getKey() + "\": " + field.getValue())
				.collect(Collectors.joining(", ", "{", "}"));
	}

	/** A race whose ages are valid and beside the point, for tests about something else. */
	private static Race race(String path) {
		return new Race(id(path), id("tongue"), 150, 170, 12);
	}

	private static void write(Path pack, String file, String json) throws IOException {
		Path directory = pack.resolve("data/dwarfcraft/dwarfcraft/race");
		Files.createDirectories(directory);
		Files.writeString(directory.resolve(file), json);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
