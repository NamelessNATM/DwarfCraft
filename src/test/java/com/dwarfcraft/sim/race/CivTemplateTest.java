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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * T1.1: the civ template carries what a civilization dereferences (§S3.1), and the three shipped
 * ones differ in it.
 *
 * <p>T2.4b: it is a table of its own, and it is the template that names its peoples rather than the
 * people that declares a template. What that relation produces in the placement pool is {@code
 * PlacementPoolTest}'s; what a template file is allowed to say is here.
 */
class CivTemplateTest {
	private static final Identifier MOUNTAIN = id("mountain");
	private static final Identifier FOREST = id("forest");
	private static final Identifier EVIL = id("evil");

	private static final List<Identifier> TEMPLATES = List.of(MOUNTAIN, FOREST, EVIL);

	/** The shipped table: three templates, each naming one of the three peoples and no beast. */
	@Test
	void theThreeTemplatesShipAndEachNamesOneLivingPeople() {
		CivTemplates templates = ShippedCivTemplates.load();
		Races races = ShippedRaces.load();

		assertEquals(List.of(EVIL, FOREST, MOUNTAIN), templates.ids(),
				"the shipped templates changed; §S3.2.1's floor is derived from this count");

		List<Identifier> named = new ArrayList<>();

		for (Identifier id : TEMPLATES) {
			CivTemplate template = template(templates, id);

			assertEquals(1, template.races().size(),
					() -> id + " names something other than one people");

			for (Identifier people : template.races()) {
				assertFalse(races.get(people).orElseThrow(() -> new AssertionError(people
						+ " is named by " + id + " and no pack ships it")).wild(),
						() -> id + " is founded by a beast, which founds nothing (§A6.5)");
				named.add(people);
			}
		}

		assertEquals(races.peoples(), named.stream().sorted().toList(),
				"a shipped people founds nothing, or a template names one twice");
	}

	/**
	 * The dereference, against both real tables at once. Neither loader can check the other at load
	 * — they are separate listeners with no ordering — so this is where a stance naming a file that
	 * does not exist, or a trigger the pack has since dropped, is caught.
	 */
	@Test
	void everyShippedBlockResolvesToACompleteCivBaseline() {
		Ethics ethics = ShippedRegistries.ethics();
		CivTemplates templates = ShippedCivTemplates.load();

		for (Identifier id : TEMPLATES) {
			EthicLayer layer = template(templates, id).ethics().layer(ethics);

			assertEquals(ethics.triggerCount(), layer.size(),
					() -> id + " leaves a registered trigger unstanced");
		}
	}

	/** T1.1's other cross-registry half: every shipped value type is declared by every template. */
	@Test
	void everyShippedBlockDeclaresEveryValueType() {
		Values values = ShippedRegistries.values();
		CivTemplates templates = ShippedCivTemplates.load();

		for (Identifier id : TEMPLATES) {
			ValueDeclarations declared = template(templates, id).values();

			assertEquals(values.ids(), declared.ids(),
					() -> id + " does not declare exactly the shipped value types");
		}
	}

	/**
	 * §S3.1.1's mechanism, asserted on the shipped data rather than on a fixture: a value with no
	 * range is a racial constant and one with a range is per-civ character. Both cases have to be
	 * live in the pack, or the absent state is a code path nothing exercises.
	 */
	@Test
	void everyTemplateShipsBothRacialConstantsAndRolledValues() {
		CivTemplates templates = ShippedCivTemplates.load();

		for (Identifier id : TEMPLATES) {
			ValueDeclarations values = template(templates, id).values();
			List<Identifier> rolled = values.rolled();

			assertFalse(rolled.isEmpty(), () -> id + " rolls nothing: every civ of it is the same");
			assertNotEquals(values.ids(), rolled,
					() -> id + " declares no racial constant, so nothing about it is fixed");
		}
	}

	/** Craftsmanship is the dwarf constant: every mountain civilization agrees about it. */
	@Test
	void aValueWithNoRangeIsFlatAcrossEveryCivOfTheTemplate() {
		ValueDeclaration craftsmanship = template(ShippedCivTemplates.load(), MOUNTAIN).values()
				.get(id("craftsmanship")).orElseThrow();

		assertTrue(craftsmanship.range().isEmpty());
		assertEquals(40, craftsmanship.base());
	}

	/** §S3.7: what makes goblins primitive is data on this record, and it is all different data. */
	@Test
	void theThreeTemplatesDifferInEverythingACivDereferences() {
		CivTemplates templates = ShippedCivTemplates.load();
		CivTemplate dwarf = template(templates, MOUNTAIN);
		CivTemplate elf = template(templates, FOREST);
		CivTemplate goblin = template(templates, EVIL);

		assertEquals(3, Set.of(dwarf.defaultSiteType(), elf.defaultSiteType(),
				goblin.defaultSiteType()).size(), "two templates found the same kind of site");

		assertEquals(3, Set.of(dwarf.positions(), elf.positions(), goblin.positions()).size(),
				"two templates have the same offices");

		// One trigger the three answer three different ways. Theft rather than a survey, so the
		// assertion names the disagreement instead of counting differences.
		assertEquals(3, Set.of(stance(dwarf, "theft"), stance(elf, "theft"), stance(goblin, "theft"))
				.size(), "the three templates agree about theft");

		assertEquals(id("punish_serious"), stance(dwarf, "theft"));
		assertEquals(id("punish_exile"), stance(elf, "theft"));
		assertEquals(id("acceptable"), stance(goblin, "theft"));
	}

	/** The permissive block §S3.7 describes, asserted as permissiveness rather than as a list. */
	@Test
	void theGoblinBlockIsPermissiveWhereTheOtherTwoAreNot() {
		CivTemplates templates = ShippedCivTemplates.load();
		CivTemplate goblin = template(templates, EVIL);
		Identifier acceptable = id("acceptable");

		for (Identifier trigger : List.of(id("slavery"), id("torture_for_fun"), id("lying"),
				id("make_trophy_sapient"))) {
			assertEquals(acceptable, goblin.ethics().stance(trigger).orElseThrow(),
					() -> "goblins hold an opinion about " + trigger);
			assertNotEquals(acceptable, template(templates, MOUNTAIN).ethics().stance(trigger)
					.orElseThrow(),
					() -> "dwarves are as permissive about " + trigger + " as goblins are");
		}
	}

	/** §S3.7: the flag ships as data, set on exactly one template, and nothing reads it yet. */
	@Test
	void onlyTheGoblinsAreEvil() {
		CivTemplates templates = ShippedCivTemplates.load();

		assertTrue(template(templates, EVIL).evil());
		assertFalse(template(templates, MOUNTAIN).evil());
		assertFalse(template(templates, FOREST).evil());
	}

	/**
	 * §S3.1: the first ruler is found by scanning the roster backwards, so declaration order decides
	 * who rules. Sorting it would be the cosmetic-looking change that seats a different figure.
	 */
	@Test
	void theRosterKeepsTheOrderTheFileWroteItIn(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template("[\"dwarfcraft:zealot\", \"dwarfcraft:archon\", "
				+ "\"dwarfcraft:bard\"]"));

		assertEquals(List.of(id("zealot"), id("archon"), id("bard")),
				template(ShippedCivTemplates.load(List.of(pack)), FOREST).positions());
	}

	@Test
	void anOfficeListedTwiceIsRefused(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template("[\"dwarfcraft:archon\", \"dwarfcraft:archon\"]"));

		assertThrows(IllegalStateException.class, () -> ShippedCivTemplates.load(List.of(pack)));
	}

	@Test
	void aRosterWithNoOfficesIsRefused(@TempDir Path pack) throws IOException {
		// A civilization seats a ruler at founding and is never headless (§S3.1). An empty roster
		// would present as a founding that throws, or worse, as a civ with nobody in charge.
		write(pack, "forest.json", template("[]"));

		assertThrows(IllegalStateException.class, () -> ShippedCivTemplates.load(List.of(pack)));
	}

	/**
	 * T2.4b: the race list is the pool's membership, so a template naming nobody is a block no
	 * placement can ever reach — refused where it enters, rather than found as a template that
	 * contributes no entry and quietly lowers the world's civilization count.
	 */
	@Test
	void aTemplateNamingNoRacesIsRefused(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template(null, null, null, null, null, "[]"));

		assertThrows(IllegalStateException.class, () -> ShippedCivTemplates.load(List.of(pack)));
	}

	@Test
	void aRaceListedTwiceIsRefused(@TempDir Path pack) throws IOException {
		// One people dealt twice by one template is two entries against one quota, which is the
		// quota being outrun by the pool it bounds.
		write(pack, "forest.json", template(null, null, null, null, null,
				"[\"dwarfcraft:elf\", \"dwarfcraft:elf\"]"));

		assertThrows(IllegalStateException.class, () -> ShippedCivTemplates.load(List.of(pack)));
	}

	/** A template file with no race list at all is a codec failure, not an empty-by-default one. */
	@Test
	void aTemplateWithNoRaceFieldIsRefused(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template(null).replaceAll(
				"\"races\": \\[\"dwarfcraft:elf\"\\], ", ""));

		assertThrows(IllegalStateException.class, () -> ShippedCivTemplates.load(List.of(pack)));
	}

	/** The ethics registry's posture, kept here: a malformed token fails the reload, named. */
	@Test
	void aMalformedStanceTokenFailsTheReloadAndNamesTheFile(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template(null, "\"dwarfcraft:theft\": \"Not A Stance\"", null));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedCivTemplates.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("forest.json"),
				() -> "the failure does not name the file to fix: " + refused.getMessage());
	}

	@Test
	void aMalformedTriggerTokenFailsTheReload(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template(null, "\"THEFT\": \"dwarfcraft:acceptable\"", null));

		assertThrows(IllegalStateException.class, () -> ShippedCivTemplates.load(List.of(pack)));
	}

	/**
	 * A stance no pack declares is caught at the dereference rather than at load: the two loaders
	 * have no ordering between them, so the template table cannot resolve against ethics at load.
	 * What matters is that it fails somewhere, loudly, naming the reference.
	 */
	@Test
	void aStanceNoPackDeclaresFailsAtTheDereference(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template(null, "\"dwarfcraft:theft\": \"dwarfcraft:mild_tutting\"",
				null));

		EthicBlock block = template(ShippedCivTemplates.load(List.of(pack)), FOREST).ethics();
		Ethics ethics = ShippedRegistries.ethics();

		IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
				() -> block.layer(ethics));

		assertTrue(refused.getMessage().contains("mild_tutting"), refused.getMessage());
	}

	/** A block short of a trigger is caught at the same point, by §E3's completeness rule. */
	@Test
	void aBlockMissingATriggerFailsAtTheDereference(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template(null, null,
				"\"dwarfcraft:theft\": \"dwarfcraft:acceptable\""));

		EthicBlock block = template(ShippedCivTemplates.load(List.of(pack)), FOREST).ethics();
		Ethics ethics = ShippedRegistries.ethics();

		assertThrows(IllegalArgumentException.class, () -> block.layer(ethics));
	}

	@Test
	void aTypoInTheTemplateFailsTheReload(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template(null, null, null, "\"positons\": []"));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedCivTemplates.load(List.of(pack)));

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
			write(pack, "forest.json", template(null, null, null, field));

			assertThrows(IllegalStateException.class,
					() -> ShippedCivTemplates.load(List.of(pack)),
					() -> "a template file declaring " + field + " loaded anyway");
		}
	}

	/**
	 * <b>A language field is refused too, and for a reason of its own</b> (T2.4b). The tongue a civ's
	 * names are composed in is {@link Race#language} — the people that founded it — and one template
	 * can be founded by several peoples, so a token here would be one answer to a question with
	 * several correct ones, quietly overriding all of them.
	 */
	@Test
	void aTemplateMayNotDeclareALanguage(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template(null, null, null, "\"language\": \"dwarfcraft:elvish\""));

		assertThrows(IllegalStateException.class, () -> ShippedCivTemplates.load(List.of(pack)));
	}

	/**
	 * The one field whose typo would otherwise be silent, the same reading a trait's {@code mixing}
	 * gets: a misspelled {@code range} leaves the value a racial constant, which reads as a world
	 * where every civ of a template happens to agree.
	 */
	@Test
	void aTypoInsideAValueDeclarationFailsTheReload(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template(null, null, null, null,
				"\"dwarfcraft:law\": {\"base\": 10, \"rnage\": {\"min\": 0, \"max\": 20}}"));

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedCivTemplates.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("rnage"), refused.getMessage());
		assertTrue(refused.getMessage().contains("law"), refused.getMessage());
	}

	@Test
	void aTypoInsideARangeFailsTheReload(@TempDir Path pack) throws IOException {
		write(pack, "forest.json", template(null, null, null, null,
				"\"dwarfcraft:law\": {\"base\": 10, \"range\": {\"min\": 0, \"mx\": 20}}"));

		assertThrows(IllegalStateException.class, () -> ShippedCivTemplates.load(List.of(pack)));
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
	void aPackMayAddATemplateWithoutTouchingJava(@TempDir Path pack) throws IOException {
		// Nothing in Java names the kobolds, and nothing was touched for this test to found them.
		write(pack, "kobold_kingdom.json", template(null).replace("dwarfcraft:elf",
				"dwarfcraft:kobold"));

		CivTemplate kobolds = template(ShippedCivTemplates.load(List.of(pack)),
				id("kobold_kingdom"));

		assertEquals(id("forest_retreat"), kobolds.defaultSiteType());
		assertEquals(List.of(id("archon")), kobolds.positions());
		assertEquals(List.of(id("kobold")), kobolds.races());
		assertFalse(kobolds.evil());
	}

	private static CivTemplate template(CivTemplates templates, Identifier id) {
		return templates.get(id).orElseThrow(() -> new AssertionError("no " + id + " loaded"));
	}

	private static Identifier stance(CivTemplate template, String trigger) {
		return template.ethics().stance(id(trigger)).orElseThrow();
	}

	/**
	 * The site-shaping half of a well-formed template (F1.4). Every field of it is required, so this
	 * is part of what makes the fixtures above well-formed rather than an optional decoration — and
	 * a case that wants one of them missing removes it from the string the way the race-list case
	 * does.
	 */
	private static final String SHAPING =
			"\"biome_support\": {\"minecraft:forest\": 100}, "
					+ "\"start_biome\": [\"minecraft:forest\"], "
					+ "\"settlement_biome\": [\"minecraft:forest\"], "
					+ "\"likes_site\": [\"dwarfcraft:forest_retreat\"], "
					+ "\"tolerates_site\": [\"dwarfcraft:forest_retreat\"], "
					+ "\"farming\": {\"indoor_farming\": false, \"outdoor_farming\": true, "
					+ "\"indoor_orchards\": false, \"outdoor_orchards\": true}, ";

	/** A well-formed template with {@code positions} replaced. */
	private static String template(String positions) {
		return template(positions, null, null, null, null, null);
	}

	private static String template(String positions, String ethic, String onlyEthic) {
		return template(positions, ethic, onlyEthic, null, null, null);
	}

	private static String template(String positions, String ethic, String onlyEthic, String extra) {
		return template(positions, ethic, onlyEthic, extra, null, null);
	}

	private static String template(String positions, String ethic, String onlyEthic, String extra,
			String value) {
		return template(positions, ethic, onlyEthic, extra, value, null);
	}

	/**
	 * A well-formed civ template. The ethics block is whatever {@code onlyEthic} says, or one row
	 * optionally replaced by {@code ethic}; {@code extra} is a raw field pasted in, for the cases
	 * that are about a key nobody accepts.
	 */
	private static String template(String positions, String ethic, String onlyEthic, String extra,
			String value, String races) {
		String ethics = onlyEthic != null ? onlyEthic
				: ethic != null ? ethic + ", \"dwarfcraft:treason\": \"dwarfcraft:unthinkable\""
				: "\"dwarfcraft:theft\": \"dwarfcraft:acceptable\"";

		return "{\"default_site_type\": \"dwarfcraft:forest_retreat\", "
				+ SHAPING
				+ "\"races\": " + (races == null ? "[\"dwarfcraft:elf\"]" : races) + ", "
				+ "\"positions\": " + (positions == null ? "[\"dwarfcraft:archon\"]" : positions) + ", "
				+ "\"ethics\": {" + ethics + "}, "
				+ "\"values\": {" + (value == null ? "\"dwarfcraft:law\": {\"base\": 10}" : value) + "}"
				+ (extra == null ? "" : ", " + extra) + "}";
	}

	private static void write(Path pack, String file, String json) throws IOException {
		Path directory = pack.resolve("data/dwarfcraft/dwarfcraft/civ_template");
		Files.createDirectories(directory);
		Files.writeString(directory.resolve(file), json);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
