package com.dwarfcraft.sim.language.gen;

import com.dwarfcraft.sim.language.Language;
import com.dwarfcraft.sim.random.RandomScope;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.DetectedVersion;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.RandomSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Mints a world's generated languages and writes them out as a datapack.
 *
 * <h2>Why this emits files rather than objects</h2>
 * §S11.1: generated content enters the authored door. Everything here stops at a JSON file in
 * {@code <world>/datapacks/dwarfcraft_generated}; the language that comes back is whatever
 * {@code LanguageLoader} parsed out of that file, down the same path a hand-written pack takes.
 * The cost is serialising text that is immediately parsed. What it buys: one parser, one validation
 * pass, content indistinguishable downstream, and a player who can open the file, read their world's
 * divine tongue, and edit it.
 *
 * <p>There is deliberately no method here that hands a caller a {@link Language}. The record is
 * built only to be encoded through its own codec — which also guarantees the emitted file is
 * exactly what the loader expects, rather than a hand-assembled JSON shape that can drift from it.
 *
 * <h2>Determinism</h2>
 * A language is a pure function of {@code (worldSeed, key, concepts)}. Each word draws from its own
 * {@link RandomScope}, so adding a concept to the lexicon does not re-roll the words already minted
 * — and in any case a minted language is written once and thereafter read from disk, so the file is
 * the record, not the algorithm.
 */
public final class LanguageMint {
	/** The world-level datapack generated content is written into. */
	public static final String PACK_DIRECTORY = "dwarfcraft_generated";

	private static final String SCOPE_ROOT = "language_mint";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Collisions are redrawn; the extra syllable after this many tries breaks a stubborn tie. */
	private static final int COLLISION_RETRIES = 32;

	private LanguageMint() {
	}

	/**
	 * Writes one language resource per generator key into {@code packRoot}, and returns the keys it
	 * minted.
	 *
	 * <p>Minting happens once per world (§S11.2): if {@code packRoot} already exists this returns
	 * empty and touches nothing, so a second start — or a player's edits to the emitted files —
	 * survives. The pack is assembled in a sibling directory and moved into place, so a crash
	 * mid-write cannot leave a half-written pack that later looks minted.
	 */
	public static List<Identifier> mint(Path packRoot, long worldSeed, LanguageGenerators generators,
			List<Identifier> concepts) {
		if (Files.exists(packRoot) || generators.keys().isEmpty() || concepts.isEmpty()) {
			return List.of();
		}

		Path staging = packRoot.resolveSibling(packRoot.getFileName() + ".minting");
		List<Identifier> minted = new ArrayList<>(generators.keys().size());

		try {
			deleteRecursively(staging);
			Files.createDirectories(staging);
			Files.writeString(staging.resolve("pack.mcmeta"), GSON.toJson(packMetadata()));

			for (Identifier key : generators.keys()) {
				Phonology phonology = generators.get(key).orElseThrow();
				Path file = staging.resolve("data").resolve(key.getNamespace())
						.resolve("dwarfcraft").resolve("language").resolve(key.getPath() + ".json");

				Files.createDirectories(file.getParent());
				Files.writeString(file, GSON.toJson(emit(key, phonology, worldSeed, concepts)));
				minted.add(key);
			}

			Files.move(staging, packRoot, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			throw new UncheckedIOException("failed to mint generated languages into " + packRoot, e);
		}

		return List.copyOf(minted);
	}

	/**
	 * The language resource for {@code key} as JSON — the same text the file gets. Public so a test
	 * or a debug command can inspect what a seed produces without writing a world; the only way to
	 * turn it into a usable language is still to load it.
	 */
	public static JsonElement emit(Identifier key, Phonology phonology, long worldSeed,
			List<Identifier> concepts) {
		List<Identifier> ordered = concepts.stream().sorted().toList();

		try (RandomScope root = RandomScope.root(worldSeed, SCOPE_ROOT);
				RandomScope namespace = root.push(key.getNamespace());
				RandomScope language = namespace.push(flatten(key.getPath()))) {

			Inventory inventory = sampleInventory(phonology, language.random());
			Map<Identifier, String> cipher = new TreeMap<>();
			Set<String> taken = new HashSet<>();

			for (Identifier concept : ordered) {
				try (RandomScope word = language.push(flatten(concept.toString()))) {
					cipher.put(concept, synthesise(word.random(), inventory, taken));
				}
			}

			return Language.CODEC.encodeStart(JsonOps.INSTANCE, Language.generated(cipher)).getOrThrow();
		}
	}

	/** The phonemes and shapes this one language keeps out of its key's pools. */
	private record Inventory(List<String> onsets, List<String> nuclei, List<String> codas,
			List<String> patterns, Phonology.SampleRange syllables) {
	}

	private static Inventory sampleInventory(Phonology phonology, RandomSource random) {
		return new Inventory(
				phonology.onsets().sample(random),
				phonology.nuclei().sample(random),
				phonology.codas().sample(random),
				phonology.patterns().sample(random),
				phonology.syllables());
	}

	/**
	 * A word no other concept in this language already has. Two meanings sharing one word is legal
	 * in a cipher and unreadable in play — a name would translate back to the wrong thing — so a
	 * collision redraws, and a stubborn one grows a syllable rather than giving up.
	 */
	private static String synthesise(RandomSource random, Inventory inventory, Set<String> taken) {
		for (int attempt = 0; attempt < COLLISION_RETRIES; attempt++) {
			String word = word(random, inventory, attempt / 8);

			if (taken.add(word)) {
				return word;
			}
		}

		throw new IllegalStateException("could not find an unused word after " + COLLISION_RETRIES
				+ " draws; the generator key's pools are too small for the lexicon");
	}

	private static String word(RandomSource random, Inventory inventory, int extraSyllables) {
		StringBuilder word = new StringBuilder();
		int syllables = inventory.syllables().roll(random) + extraSyllables;

		for (int i = 0; i < syllables; i++) {
			String pattern = pick(random, inventory.patterns());
			boolean afterNucleus = false;

			for (int c = 0; c < pattern.length(); c++) {
				if (pattern.charAt(c) == 'V') {
					word.append(pick(random, inventory.nuclei()));
					afterNucleus = true;
				} else {
					word.append(pick(random, afterNucleus ? inventory.codas() : inventory.onsets()));
				}
			}
		}

		return word.toString();
	}

	private static String pick(RandomSource random, List<String> options) {
		return options.get(random.nextInt(options.size()));
	}

	/**
	 * The pack's {@code pack.mcmeta}. The version fields come out of vanilla's own pack-format codec
	 * rather than a number copied from a wiki, so the emitted pack declares exactly what this build
	 * reads. The description is written as a plain string — the full component codec drags the
	 * registries in behind it, and a pack description has never needed more than text.
	 */
	private static JsonObject packMetadata() {
		// DetectedVersion rather than SharedConstants#getCurrentVersion: the version this build reads
		// is knowable from the jar alone, and reading it that way keeps minting testable without
		// standing up a bootstrapped game.
		PackFormat format = DetectedVersion.BUILT_IN.packVersion(PackType.SERVER_DATA);
		JsonObject pack = PackFormat.packCodec(PackType.SERVER_DATA)
				.codec()
				.encodeStart(JsonOps.INSTANCE, new InclusiveRange<>(format))
				.getOrThrow()
				.getAsJsonObject();

		pack.addProperty("description", "DwarfCraft world-generated content");

		JsonObject mcmeta = new JsonObject();
		mcmeta.add("pack", pack);
		return mcmeta;
	}

	/** Random scope tags cannot contain the path separator; flattening keeps the tag unambiguous. */
	private static String flatten(String tag) {
		return tag.replace('/', ':');
	}

	private static void deleteRecursively(Path root) throws IOException {
		if (!Files.exists(root)) {
			return;
		}

		try (var paths = Files.walk(root)) {
			for (Path path : paths.sorted((a, b) -> b.getNameCount() - a.getNameCount()).toList()) {
				Files.deleteIfExists(path);
			}
		}
	}
}
