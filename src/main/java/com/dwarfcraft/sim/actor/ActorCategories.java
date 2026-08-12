package com.dwarfcraft.sim.actor;

import com.dwarfcraft.DwarfCraft;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every actor category this build knows, in one table.
 *
 * <p>One naming site, and the ids are persisted: a category is written into the roster on disk, so
 * a name declared in two places is a save that decodes into a standing nothing recognises. The
 * shipped three mirror the three actor work-lists (§A3) because that mapping is the point of the
 * roster — the category a figure holds is the list they turn up on next rebuild.
 */
public final class ActorCategories {
	/** Populated by {@link #register} during class init and never written to afterwards. */
	private static final Map<Identifier, ActorCategory> BY_ID = new LinkedHashMap<>();

	/** A monster in the historical sense: something the world tells stories about killing. */
	public static final ActorCategory BEAST = register("beast");

	/** Someone acting inside the civilized world — the ordinary standing for a figure who acts. */
	public static final ActorCategory CIV_ACTOR = register("civ_actor");

	/** Someone acting against it. A figure is one because something made them one, not by type. */
	public static final ActorCategory PLOTTER = register("plotter");

	/**
	 * A category by name. An unknown id fails the decode rather than defaulting: a standing whose
	 * category this build cannot name would silently drop that figure off every actor list, and a
	 * world that quietly loses its monsters looks like a world that never had any.
	 */
	public static final Codec<ActorCategory> CODEC = Identifier.CODEC
			.comapFlatMap(ActorCategories::byId, ActorCategory::id);

	private ActorCategories() {
	}

	/** Every declared category, in declaration order. */
	public static Map<Identifier, ActorCategory> all() {
		return Map.copyOf(BY_ID);
	}

	private static DataResult<ActorCategory> byId(Identifier id) {
		ActorCategory category = BY_ID.get(id);

		return category != null
				? DataResult.success(category)
				: DataResult.error(() -> "unknown actor category " + id
						+ "; this build knows " + BY_ID.keySet());
	}

	private static ActorCategory register(String path) {
		ActorCategory category = new ActorCategory(DwarfCraft.id(path));

		if (BY_ID.putIfAbsent(category.id(), category) != null) {
			throw new IllegalStateException("actor category " + category.id() + " is declared twice");
		}

		return category;
	}
}
