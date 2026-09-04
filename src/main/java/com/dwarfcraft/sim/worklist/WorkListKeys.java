package com.dwarfcraft.sim.worklist;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.marriage.Suitor;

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

	/**
	 * Site governments in scope (§S3.5). Consumed by the per-site-government step.
	 *
	 * <p><b>Its own list rather than a second reading of {@link #SITE}.</b> A government is an entity
	 * that declares offices and a site is a place; the succession pass is over the first and never
	 * over the second, and one list carrying both would make "which of these has a roster" a question
	 * every consumer had to answer for itself.
	 */
	public static final WorkListKey<GovernmentId> GOVERNMENT =
			register("government", GovernmentId.class);

	/** Religions in scope. Consumed by the per-religion step. */
	public static final WorkListKey<SimId> RELIGION = register("religion", SimId.class);

	/** Beast actors — the figures the actor step steps as monsters (§A3). */
	public static final WorkListKey<FigureId> BEAST = register("beast", FigureId.class);

	/** Civilized actors. A figure leaves this list by becoming something else, never by removal. */
	public static final WorkListKey<FigureId> CIV_ACTOR = register("civ_actor", FigureId.class);

	/** Plotters. A figure is on it because something made them one, not because of who they are. */
	public static final WorkListKey<FigureId> PLOTTER = register("plotter", FigureId.class);

	/**
	 * Who could write something this year: the living (§2.4). Consumed by the composition step.
	 *
	 * <p><b>Eligibility lives in this list's membership, which is the point of it being a list.</b>
	 * Production of works is bounded rather than filtered afterwards (§2.4) — these records have no
	 * prune path, so a work that should not exist must never be composed rather than be composed and
	 * dropped. What the membership rule does not contain is a count of anyone's works: the cap this
	 * list once applied bounded carried inventory rather than authorship and is deleted, and the
	 * gate that belongs here is §2.9's profession-and-knowledge test, which has no producer yet.
	 *
	 * <p><b>Office is not part of the membership rule (T4.1e).</b> The world tier's people are its
	 * civilizations' rulers, so this list names kings; §2.4 bounds authorship by profession and
	 * knowledge and never by rank, so they belong on it. See {@link ScribeListProducer}, where the
	 * decision and the one thing it costs are written down.
	 */
	public static final WorkListKey<FigureId> SCRIBE = register("scribe", FigureId.class);

	/**
	 * Who could be matched this year: the living residents of a site in scope who hold no spouse
	 * (§3.1). Consumed by the proposal step.
	 *
	 * <p><b>The only list whose member is not a bare id, and the reason is that it is one pool per
	 * settlement.</b> The proposal draws both candidates out of the proposing site's own people
	 * (§3.1a); a {@link Suitor} carries the settlement, so one list groups into as many pools as
	 * there are sites. It is also what keeps the beasts out structurally rather than by a category
	 * check: they live nowhere, so they are on no site's roll (§A6.5).
	 */
	public static final WorkListKey<Suitor> SINGLE = register("single", Suitor.class);

	/**
	 * Who lives where this year: everyone alive resident at a site in scope (§4.2). Consumed by the
	 * site sweep.
	 *
	 * <p><b>One list for two questions, which is why its members are residents and not mothers.</b>
	 * The sweep closes a per-site quota against how many people a settlement already tracks (§4.1)
	 * and draws its candidates out of the same settlement — the pool is a subset of the headcount,
	 * so a list of pre-enrolled candidates would leave the quota nothing to count and a second walk
	 * to count it with.
	 *
	 * <p>Carries a {@link Resident} for the reason {@link #SINGLE} carries a {@link Suitor}: the
	 * home site groups one list into as many pools as there are settlements, and the beasts are
	 * absent structurally because they live nowhere (§A6.5).
	 */
	public static final WorkListKey<Resident> RESIDENT = register("resident", Resident.class);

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
