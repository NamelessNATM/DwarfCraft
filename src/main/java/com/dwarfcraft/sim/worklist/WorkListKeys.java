package com.dwarfcraft.sim.worklist;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Every named work-list the shipped systems know about, in one table (§A3).
 *
 * <p>One naming site, for the same reason {@code ClaimTypes} is one: a list declared somewhere else
 * is a list two systems can spell differently, and the failure — a consumer that never sees the
 * members a producer is filling in — reads as a quiet gap in history rather than as an error.
 *
 * <p><b>A declared list is not a built list.</b> Nothing here produces or consumes anything;
 * {@link WorkListRegistry} holds who does. Declaring the name is what makes adding the system behind
 * it additive: the first per-civ stage registers a producer and a consumer and touches nothing that
 * already runs.
 *
 * <p>{@link #RELIGION} is typed on {@link SimId} because this build has no religion record to name —
 * its stage is one of §A4.1's declared-empty slots. That is the widest true statement available
 * today, not a placeholder, and {@link #CIV} is the proof that it costs nothing: when civilizations
 * arrived (§A8) its type became {@link CivId} in one line, and the compiler could check that because
 * until then nothing had used it.
 */
public final class WorkListKeys {
	/** Populated by {@link #register} during class init and never written to afterwards. */
	private static final Map<Identifier, WorkListKey<?>> BY_ID = new LinkedHashMap<>();

	/** Civilizations standing in the year being run (§A8). Consumed by the per-civ step and validation. */
	public static final WorkListKey<CivId> CIV = register("civ", CivId.class);

	/** Sites in scope. Consumed by the per-site step and by validation. */
	public static final WorkListKey<SiteId> SITE = register("site", SiteId.class);

	/** Religions in scope. Consumed by the per-religion step. */
	public static final WorkListKey<SimId> RELIGION = register("religion", SimId.class);

	/** Beast actors — the figures the actor step steps as monsters (§A3). */
	public static final WorkListKey<FigureId> BEAST = register("beast", FigureId.class);

	/** Civilized actors. A figure leaves this list by becoming something else, never by removal. */
	public static final WorkListKey<FigureId> CIV_ACTOR = register("civ_actor", FigureId.class);

	/** Plotters. A figure is on it because something made them one, not because of who they are. */
	public static final WorkListKey<FigureId> PLOTTER = register("plotter", FigureId.class);

	/**
	 * Who could write something this year: the living, minus everyone already at the per-author cap
	 * (§2.4). Consumed by the composition step.
	 *
	 * <p><b>The cap lives in this list's membership, which is the point of it being a list.</b>
	 * Production of works is bounded rather than filtered afterwards (§2.4) — these records have no
	 * prune path, so a work that should not exist must never be composed rather than be composed and
	 * dropped. Rebuilding membership every year (§A3) is what makes that expressible: an author
	 * leaves by reaching their third work, the same way a figure leaves {@code civ_actor} by
	 * becoming something else.
	 */
	public static final WorkListKey<FigureId> SCRIBE = register("scribe", FigureId.class);

	private WorkListKeys() {
	}

	/** Every declared list, in declaration order. */
	public static Map<Identifier, WorkListKey<?>> all() {
		return Map.copyOf(BY_ID);
	}

	/** The list named {@code id}, or an absence. For commands and error messages, not for stages. */
	public static Optional<WorkListKey<?>> byId(Identifier id) {
		return Optional.ofNullable(BY_ID.get(id));
	}

	private static <T> WorkListKey<T> register(String path, Class<T> member) {
		WorkListKey<T> key = new WorkListKey<>(DwarfCraft.id(path), member);

		if (BY_ID.putIfAbsent(key.id(), key) != null) {
			throw new IllegalStateException("work-list " + key.id() + " is declared twice");
		}

		return key;
	}
}
