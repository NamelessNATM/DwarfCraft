package com.dwarfcraft.sim.value;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.EthicsLoader;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * §E6's prose, and the ban §E4 puts on everything else reading a value strength.
 *
 * <p>The two source scans are the point of this file. §E4 says values must not gate labour priority,
 * dialogue, combat or trade until DF's behaviour there is confirmed — a rule about code that does
 * not exist, which is the kind of rule that survives exactly as long as everyone remembers it.
 * Reading the source is crude and cannot be satisfied by an indirection: the day something else
 * resolves a strength, or reaches into the prose bank to find one, this fails on that commit.
 */
class ValueProseTest {
	private static final Path MAIN = Path.of("src/main/java");

	private static final EthicsLoader.Tables SHIPPED = ShippedRegistries.load();

	private static final Identifier LAW = id("law");
	private static final Identifier TRUTH = id("truth");
	private static final Identifier POWER = id("power");

	private static final Identifier REVERE = id("revere");
	private static final Identifier INDIFFERENT = id("indifferent");
	private static final Identifier ABHOR = id("abhor");

	/**
	 * §E4's "one confirmed consumer", as a build failure. Prose resolves a strength; nothing else
	 * in the mod may, and a test that also called it would be the loophole — so the scan covers
	 * {@code src/main/java} and tests are the stated exception rather than an accident.
	 */
	@Test
	void proseIsTheOnlyThingThatResolvesAValue() {
		assertEquals(
				Set.of("ValueProse.java"),
				filesMatching(Pattern.compile("ValueResolution\\.of\\(")),
				"something other than prose reads a value strength (§E4)");
	}

	/**
	 * And nothing reaches the bank to get one second-hand. The loader builds it and prose owns it;
	 * a labour scheduler that started ranking jobs by which sentence a figure produces would be
	 * §E4's forbidden hook wearing a costume.
	 */
	@Test
	void nothingMechanicalReachesTheProseBank() {
		assertEquals(
				Set.of("ValueProse.java", "EthicsLoader.java"),
				filesMatching(Pattern.compile("ValueProse")),
				"a consumer other than the loader holds the prose bank (§E4)");
	}

	/** The shipped bands tile the scale and the shipped taxonomy is described at every band. */
	@Test
	void everyShippedValueTypeSpeaksAtEveryBand() {
		ValueBands bands = SHIPPED.bands();

		assertEquals(7, bands.size());
		assertEquals(ValueStrength.MIN, bands.bands().getFirst().min());
		assertEquals(ValueStrength.MAX, bands.bands().getLast().max());
		assertEquals(INDIFFERENT, bands.silent().id());
		assertEquals(6, bands.spoken().size());

		assertEquals(SHIPPED.values().size(), SHIPPED.prose().size());

		for (Identifier type : SHIPPED.values().ids()) {
			for (Identifier band : bands.spoken()) {
				String template = SHIPPED.prose().template(type, band).orElseThrow(
						() -> new AssertionError(type + " says nothing at " + band));

				assertTrue(template.contains(ValueProse.SUBJECT), template);
			}
		}
	}

	/** Every strength on the scale lands in exactly one band — that is what makes prose total. */
	@Test
	void everyStrengthOnTheScaleHasABand() {
		ValueBands bands = SHIPPED.bands();

		for (int strength = ValueStrength.MIN; strength <= ValueStrength.MAX; strength++) {
			int value = strength;
			List<ValueBand> holding = bands.bands().stream()
					.filter(band -> band.contains(value)).toList();

			assertEquals(1, holding.size(), () -> "strength " + value + " is in " + holding);
			assertEquals(holding.getFirst(), bands.band(strength));
		}
	}

	/**
	 * §E4: below the threshold the answer is nothing at all. Not "has no strong feelings about the
	 * law" — a figure indifferent to something does not raise it.
	 */
	@Test
	void aValueBelowThresholdYieldsNoSentence() {
		ValueBand silent = SHIPPED.bands().silent();

		for (int strength = silent.min(); strength <= silent.max(); strength++) {
			ValueChain chain = chain(Map.of(LAW, strength));

			assertEquals(Optional.empty(), SHIPPED.prose().sentence(chain, LAW, "Urist"),
					"strength " + strength + " produced a sentence");
		}

		// The neutral default is the same silence, arrived at from no tier at all.
		ValueChain indifferent = ValueChain.of(SHIPPED.values(),
				ValueProfile.empty(ValueTier.CIV));

		assertEquals(List.of(), SHIPPED.prose().forFigure(indifferent, "Urist"));

		// And the first strength outside the silent band does speak.
		assertTrue(SHIPPED.prose()
				.sentence(chain(Map.of(LAW, silent.max() + 1)), LAW, "Urist").isPresent());
	}

	/** A figure speaks about what they hold and nothing else, in the value table's order. */
	@Test
	void aFigureSpeaksOnlyOfWhatTheyCareAbout() {
		ValueChain chain = chain(Map.of(LAW, 50, TRUTH, 0, POWER, -50));
		List<String> said = SHIPPED.prose().forFigure(chain, "Urist");

		assertEquals(2, said.size(), said.toString());
		assertEquals(SHIPPED.prose().template(LAW, REVERE).orElseThrow().replace("{name}", "Urist"),
				said.getFirst());
		assertEquals(SHIPPED.prose().template(POWER, ABHOR).orElseThrow().replace("{name}", "Urist"),
				said.getLast());

		for (String sentence : said) {
			assertTrue(sentence.startsWith("Urist "), sentence);
			assertFalse(sentence.contains("{"), () -> "unsubstituted token in " + sentence);
		}
	}

	/**
	 * Prose reads the chain at query time (§E6). A figure minted under one culture describes the
	 * culture as it stands now, so the sentence has to move when the tier below them does.
	 */
	@Test
	void theSentenceFollowsTheChainRatherThanASnapshot() {
		ValueProfile drifted = ValueProfile.of(ValueTier.CULTURE, SHIPPED.values(), Map.of(LAW, -50));
		ValueChain before = chain(Map.of(LAW, 50));
		ValueChain after = new ValueChain(SHIPPED.values(),
				ValueProfile.of(ValueTier.CIV, SHIPPED.values(), Map.of(LAW, 50)), drifted,
				ValueProfile.empty(ValueTier.BELIEF), ValueProfile.empty(ValueTier.PERSONAL));

		assertEquals(SHIPPED.prose().template(LAW, REVERE).map(t -> t.replace("{name}", "Urist")),
				SHIPPED.prose().sentence(before, LAW, "Urist"));
		assertEquals(SHIPPED.prose().template(LAW, ABHOR).map(t -> t.replace("{name}", "Urist")),
				SHIPPED.prose().sentence(after, LAW, "Urist"));
	}

	/** A type nobody wrote prose for is silent rather than broken — curation is content (§E9.2). */
	@Test
	void aTypeWithNoBankIsSilentAtEveryStrength() {
		ValueProse none = ValueProse.empty(SHIPPED.bands());

		for (int strength : new int[] {ValueStrength.MIN, -20, 20, ValueStrength.MAX}) {
			assertEquals(Optional.empty(),
					none.sentence(chain(Map.of(LAW, strength)), LAW, "Urist"));
		}

		assertEquals(0, none.size());
	}

	@Test
	void proseForSomethingUnregisteredFailsTheLoad(@TempDir Path pack) throws IOException {
		writePack(pack);
		write(pack, "value_prose", "theft", bank("{name} steals."));

		assertMessage(pack, "theft");
	}

	/** §E7: half a bank is silence exactly where the author meant to speak. */
	@Test
	void aBankMissingABandFailsTheLoad(@TempDir Path pack) throws IOException {
		writePack(pack);
		write(pack, "value_prose", "law",
				"{\"bands\": {\"dwarfcraft:fond\": \"{name} likes the law.\"}}");

		assertMessage(pack, "dwarfcraft:cold");
	}

	/** The silent band is silent by construction; a pack cannot make indifference speak. */
	@Test
	void proseForTheSilentBandFailsTheLoad(@TempDir Path pack) throws IOException {
		writePack(pack);
		write(pack, "value_prose", "law", "{\"bands\": {"
				+ "\"dwarfcraft:fond\": \"{name} likes the law.\","
				+ "\"dwarfcraft:cold\": \"{name} dislikes the law.\","
				+ "\"dwarfcraft:indifferent\": \"{name} has no feelings about the law.\"}}");

		assertMessage(pack, "indifferent");
	}

	@Test
	void anUnknownTokenFailsTheLoad(@TempDir Path pack) throws IOException {
		writePack(pack);
		write(pack, "value_prose", "law", bank("{nmae} likes the law."));

		assertMessage(pack, "{nmae}");
	}

	@Test
	void aTemplateWithNoSubjectFailsTheLoad(@TempDir Path pack) throws IOException {
		writePack(pack);
		write(pack, "value_prose", "law", bank("Likes the law."));

		assertMessage(pack, ValueProse.SUBJECT);
	}

	/** A gap is a strength resolution can produce and prose cannot describe. */
	@Test
	void bandsWithAGapFailTheLoad(@TempDir Path pack) throws IOException {
		writePack(pack);
		write(pack, "value_band", "fond", "{\"min\": 2, \"max\": 50}");

		assertMessage(pack, "strength 1");
	}

	@Test
	void overlappingBandsFailTheLoad(@TempDir Path pack) throws IOException {
		writePack(pack);
		write(pack, "value_band", "cold", "{\"min\": -50, \"max\": 5}");

		assertMessage(pack, "a second time");
	}

	/** A single band spanning the scale holds indifference, so nobody would ever say anything. */
	@Test
	void oneBandCoveringEverythingFailsTheLoad(@TempDir Path pack) throws IOException {
		writePack(pack);

		for (String band : List.of("fond", "cold", "indifferent")) {
			Files.deleteIfExists(file(pack, "value_band", band));
		}

		write(pack, "value_band", "whatever", "{\"min\": -50, \"max\": 50}");

		assertMessage(pack, "indifference");
	}

	@Test
	void aPackWithNoBandsFailsTheLoad(@TempDir Path pack) throws IOException {
		writePack(pack);

		for (String band : List.of("fond", "cold", "indifferent")) {
			Files.delete(file(pack, "value_band", band));
		}

		assertMessage(pack, "no value bands loaded");
	}

	@Test
	void aBandRunningOffTheScaleFailsTheLoad(@TempDir Path pack) throws IOException {
		writePack(pack);
		write(pack, "value_band", "fond", "{\"min\": 1, \"max\": 500}");

		assertMessage(pack, "500");
	}

	private static void assertMessage(Path pack, String expected) {
		RuntimeException thrown = assertThrows(RuntimeException.class,
				() -> ShippedRegistries.load(List.of(pack)));

		assertTrue(String.valueOf(thrown.getMessage()).contains(expected),
				() -> "message did not name " + expected + ": " + thrown.getMessage());
	}

	/**
	 * The smallest pack that loads: the ethics the loader insists on, one value type, and three
	 * bands. Bands are cut differently from the shipped seven on purpose — nothing in the machinery
	 * may depend on how the scale happens to be sliced today (§E9.3).
	 */
	private static void writePack(Path pack) throws IOException {
		write(pack, "ethic_trigger", "theft", "{}");
		write(pack, "ethic_stance", "not_applicable", "{\"position\": 0}");
		write(pack, "value_type", "law", "{}");

		write(pack, "value_band", "cold", "{\"min\": -50, \"max\": -1}");
		write(pack, "value_band", "indifferent", "{\"min\": 0, \"max\": 0}");
		write(pack, "value_band", "fond", "{\"min\": 1, \"max\": 50}");
	}

	/** One type's bank over the minimal pack's two spoken bands, both saying {@code sentence}. */
	private static String bank(String sentence) {
		return "{\"bands\": {\"dwarfcraft:fond\": \"" + sentence + "\","
				+ "\"dwarfcraft:cold\": \"" + sentence + "\"}}";
	}

	private static ValueChain chain(Map<Identifier, Integer> personal) {
		return ValueChain.of(SHIPPED.values(), ValueProfile.empty(ValueTier.CIV),
				ValueProfile.empty(ValueTier.CULTURE),
				ValueProfile.of(ValueTier.PERSONAL, SHIPPED.values(), personal));
	}

	/**
	 * Every {@code .java} under {@code src/main/java} whose code matches, by file name. Comments are
	 * stripped first: the rule is about what the mod does, and a section of this design that cannot
	 * be explained in a javadoc without failing a test is a section nobody will explain.
	 */
	private static Set<String> filesMatching(Pattern pattern) {
		Set<String> matched = new TreeSet<>();

		try (Stream<Path> sources = Files.walk(MAIN)) {
			sources.filter(path -> path.toString().endsWith(".java"))
					.filter(path -> pattern.matcher(code(path)).find())
					.forEach(path -> matched.add(path.getFileName().toString()));
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + MAIN.toAbsolutePath(), failure);
		}

		assertTrue(!matched.isEmpty(), "nothing matched " + pattern + "; the scan is looking in the "
				+ "wrong place and would pass however many call sites existed");
		return matched;
	}

	private static String code(Path path) {
		return read(path).replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\n]*", " ");
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}

	private static void write(Path pack, String registry, String entry, String body)
			throws IOException {
		Path file = file(pack, registry, entry);
		Files.createDirectories(file.getParent());
		Files.writeString(file, body);
	}

	private static Path file(Path pack, String registry, String entry) {
		return pack.resolve("data").resolve("dwarfcraft").resolve("dwarfcraft").resolve(registry)
				.resolve(entry + ".json");
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
