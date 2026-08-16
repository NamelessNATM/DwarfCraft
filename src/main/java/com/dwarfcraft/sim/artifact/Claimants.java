package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Who claims an object, as three lists of bare ids and nothing else (Artifacts §3.1, §3.2).
 *
 * <h2>Why the claim type is not here</h2>
 *
 * <p>A record does not say <em>I am the heirloom of family X</em>. The claimant's own record says
 * <em>I claim this, as an heirloom</em>, and the artifact keeps that claimant's id in a list.
 * Answering "whose is this" is an outward walk: id in a list, resolve the claimant, read the type
 * off them. Storing the type on this side as well would be a second answer to a question that has
 * one, and it would go stale on the write that changed the claimant's mind and not this list.
 *
 * <p>Which list an id is in therefore says <b>what kind of thing claims it</b> and never what the
 * claim is for. That is also what makes three lists three rather than one list of tagged ids: the
 * kind decides which registry the outward walk goes to, so a reader that had to switch on a tag
 * would be re-deriving what the field it read the tag out of already knew.
 *
 * <h2>The absence of a pointer is unbuildable, not forbidden</h2>
 *
 * <p>These are id types. There is no field here that could hold a civilization, a family or a
 * figure, so a caller cannot store one by mistake and no rule has to say they must not — the
 * alternative, a comment on a field typed wide enough to hold the object, is a convention that
 * survives exactly as long as the next person who reads it. A source scan pins the imports so that
 * the property stays structural as this file grows.
 *
 * <p><b>An unresolvable id is not a broken record</b> (Artifacts §3.2, §3.3). Regions found lazily
 * and independently; sites realise and unrealise; figures are culled and tombstoned. A claimant that
 * does not currently resolve is a claimant not currently loaded, or dead, and both render through
 * tombstones. Nothing here is repaired, refcounted or swept, and a region may drop and rebuild the
 * claimant side without any of these lists meaning anything different.
 *
 * <h2>Families</h2>
 *
 * <p>A family is keyed by its head, so {@link #families} holds figure ids like {@link #figures}
 * does, and the two are told apart by which list they are in. Minting a {@code FamilyId} instead
 * would be inventing the half of the races rework that decides what a family <em>is</em>
 * (Artifacts §4.4). Until races land the list ships empty, because every claim is a treasure until
 * there is something for an heirloom to pass down.
 *
 * <h2>Set semantics</h2>
 *
 * <p>Sorted and deduplicated on construction: claiming a thing twice is claiming it, and an
 * unchanged set of claimants encodes to identical bytes however it was assembled. The dedup runs on
 * read as well, for the reason quality is re-clamped there (Artifacts §11.1) — our saves are
 * long-lived and hand-editable, and a duplicated id in a file is not a state anything in the code
 * can produce.
 */
public record Claimants(List<CivId> civilizations, List<FigureId> families, List<FigureId> figures) {
	/**
	 * Each list defaults away, so an unclaimed object costs an empty compound rather than three
	 * empty lists — and most objects are unclaimed for most of their existence.
	 */
	public static final Codec<Claimants> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.CIV.listOf().optionalFieldOf("civilizations", List.of())
					.forGetter(Claimants::civilizations),
			SimIdCodecs.FIGURE.listOf().optionalFieldOf("families", List.of())
					.forGetter(Claimants::families),
			SimIdCodecs.FIGURE.listOf().optionalFieldOf("figures", List.of())
					.forGetter(Claimants::figures))
			.apply(instance, Claimants::new));

	/** Shared, because there is nothing to distinguish two of these. */
	private static final Claimants NONE = new Claimants(List.of(), List.of(), List.of());

	public Claimants {
		civilizations = canonical(civilizations, "civilizations");
		families = canonical(families, "families");
		figures = canonical(figures, "figures");
	}

	/**
	 * Claimed by nobody. The state every object is minted in and the state most of them stay in:
	 * naming an object is an event, and being wanted by somebody is a different one.
	 */
	public static Claimants none() {
		return NONE;
	}

	/** Also claimed by {@code civilization} — regalia, or a relic it has sanctified. */
	public Claimants withCivilization(CivId civilization) {
		Objects.requireNonNull(civilization, "civilization");
		return new Claimants(added(civilizations, civilization), families, figures);
	}

	/**
	 * Also claimed by the family {@code head} heads. The id is the head's rather than the family's
	 * because a family is what its head is at the time (Artifacts §4.4).
	 */
	public Claimants withFamily(FigureId head) {
		Objects.requireNonNull(head, "head");
		return new Claimants(civilizations, added(families, head), figures);
	}

	/** Also claimed by {@code figure}, personally: mine, because I want it. */
	public Claimants withFigure(FigureId figure) {
		Objects.requireNonNull(figure, "figure");
		return new Claimants(civilizations, families, added(figures, figure));
	}

	/**
	 * No longer claimed by {@code civilization}.
	 *
	 * <p>Removal from a mirror is not a deletion: what a claim was and when it ended is on the
	 * claimant's side, and this list is only ever the set of people who want the thing now (Artifacts
	 * §3.2). Dropping an id nobody filed is a no-op, because the answer afterwards is the same either
	 * way.
	 */
	public Claimants withoutCivilization(CivId civilization) {
		Objects.requireNonNull(civilization, "civilization");
		return new Claimants(removed(civilizations, civilization), families, figures);
	}

	/** No longer claimed by the family {@code head} heads. */
	public Claimants withoutFamily(FigureId head) {
		Objects.requireNonNull(head, "head");
		return new Claimants(civilizations, removed(families, head), figures);
	}

	/** No longer claimed by {@code figure}. */
	public Claimants withoutFigure(FigureId figure) {
		Objects.requireNonNull(figure, "figure");
		return new Claimants(civilizations, families, removed(figures, figure));
	}

	/** Whether anything at all wants this object. Never a statement about whether they still exist. */
	public boolean any() {
		return !civilizations.isEmpty() || !families.isEmpty() || !figures.isEmpty();
	}

	/** How many claims are filed, across all three kinds. Unresolvable ids are counted like any other. */
	public int size() {
		return civilizations.size() + families.size() + figures.size();
	}

	@Override
	public String toString() {
		if (!any()) {
			return "unclaimed";
		}

		return "claimed by " + civilizations.size() + " civs, " + families.size() + " families, "
				+ figures.size() + " figures";
	}

	private static <T extends SimId> List<T> added(List<T> ids, T id) {
		if (ids.contains(id)) {
			return ids;
		}

		List<T> extended = new ArrayList<>(ids);
		extended.add(id);
		return List.copyOf(extended);
	}

	private static <T extends SimId> List<T> removed(List<T> ids, T id) {
		if (!ids.contains(id)) {
			return ids;
		}

		List<T> remaining = new ArrayList<>(ids);
		remaining.remove(id);
		return List.copyOf(remaining);
	}

	/** Sorted by uuid and deduplicated: a set, stored as a list because a codec writes lists. */
	private static <T extends SimId> List<T> canonical(List<T> ids, String field) {
		Objects.requireNonNull(ids, field);

		List<T> canonical = new ArrayList<>(ids.size());

		for (T id : ids) {
			Objects.requireNonNull(id, field);

			if (!canonical.contains(id)) {
				canonical.add(id);
			}
		}

		canonical.sort(Comparator.comparing(SimId::uuid));
		return List.copyOf(canonical);
	}
}
