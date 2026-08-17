package com.dwarfcraft.sim.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.EthicBlock;
import com.dwarfcraft.sim.ethics.EthicLayer;
import com.dwarfcraft.sim.ethics.Ethics;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.value.ValueDeclaration;
import com.dwarfcraft.sim.value.ValueDeclarations;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * T1.1: the race template carries what a civilization dereferences (§S3.1), and the three peoples
 * differ in it.
 */
class CivTemplateTest {
	private static final Identifier DWARF = id("dwarf");
	private static final Identifier ELF = id("elf");
	private static final Identifier GOBLIN = id("goblin");

	private static final List<Identifier> PEOPLES = List.of(DWARF, ELF, GOBLIN);

	@Test
	void theThreePeoplesShipACivTemplateAndTheBeastsShipNone() {
		Races races = ShippedRaces.load();

		for (Identifier people : PEOPLES) {
			assertTrue(races.get(people).orElseThrow().civilization().isPresent(),
					() -> people + " founds no civilizations");
		}

		for (Identifier id : races.wilds()) {
			assertTrue(races.get(id).orElseThrow().civilization().isEmpty(),
					() -> id + " is a beast carrying offices and ethics nothing can read");
		}
	}

	/**
	 * The dereference, against both real tables at once. Neither loader can check the other at load
	 * — they are separate listeners with no ordering — so this is where a stance naming a file that
	 * does not exist, or a trigger the pack has since dropped, is caught.
	 */
	@Test
	void everyShippedBlockResolvesToACompleteCivBaseline() {
		Ethics ethics = ShippedRegistries.ethics();
		Races races = ShippedRaces.load();

		for (Identifier people : PEOPLES) {
			EthicLayer layer = template(races, people).ethics().layer(ethics);

			assertEquals(ethics.triggerCount(), layer.size(),
					() -> people + " leaves a registered trigger unstanced");
		}
	}

	/** T1.1's other cross-registry half: every shipped value type is declared by every people. */
	@Test
	void everyShippedBlockDeclaresEveryValueType() {
		Values values = ShippedRegistries.values();
		Races races = ShippedRaces.load();

		for (Identifier people : PEOPLES) {
			ValueDeclarations declared = template(races, people).values();

			assertEquals(values.ids(), declared.ids(),
					() -> people + " does not declare exactly the shipped value types");
		}
	}

	/**
	 * §S3.1.1's mechanism, asserted on the shipped data rather than on a fixture: a value with no
	 * range is a racial constant and one with a range is per-civ character. Both cases have to be
	 * live in the pack, or the absent state is a code path nothing exercises.
	 */
	@Test
	void everyPeopleShipsBothRacialConstantsAndRolledValues() {
		Races races = ShippedRaces.load();

		for (Identifier people : PEOPLES) {
			ValueDeclarations values = template(races, people).values();
			List<Identifier> rolled = values.rolled();

			assertFalse(rolled.isEmpty(), () -> people + " rolls nothing: every civ of it is the same");
			assertNotEquals(values.ids(), rolled,
					() -> people + " declares no racial constant, so nothing about it is fixed");
		}
	}

	/** Craftsmanship is the dwarf constant: every dwarven civilization agrees about it. */
	@Test
	void aValueWithNoRangeIsFlatAcrossEveryCivOfThePeople() {
		ValueDeclaration craftsmanship = template(ShippedRaces.load(), DWARF).values()
				.get(id("craftsmanship")).orElseThrow();

		assertTrue(craftsmanship.range().isEmpty());
		assertEquals(40, craftsmanship.base());
	}

	/** §S3.7: what makes goblins primitive is data on this record, and it is all different data. */
	@Test
	void theThreePeoplesDifferInEverythingACivDereferences() {
		Races races = ShippedRaces.load();
		CivTemplate dwarf = template(races, DWARF);
		CivTemplate elf = template(races, ELF);
		CivTemplate goblin = template(races, GOBLIN);

		assertEquals(3, Set.of(dwarf.defaultSiteType(), elf.defaultSiteType(),
				goblin.defaultSiteType()).size(), "two peoples found the same kind of site");

		assertEquals(3, Set.of(dwarf.positions(), elf.positions(), goblin.positions()).size(),
				"two peoples have the same offices");

		// One trigger the three answer three different ways. Theft rather than a survey, so the
		// assertion names the disagreement instead of counting differences.
		assertEquals(3, Set.of(stance(dwarf, "theft"), stance(elf, "theft"), stance(goblin, "theft"))
				.size(), "the three peoples agree about theft");

		assertEquals(id("punish_serious"), stance(dwarf, "theft"));
		assertEquals(id("punish_exile"), stance(elf, "theft"));
		assertEquals(id("acceptable"), stance(goblin, "theft"));
	}

	/** The permissive block §S3.7 describes, asserted as permissiveness rather than as a list. */
	@Test
	void theGoblinBlockIsPermissiveWhereTheOtherTwoAreNot() {
		Races races = ShippedRaces.load();
		CivTemplate goblin = template(races, GOBLIN);
		Identifier acceptable = id("acceptable");

		for (Identifier trigger : List.of(id("slavery"), id("torture_for_fun"), id("lying"),
				id("make_trophy_sapient"))) {
			assertEquals(acceptable, goblin.ethics().stance(trigger).orElseThrow(),
					() -> "goblins hold an opinion about " + trigger);
			assertNotEquals(acceptable, template(races, DWARF).ethics().stance(trigger).orElseThrow(),
					() -> "dwarves are as permissive about " + trigger + " as goblins are");
		}
	}

	/** §S3.7: the flag ships as data, set on exactly one people, and nothing reads it yet. */
	@Test
	void onlyTheGoblinsAreEvil() {
		Races races = ShippedRaces.load();

		assertTrue(template(races, GOBLIN).evil());
		assertFalse(template(races, DWARF).evil());
		assertFalse(template(races, ELF).evil());
	}

	/**
	 * §S3.1: the first ruler is found by scanning the roster backwards, so declaration order decides
	 * who rules. Sorting it would be the cosmetic-looking change that seats a different figure.
	 */
	@Test
	void theRosterKeepsTheOrderTheFileWroteItIn(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", people("[\"dwarfcraft:zealot\", \"dwarfcraft:archon\", "
				+ "\"dwarfcraft:bard\"]"));

		assertEquals(List.of(id("zealot"), id("archon"), id("bard")),
				template(ShippedRaces.load(List.of(pack)), ELF).positions());
	}

	@Test
	void anOfficeListedTwiceIsRefused(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", people("[\"dwarfcraft:archon\", \"dwarfcraft:archon\"]"));

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	@Test
	void aRosterWithNoOfficesIsRefused(@TempDir Path pack) throws IOException {
		// A civilization seats a ruler at founding and is never headless (§S3.1). An empty roster
		// would present as a founding that throws, or worse, as a civ with nobody in charge.
		write(pack, "elf.json", people("[]"));

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	/** The ethics registry's posture, kept here: a malformed token fails the reload, named. */
	@Test
	void aMalformedStanceTokenFailsTheReloadAndNamesTheFile(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", people(null, "\"dwarfcraft:theft\": \"Not A Stance\"", null));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("elf.json"),
				() -> "the failure does not name the file to fix: " + refused.getMessage());
	}

	@Test
	void aMalformedTriggerTokenFailsTheReload(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", people(null, "\"THEFT\": \"dwarfcraft:acceptable\"", null));

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	/**
	 * A stance no pack declares is caught at the dereference rather than at load: the two loaders
	 * have no ordering between them, so the race table cannot resolve against ethics at load. What
	 * matters is that it fails somewhere, loudly, naming the reference.
	 */
	@Test
	void aStanceNoPackDeclaresFailsAtTheDereference(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", people(null, "\"dwarfcraft:theft\": \"dwarfcraft:mild_tutting\"",
				null));

		Races races = ShippedRaces.load(List.of(pack));
		EthicBlock block = template(races, ELF).ethics();
		Ethics ethics = ShippedRegistries.ethics();

		IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
				() -> block.layer(ethics));

		assertTrue(refused.getMessage().contains("mild_tutting"), refused.getMessage());
	}

	/** A block short of a trigger is caught at the same point, by §E3's completeness rule. */
	@Test
	void aBlockMissingATriggerFailsAtTheDereference(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", people(null, null, "\"dwarfcraft:theft\": \"dwarfcraft:acceptable\""));

		EthicBlock block = template(ShippedRaces.load(List.of(pack)), ELF).ethics();
		Ethics ethics = ShippedRegistries.ethics();

		assertThrows(IllegalArgumentException.class, () -> block.layer(ethics));
	}

	@Test
	void aTypoInTheCivBlockFailsTheReload(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", people(null, null, null, "\"positons\": []"));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("positons"), refused.getMessage());
	}

	/**
	 * §S3.7 and this entry's own scope, guarded where they can be broken: there is no tier field,
	 * and there is no per-entity ethic override. Both would load silently as ignored keys without
	 * the whitelist, and both are decisions this entry made rather than omissions.
	 *
	 * <p>The override reopens when the first live-clock entity kind or the live-play ethic toggle
	 * lands. Until then a field nothing writes cannot be told apart from one someone forgot.
	 */
	@Test
	void neitherATierNorAnEthicOverrideIsAcceptedAnywhere(@TempDir Path pack) throws IOException {
		for (String field : List.of("\"tier\": 1", "\"ethics_override\": {}")) {
			write(pack, "elf.json", people(null, null, null, field));

			assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)),
					() -> "a race file declaring " + field + " loaded anyway");
		}
	}

	/**
	 * The one field whose typo would otherwise be silent, the same reading a trait's {@code mixing}
	 * gets: a misspelled {@code range} leaves the value a racial constant, which reads as a world
	 * where every civ of a people happens to agree.
	 */
	@Test
	void aTypoInsideAValueDeclarationFailsTheReload(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", people(null, null, null, null,
				"\"dwarfcraft:law\": {\"base\": 10, \"rnage\": {\"min\": 0, \"max\": 20}}"));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("rnage"), refused.getMessage());
		assertTrue(refused.getMessage().contains("law"), refused.getMessage());
	}

	@Test
	void aTypoInsideARangeFailsTheReload(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", people(null, null, null, null,
				"\"dwarfcraft:law\": {\"base\": 10, \"range\": {\"min\": 0, \"mx\": 20}}"));

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	@Test
	void aBaseOutsideItsOwnRangeIsRefused() {
		// A number that can never be produced and never read. Refused where it enters rather than
		// discovered as a base nobody could find in a generated civ.
		assertThrows(IllegalArgumentException.class, () -> new ValueDeclaration(30, 0, 20));
	}

	@Test
	void anInvertedRangeIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> new ValueDeclaration.Range(20, 0));
	}

	@Test
	void aStrengthOffTheScaleIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> new ValueDeclaration(51));
		assertThrows(IllegalArgumentException.class, () -> new ValueDeclaration.Range(-60, 0));
	}

	@Test
	void aRacialConstantIsOneFieldWithAnAbsentStateRatherThanAFlag() {
		ValueDeclaration flat = new ValueDeclaration(20);
		ValueDeclaration rolled = new ValueDeclaration(20, 10, 30);

		assertEquals(Optional.empty(), flat.range());
		assertEquals(new ValueDeclaration.Range(10, 30), rolled.range().orElseThrow());
		assertEquals(21, rolled.range().orElseThrow().width());
	}

	@Test
	void aBeastMayNotDeclareACivilization(@TempDir Path pack) throws IOException {
		// A dragon has no offices. The block would be data no path can reach, which is the state
		// this entry refused to ship on purpose.
		write(pack, "wyrm.json", people(null).replace("\"language\"", "\"wild\": true, \"language\""));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("wyrm.json"), refused.getMessage());
	}

	@Test
	void aPackMayAddAPeopleThatFoundsCivilizationsWithoutTouchingJava(@TempDir Path pack)
			throws IOException {
		// Nothing in Java names kobold, and nothing was touched for this test to found one.
		write(pack, "kobold.json", people(null));

		CivTemplate kobold = template(ShippedRaces.load(List.of(pack)), id("kobold"));

		assertEquals(id("forest_retreat"), kobold.defaultSiteType());
		assertEquals(List.of(id("archon")), kobold.positions());
		assertFalse(kobold.evil());
	}

	private static CivTemplate template(Races races, Identifier people) {
		return races.get(people).orElseThrow(() -> new AssertionError("no " + people + " loaded"))
				.civilization().orElseThrow(() -> new AssertionError(people + " founds nothing"));
	}

	private static Identifier stance(CivTemplate template, String trigger) {
		return template.ethics().stance(id(trigger)).orElseThrow();
	}

	/** A people whose civ block is well-formed and minimal, with {@code positions} replaced. */
	private static String people(String positions) {
		return people(positions, null, null, null, null);
	}

	private static String people(String positions, String ethic, String onlyEthic) {
		return people(positions, ethic, onlyEthic, null, null);
	}

	private static String people(String positions, String ethic, String onlyEthic, String extra) {
		return people(positions, ethic, onlyEthic, extra, null);
	}

	/**
	 * A well-formed people that founds civilizations. The ethics block is whatever {@code onlyEthic}
	 * says, or the shipped triggers with one row optionally replaced by {@code ethic}; {@code extra}
	 * is a raw field pasted into the civ block, for the cases that are about a key nobody accepts.
	 */
	private static String people(String positions, String ethic, String onlyEthic, String extra,
			String value) {
		String ethics = onlyEthic != null ? onlyEthic
				: ethic != null ? ethic + ", \"dwarfcraft:treason\": \"dwarfcraft:unthinkable\""
				: "\"dwarfcraft:theft\": \"dwarfcraft:acceptable\"";

		return "{\"language\": \"dwarfcraft:elvish\", \"lifespan\": {\"min\": 150, \"max\": 170}, "
				+ "\"adult_age\": 12, \"civilization\": {"
				+ "\"default_site_type\": \"dwarfcraft:forest_retreat\", "
				+ "\"positions\": " + (positions == null ? "[\"dwarfcraft:archon\"]" : positions) + ", "
				+ "\"ethics\": {" + ethics + "}, "
				+ "\"values\": {" + (value == null ? "\"dwarfcraft:law\": {\"base\": 10}" : value) + "}"
				+ (extra == null ? "" : ", " + extra) + "}}";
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
