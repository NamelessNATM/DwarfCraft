package com.dwarfcraft.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.Feasibility;
import com.dwarfcraft.sim.sizing.Grounding;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Every translation key the sizing menu asks for exists.
 *
 * <p>A missing key does not fail, crash or log — it renders as {@code dwarfcraft.sizing.whatever} in
 * the middle of the screen, which is the one defect in a menu that cannot be caught by anything the
 * build already does. The screen itself needs a running client to look at; this needs neither, and
 * it covers the failure that would actually ship.
 *
 * <p>Reads the client source as text, the way {@code ReadOnlyCommandTest} reads the command package:
 * the test source set does not depend on the client one, and a compile-time link would be a
 * different and heavier arrangement for no more coverage.
 */
class SizingLangTest {
	private static final Path CLIENT = Path.of("src/client/java/com/dwarfcraft/client");

	private static final Path LANG = Path.of("src/main/resources/assets/dwarfcraft/lang/en_us.json");

	/** Keys written out in full in the source. */
	private static final Pattern LITERAL_KEY = Pattern.compile("\"(dwarfcraft\\.[a-z_.]+)\"");

	@Test
	void everyLiteralKeyTheMenuUsesIsTranslated() {
		JsonObject lang = lang();
		Set<String> missing = new TreeSet<>();

		for (String key : literalKeys()) {
			// Prefixes that are completed at runtime from an enum are checked below; the fragment
			// itself is never looked up, so its absence from the lang file means nothing.
			if (!lang.has(key) && !isPrefix(key)) {
				missing.add(key);
			}
		}

		assertTrue(missing.isEmpty(),
				() -> "the sizing menu would render these as raw keys: " + missing);
	}

	/**
	 * The keys built by pasting an enum's serialized name onto a prefix. These are the ones a new
	 * ladder step silently breaks: adding a size is a one-line change that renders as a raw key in
	 * the one place the player is choosing between them.
	 */
	@Test
	void everyLadderStepAndBandIsTranslated() {
		JsonObject lang = lang();
		Set<String> missing = new TreeSet<>();

		for (WorldSize size : WorldSize.values()) {
			require(lang, "dwarfcraft.sizing.size." + size.getSerializedName(), missing);
		}

		for (CivDensity density : CivDensity.values()) {
			require(lang, "dwarfcraft.sizing.density." + density.getSerializedName(), missing);
		}

		for (Feasibility.Band band : Feasibility.Band.values()) {
			require(lang, "dwarfcraft.sizing.band." + band.name().toLowerCase(Locale.ROOT), missing);
		}

		assertTrue(missing.isEmpty(), () -> "untranslated ladder steps or bands: " + missing);
	}

	/**
	 * The grounding markers and their legends, whose keys are derived in {@code Grounding} rather
	 * than written on the screen — so no literal in the client source names them and the check above
	 * cannot see them.
	 *
	 * <p>The failure this catches is worse than a raw key elsewhere on the menu: a term whose marker
	 * did not render is a number with nothing saying whether it was measured, which is the state
	 * §S3.2.1 exists to end.
	 */
	@Test
	void everyGroundingMarkerAndItsLegendIsTranslated() {
		JsonObject lang = lang();
		Set<String> missing = new TreeSet<>();

		for (Grounding grounding : Grounding.values()) {
			require(lang, grounding.translationKey(), missing);
			require(lang, grounding.legendKey(), missing);
		}

		assertTrue(missing.isEmpty(), () -> "untranslated grounding markers: " + missing);
	}

	/**
	 * The menu's markers say what the console's markers say. They are two strings by necessity — the
	 * console cannot resolve a key — and two strings drift, which is the same failure
	 * {@code SizingReadoutTest} exists for one level up.
	 */
	@Test
	void theMenusMarkersReadTheSameAsTheConsoles() {
		JsonObject lang = lang();

		for (Grounding grounding : Grounding.values()) {
			assertTrue(grounding.marker().equals(lang.get(grounding.translationKey()).getAsString()),
				"the menu and the console disagree about " + grounding + "'s marker");
			assertTrue(grounding.legend().equals(lang.get(grounding.legendKey()).getAsString()),
				"the menu and the console disagree about " + grounding + "'s legend");
		}
	}

	/** The game rules the menu writes are edited on vanilla's screen too, so they need names. */
	@Test
	void theSizingGameRulesAreNamedAndDescribed() {
		JsonObject lang = lang();
		Set<String> missing = new TreeSet<>();

		for (String rule : new String[] {"world_size", "civ_density", "pre_history_years"}) {
			require(lang, "gamerule.dwarfcraft." + rule, missing);
			require(lang, "gamerule.dwarfcraft." + rule + ".description", missing);
		}

		assertTrue(missing.isEmpty(), () -> "game rules with no name on the create-world screen: " + missing);
	}

	private static void require(JsonObject lang, String key, Set<String> missing) {
		if (!lang.has(key)) {
			missing.add(key);
		}
	}

	/**
	 * Whether this literal is a prefix that gets an enum name pasted onto it rather than a key. They
	 * end in a dot in the source, which is exactly what distinguishes them.
	 */
	private static boolean isPrefix(String key) {
		return key.endsWith(".");
	}

	private static Set<String> literalKeys() {
		Set<String> keys = new TreeSet<>();

		try (Stream<Path> sources = Files.walk(CLIENT)) {
			for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
				Matcher matcher = LITERAL_KEY.matcher(Files.readString(source));

				while (matcher.find()) {
					keys.add(matcher.group(1));
				}
			}
		} catch (IOException failed) {
			throw new UncheckedIOException(failed);
		}

		assertTrue(!keys.isEmpty(), "no translation keys found; the source layout has moved");
		return keys;
	}

	private static JsonObject lang() {
		try {
			return JsonParser.parseString(Files.readString(LANG)).getAsJsonObject();
		} catch (IOException failed) {
			throw new UncheckedIOException(failed);
		}
	}
}
