package com.dwarfcraft.sim.lexicon;

import com.dwarfcraft.DwarfCraft;
import com.google.gson.JsonParseException;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import net.fabricmc.fabric.api.resource.v1.ResourceLoader;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.StrictJsonParser;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.Map;

/**
 * Loads {@code data/<ns>/dwarfcraft/lexicon/<concept>.json} into a {@link Lexicon}.
 *
 * <p>This is the only door into the lexicon (§S11.1). The shipped concepts under the
 * {@code dwarfcraft} namespace, a modder's hand-authored pack and a world-generated language pack
 * all arrive here as files in a datapack; there is no runtime construction path to add a concept,
 * and the loader cannot tell which pack a concept came from. Generated content therefore gets the
 * one parser, the one validation pass and the one set of error messages.
 *
 * <p>Directory is mod-namespaced ({@code dwarfcraft/lexicon}, not {@code lexicon}) so a datapack
 * can add DwarfCraft concepts under its own namespace without claiming a top-level datapack
 * directory name.
 */
public final class LexiconLoader extends SimpleJsonResourceReloadListener<LexiconEntry> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("lexicon");
	private static final FileToIdConverter FILES = FileToIdConverter.json("dwarfcraft/lexicon");

	/** The slot of §S10.13, and the word form a concept needs to be worth drawing into it. */
	private static final Identifier ADJECTIVE = DwarfCraft.id("adjective");

	/**
	 * Not world data — datapack content, the same lifetime and reload semantics as vanilla recipes,
	 * so it hangs off the listener rather than off {@code ServerLevel}. The field is written on the
	 * reload thread and read by simulation on the main thread; the reference swap is atomic and the
	 * {@link Lexicon} it points at is immutable.
	 */
	private volatile Lexicon lexicon;

	LexiconLoader() {
		super(LexiconEntry.CODEC, FILES);
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static LexiconLoader register() {
		LexiconLoader loader = new LexiconLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The concepts from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. Returning an empty lexicon here
	 *         would turn a lifecycle bug into names silently composed from nothing.
	 */
	public Lexicon lexicon() {
		Lexicon loaded = lexicon;

		if (loaded == null) {
			throw new IllegalStateException("lexicon read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread and returns the
	 * result. Package-private: this exists so tests can drive a real {@link ResourceManager} —
	 * the shipped pack, a generated one, or both — through the exact prepare/apply pair the server
	 * runs, rather than re-parsing the files down a second path the mod does not use (§S11.1).
	 */
	Lexicon reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return lexicon();
	}

	/**
	 * Vanilla's scanner logs a file it could not parse and carries on without it. For a lexicon that
	 * is the worst available outcome: the concept vanishes from every index that would have offered
	 * it, composition draws from what is left, and the only symptom is a name that was never going
	 * to look wrong to anybody. So a rejected file fails the reload here instead.
	 *
	 * <p>This is not specific to any one validation rule — it is what makes every check on
	 * {@link LexiconEntry} a load failure rather than a log line.
	 */
	@Override
	protected Map<Identifier, LexiconEntry> prepare(ResourceManager resources,
			ProfilerFiller profiler) {
		Map<Identifier, LexiconEntry> parsed = super.prepare(resources, profiler);

		// listMatchingResources is the same topmost-per-id view the scanner iterated, so anything it
		// lists and the scanner did not keep was rejected. Sorted by file id, so a pack with several
		// broken concepts reports the same one first every run.
		FILES.listMatchingResources(resources).forEach((file, resource) -> {
			Identifier concept = FILES.fileToId(file);

			if (!parsed.containsKey(concept)) {
				throw new IllegalStateException(
						"lexicon concept " + concept + " was rejected at load: " + rejection(resource));
			}
		});

		requireAdjectivePool(parsed);
		return parsed;
	}

	/**
	 * <b>§S10.13 — the adjective pool cannot be empty, and that is a load failure.</b> DF's picker
	 * falls back to a random word id from the whole lexicon and a random part of speech, logs an
	 * error and carries on: the name it composes is structurally valid and semantically garbage, so
	 * the failure surfaces as slightly-wrong output rather than as a failure. That is not adopted.
	 *
	 * <p>The divergence is about where the condition can arise, not about which fallback is nicer.
	 * DF ships one canonical raws set in which an empty pool looks unreachable; this ships an
	 * extensible registry that a third party can cull a pool empty in, so the generating condition is
	 * absent there and present here.
	 *
	 * <p>Both halves are required of the same concept. A pack whose adjective-capable words never
	 * declare the slot has the pool the composer actually draws from empty, and the widening in
	 * {@code NameComposer} would then fill it with nouns — the same garbage by a different route.
	 */
	private static void requireAdjectivePool(Map<Identifier, LexiconEntry> parsed) {
		for (LexiconEntry entry : parsed.values()) {
			if (entry.hasUsage(ADJECTIVE) && entry.form(ADJECTIVE).isPresent()) {
				return;
			}
		}

		throw new IllegalStateException("no loaded concept is both usable in the " + ADJECTIVE
				+ " slot and has an " + ADJECTIVE + " form, so every descriptive name would draw that "
				+ "slot from words that render as nouns (§S10.13). A pack may narrow the pool; it may "
				+ "not empty it");
	}

	/**
	 * Why {@code resource} did not parse, by running it through the codec a second time. The scanner
	 * only logs its reason, and a reload that fails without saying what is wrong with which word is
	 * barely better than one that skips it. Re-reading costs nothing on a pack that loads.
	 */
	private static String rejection(Resource resource) {
		try (BufferedReader reader = resource.openAsReader()) {
			return LexiconEntry.CODEC.parse(JsonOps.INSTANCE, StrictJsonParser.parse(reader))
					.error()
					.map(DataResult.Error::message)
					.orElse("it parsed on the second attempt, which means the pack changed underneath "
							+ "the reload");
		} catch (IllegalArgumentException | JsonParseException failure) {
			return String.valueOf(failure.getMessage());
		} catch (IOException failure) {
			return "unreadable (" + failure + ")";
		}
	}

	@Override
	protected void apply(Map<Identifier, LexiconEntry> entries, ResourceManager resources,
			ProfilerFiller profiler) {
		lexicon = Lexicon.of(entries);
		DwarfCraft.LOGGER.info("Loaded {} lexicon concepts in {} symbol groups",
				lexicon.size(), lexicon.symbolGroups().size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}
}
