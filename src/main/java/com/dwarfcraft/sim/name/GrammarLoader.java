package com.dwarfcraft.sim.name;

import com.dwarfcraft.DwarfCraft;

import net.fabricmc.fabric.api.resource.v1.ResourceLoader;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Map;

/**
 * Loads {@code data/<ns>/dwarfcraft/part_of_speech/<tag>.json} into a {@link Grammar}.
 *
 * <p>Parts of speech are data, not an enum, so a language pack adds a tense or a case without
 * touching Java (§S10.3). Adding one is a file plus a lexicon form; no renderer changes.
 */
public final class GrammarLoader extends SimpleJsonResourceReloadListener<PartOfSpeech> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("part_of_speech");
	private static final FileToIdConverter FILES = FileToIdConverter.json("dwarfcraft/part_of_speech");

	/** Datapack content, swapped atomically on reload; the {@link Grammar} it points at is immutable. */
	private volatile Grammar grammar;

	GrammarLoader() {
		super(PartOfSpeech.CODEC, FILES);
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static GrammarLoader register() {
		GrammarLoader loader = new GrammarLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The grammar from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. {@link Grammar#EMPTY} is a legal
	 *         value, so returning it here would turn a lifecycle bug into every name rendering as a
	 *         run of standalone nouns.
	 */
	public Grammar grammar() {
		Grammar loaded = grammar;

		if (loaded == null) {
			throw new IllegalStateException("grammar read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs (§S11.1).
	 */
	Grammar reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return grammar();
	}

	@Override
	protected void apply(Map<Identifier, PartOfSpeech> loaded, ResourceManager resources,
			ProfilerFiller profiler) {
		grammar = Grammar.of(loaded);
		DwarfCraft.LOGGER.info("Loaded {} parts of speech", grammar.size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}
}
