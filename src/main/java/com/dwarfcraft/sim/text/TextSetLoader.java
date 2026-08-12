package com.dwarfcraft.sim.text;

import com.dwarfcraft.DwarfCraft;

import net.fabricmc.fabric.api.resource.v1.ResourceLoader;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.HashMap;
import java.util.Map;

/**
 * Loads {@code data/<ns>/dwarfcraft/text/<name>.txt} into {@link TextSets}.
 *
 * <p>Generic on purpose. The loader knows about files, token names and lines, and nothing else —
 * not books, not titles, not what a {@code [TOKEN]} means. Adding a set is a file; the only code
 * that ever names one is the system that wants its phrasing (§2.2).
 *
 * <p>Plain text rather than JSON because these files are edited by writers, and one line per entry
 * is the format that stays diffable and quotable when a pack overrides a shipped set wholesale.
 *
 * <p>Topmost pack wins per name, not a merge across the stack: a pack that rewrites
 * {@code book_art.txt} means to replace those lines, not to add to them.
 *
 * <p>Directory is mod-namespaced ({@code dwarfcraft/text}, not {@code text}) so a datapack can add
 * DwarfCraft sets under its own namespace without claiming a top-level datapack directory name.
 */
public final class TextSetLoader extends SimplePreparableReloadListener<Map<Identifier, Resource>> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("text");
	private static final FileToIdConverter FILES = new FileToIdConverter("dwarfcraft/text", ".txt");

	/**
	 * Datapack content, not world state, so it hangs off the listener rather than off
	 * {@code ServerLevel}. Written on the reload thread and read by simulation on the main thread;
	 * the reference swap is atomic and the {@link TextSets} it points at is safe to share.
	 */
	private volatile TextSets sets;

	TextSetLoader() {
	}

	/**
	 * Where a set of a given name lives on disk. For a loader that has to check whether some other
	 * pack ships a set it is being pointed at, against the same {@link ResourceManager} rather than
	 * against a table another listener may not have built yet.
	 *
	 * <p>A file layout, not a set: this class still knows nothing about who wants one and why.
	 */
	public static FileToIdConverter files() {
		return FILES;
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static TextSetLoader register() {
		TextSetLoader loader = new TextSetLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The sets from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. An empty table is a legal
	 *         loaded value — a pack may ship no sets — so returning one here would hide a
	 *         lifecycle bug as every set resolving absent.
	 */
	public TextSets sets() {
		TextSets loaded = sets;

		if (loaded == null) {
			throw new IllegalStateException("text sets read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs (§S11.1).
	 */
	TextSets reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return sets();
	}

	@Override
	protected Map<Identifier, Resource> prepare(ResourceManager resources, ProfilerFiller profiler) {
		// Directory listing only. Reading a set's bytes is what first resolve is for.
		Map<Identifier, Resource> byName = new HashMap<>();

		FILES.listMatchingResources(resources)
				.forEach((file, resource) -> byName.put(FILES.fileToId(file), resource));

		return byName;
	}

	@Override
	protected void apply(Map<Identifier, Resource> found, ResourceManager resources,
			ProfilerFiller profiler) {
		sets = TextSets.of(found);
		DwarfCraft.LOGGER.info("Found {} text sets", sets.size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}
}
