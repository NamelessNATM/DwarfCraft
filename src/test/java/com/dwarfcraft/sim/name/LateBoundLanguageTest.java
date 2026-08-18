package com.dwarfcraft.sim.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.language.Language;
import com.dwarfcraft.sim.language.Languages;
import com.dwarfcraft.sim.language.ShippedLanguages;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.region.RegionTables;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * T1.4: <b>a tongue is a name resolved at use, and nothing between the race table and the render
 * call holds a language</b> (§S3.1, §S3.1.2).
 *
 * <p>There is no language field on a civilization — {@code CivRecordTest} reads that off the record
 * itself — and this is the other half of the same claim: the token a people declares is looked up
 * afresh every time a name is composed and every time one is rendered. The cache that would break
 * it is the obvious optimisation, so the property is asserted from both ends: a race table that
 * changes changes the tongue of the next name generated, and one stored name renders through
 * whichever pool it is handed, in either order, without being written back.
 *
 * <p>Elvish and goblin ship here, which is what makes the shipped half of it observable: before
 * this entry every people but the dwarves named itself in a tongue no pack defined, so a resolution
 * defect and the English fallback were the same output.
 */
class LateBoundLanguageTest {
	private static final Lexicon LEXICON = ShippedLexicon.load();
	private static final NameGrammar TYPES = ShippedNameTypes.load();
	private static final Grammar GRAMMAR = shippedGrammar();
	private static final Languages LANGUAGES = ShippedLanguages.load();

	private static final Identifier ELF = id("elf");
	private static final Identifier ELVISH = id("elvish");
	private static final Identifier GOBLIN_TONGUE = id("goblin");

	/** "Ironoath of Mountains", in whatever tongue the language slot names. */
	private static final List<Name.Part> IRONOATH = List.of(
			new Name.Part(id("iron"), id("front_compound")),
			new Name.Part(id("oath"), id("rear_compound")),
			new Name.Part(id("mountain"), id("of_x")));

	/**
	 * The shipped half: every people the world can found sites out of now names itself in a tongue
	 * that exists and covers every concept a name can be built from.
	 *
	 * <p>Coverage rather than mere presence, because a cipher missing one concept is a name with one
	 * English slot in the middle of it (§S10.4) — legible, and indistinguishable from a typo in the
	 * concept id.
	 */
	@Test
	void everyPeoplesTongueShipsAndCiphersTheWholeLexicon() {
		Races races = ShippedRaces.load();
		List<Identifier> peoples = races.peoples();

		assertFalse(peoples.isEmpty(), "the shipped pack has no peoples in it, so this asserts nothing");

		for (Identifier id : peoples) {
			Race people = races.get(id).orElseThrow();
			Language tongue = LANGUAGES.get(people.language()).orElseThrow(
					() -> new AssertionError(people + " names itself in a tongue no pack ships"));

			for (Identifier concept : LEXICON.concepts()) {
				assertTrue(tongue.covers(concept),
						() -> people.language() + " has no word for " + concept);
			}
		}
	}

	/**
	 * The beasts are the live proof that the fallback is still a path and not a dead branch: their
	 * tongue does not ship, and a name in it renders wholly in English rather than failing or
	 * blanking (§S10.4). Shipping it later is a content decision, not a repair.
	 */
	@Test
	void aBeastsTongueDoesNotShipAndItsNamesRenderInEnglish() {
		Races races = ShippedRaces.load();
		Identifier wild = races.ids().stream()
				.map(id -> races.get(id).orElseThrow())
				.filter(Race::wild)
				.map(Race::language)
				.filter(language -> LANGUAGES.get(language).isEmpty())
				.findFirst()
				.orElseThrow(() -> new AssertionError(
						"every wild race's tongue now ships; this test needs one that does not, and "
								+ "the case it guards — a declared tongue no pack defines — is still legal"));

		Name beast = new Name(wild, NameTypes.BEAST, IRONOATH);

		// English words, native glue: the fallback is per slot (§S10.4), so what widens is the word
		// and not the shape of the name around it.
		assertEquals("Ironoath Mountains", nativeRenderer().render(beast));
		assertEquals(new NativeRenderer(GRAMMAR, Languages.EMPTY, LEXICON).render(beast),
				nativeRenderer().render(beast));
		assertFalse(nativeRenderer().translatesFully(beast));
	}

	/**
	 * Composition reads the race table it was handed, at the moment it composes. A pack that renames
	 * a people's tongue renames what the next figure of that people is called, with nothing to
	 * invalidate — which is the property a resolved-once index would take away.
	 */
	@Test
	void theNextNameIsComposedInTheTongueTheRaceTableDeclaresNow(@TempDir Path pack)
			throws IOException {
		Races before = ShippedRaces.load();
		Name first = person(before, ELF, RandomSource.create(7));

		assertEquals(ELVISH, first.language());

		write(pack, "{\"language\": \"dwarfcraft:goblin\", \"lifespan\": {\"min\": 160, \"max\": 180}, "
				+ "\"adult_age\": 20, \"maturity_age\": 25}");

		Races after = ShippedRaces.load(List.of(TestPacks.SHIPPED, pack));
		Name second = person(after, ELF, RandomSource.create(7));

		assertEquals(GOBLIN_TONGUE, second.language(),
				"the elves were renamed into another tongue and a name came out in the old one");
		assertEquals(ELVISH, first.language(),
				"a name already composed was rewritten by a reload; a stored name is a fact, not a view");
		assertEquals(first.parts(), second.parts(),
				"the tongue is the only thing that moved, so the same seed must draw the same concepts");
	}

	/**
	 * The render half. One stored tuple, three pools, in an order that would let any cache win once:
	 * the shipped pool, a pool with no tongues at all, and the shipped pool again. A cipher held
	 * anywhere would survive the middle call, and the third call would agree with it for the wrong
	 * reason.
	 */
	@Test
	void oneStoredNameRendersThroughWhicheverPoolItIsHanded() {
		Name elvish = new Name(ELVISH, NameTypes.PERSON, IRONOATH);
		Tag stored = Name.CODEC.encodeStart(NbtOps.INSTANCE, elvish).getOrThrow();

		String native1 = new NativeRenderer(GRAMMAR, LANGUAGES, LEXICON).render(elvish);
		String withNoTongues = new NativeRenderer(GRAMMAR, Languages.EMPTY, LEXICON).render(elvish);
		String native2 = new NativeRenderer(GRAMMAR, LANGUAGES, LEXICON).render(elvish);

		assertEquals("Nerathlethien Oreleth", native1);
		assertEquals("Ironoath Mountains", withNoTongues,
				"a pool that ships no tongues rendered a name in one anyway");
		assertEquals(native1, native2);
		assertNotEquals(native1, withNoTongues);

		assertEquals(stored, Name.CODEC.encodeStart(NbtOps.INSTANCE, elvish).getOrThrow(),
				"rendering wrote back into the tuple");
	}

	/**
	 * Where the cache would have to live if there were one, read off the record: the snapshot a
	 * generation worker is handed carries the peoples and the tables a name is built from, and no
	 * language pool. A worker cannot resolve a tongue because it is never given anything to resolve
	 * it against — which is the structural half of §S3.1.2, and holds without any test composing a
	 * name at all.
	 */
	@Test
	void theGenerationSnapshotCarriesNoLanguagePool() {
		List<String> components = new ArrayList<>();

		for (RecordComponent component : RegionTables.class.getRecordComponents()) {
			components.add(component.getName());
			assertNotEquals(Languages.class, component.getType(),
					"a generation worker was handed a language pool; a tongue is resolved at render "
							+ "(§S3.1.2), and a table on the worker is the cache that outlives its source");
		}

		assertEquals(List.of("lexicon", "grammar", "races", "forms", "sets"), components,
				"the generation snapshot grew a table; a name is composed from concepts and shapes");
	}

	private static Name person(Races races, Identifier race, RandomSource random) {
		return NameComposer.person(LEXICON, races.get(race).orElseThrow().language(), TYPES, random);
	}

	private static void write(Path pack, String json) throws IOException {
		Path dir = pack.resolve("data/dwarfcraft/dwarfcraft/race");
		Files.createDirectories(dir);
		Files.writeString(dir.resolve("elf.json"), json);
	}

	private static NativeRenderer nativeRenderer() {
		return new NativeRenderer(GRAMMAR, LANGUAGES, LEXICON);
	}

	private static EnglishRenderer english() {
		return new EnglishRenderer(GRAMMAR, LEXICON);
	}

	private static Grammar shippedGrammar() {
		try (CloseableResourceManager resources = TestPacks.shipped()) {
			return new GrammarLoader().reloadFrom(resources);
		}
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
