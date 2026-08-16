package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Descent, read out of the links that are the whole record of it (§5.2).
 *
 * <p><b>There is no birth event and no parentage field.</b> A child holds a {@link LinkKind#MOTHER}
 * link and a {@link LinkKind#FATHER} link, and every question about descent — who someone's parents
 * are, whose children they are, what the fact reads as in prose — is answered from those two rows.
 * A second copy on the figure record could disagree with them, and the disagreement would surface
 * as a lineage that renders one way in a tooltip and another in the marriage gate.
 *
 * <p><b>The prose is rendered here and reaches no event machinery.</b> {@link #phrase} turns one
 * link into one of three sentences by reading its kind and which end is speaking; nothing about it
 * needs a narrator, a register or a knower, because there is no event to be told about. That is the
 * whole of §5.2: store the relationship, render the sentence.
 *
 * <p>Static because it holds nothing. Every method reads the {@link Relations} it is handed, which
 * is a region's scratch book during a pass and the world's ledger during play — the same read at
 * both tiers (§S7.4).
 */
public final class Descent {
	private Descent() {
	}

	/**
	 * Records that {@code child} was born to {@code mother} and {@code father} in {@code year}: two
	 * links, and nothing else anywhere. Idempotent, as every write into a link store is (§S3.5).
	 *
	 * @throws IllegalArgumentException if the two parents are the same figure, or if either is the
	 *     child — a lineage that loops is a defect in whoever allocated the ids, not a record
	 */
	public static void record(Relations links, FigureId child, FigureId mother, FigureId father,
			int year) {
		Objects.requireNonNull(links, "links");
		Objects.requireNonNull(child, "child");
		Objects.requireNonNull(mother, "mother");
		Objects.requireNonNull(father, "father");

		if (mother.equals(father)) {
			throw new IllegalArgumentException("figure " + mother.display() + " is its own co-parent");
		}

		links.relate(child, LinkKind.MOTHER, mother, year);
		links.relate(child, LinkKind.FATHER, father, year);
	}

	/** Their mother, if the world remembers one. */
	public static Optional<FigureId> mother(Relations links, FigureId figure) {
		return first(links, figure, LinkKind.MOTHER);
	}

	/** Their father, if the world remembers one. */
	public static Optional<FigureId> father(Relations links, FigureId figure) {
		return first(links, figure, LinkKind.FATHER);
	}

	/**
	 * Their parents, mother first, and however many of the two are recorded — descent is written a
	 * parent at a time, so half a lineage is a legible answer rather than a broken one.
	 */
	public static List<FigureId> parents(Relations links, FigureId figure) {
		List<FigureId> parents = new ArrayList<>(2);
		mother(links, figure).ifPresent(parents::add);
		father(links, figure).ifPresent(parents::add);
		return List.copyOf(parents);
	}

	/**
	 * Their children, found under their own id against the links those children stored
	 * ({@link Relationship#kindSeenBy}). No second record exists to read and none is needed.
	 */
	public static List<FigureId> children(Relations links, FigureId figure) {
		List<FigureId> children = new ArrayList<>();

		for (Relationship link : links.of(figure)) {
			if (link.kindSeenBy(figure) == LinkKind.CHILD) {
				children.add(link.other(figure));
			}
		}

		return List.copyOf(children);
	}

	/**
	 * The parents each child names, out of a flat list of links — a region's whole web, as it travels
	 * to the commit stage. Everything that is not a parent link is ignored: friendships and marriages
	 * are in the same list and say nothing about descent.
	 *
	 * <p>One walk, so that a caller closing a lineage over thousands of drafts probes a map rather
	 * than rescanning the web per person.
	 */
	public static Map<FigureId, List<FigureId>> byChild(List<Relationship> links) {
		Objects.requireNonNull(links, "links");
		Map<FigureId, List<FigureId>> parents = new HashMap<>();

		for (Relationship link : links) {
			if (link.kind().parental()) {
				parents.computeIfAbsent(link.from(), child -> new ArrayList<>()).add(link.to());
			}
		}

		return parents;
	}

	/**
	 * What {@code link} reads as from {@code speaker}'s end — the three sentences of §5.2, rendered
	 * from the link type alone: a mother <em>gave birth to</em>, a father <em>sired</em>, and from
	 * the child's end either parent is who they <em>were born to</em>.
	 *
	 * <p>The phrase without the names, because who the names belong to is the caller's sentence to
	 * build and a figure id resolves to a name in a way this has no business knowing about.
	 *
	 * @throws IllegalArgumentException if the link is not a claim about descent, or if
	 *     {@code speaker} is not party to it
	 */
	public static String phrase(Relationship link, FigureId speaker) {
		Objects.requireNonNull(link, "link");
		Objects.requireNonNull(speaker, "speaker");

		if (!link.kind().parental()) {
			throw new IllegalArgumentException(link + " is not descent: " + link.kind().getSerializedName()
					+ " has no birth to render (§5.2)");
		}

		if (link.kindSeenBy(speaker) == LinkKind.CHILD) {
			return switch (link.kind()) {
				case MOTHER -> "gave birth to";
				case FATHER -> "sired";
				default -> throw new IllegalStateException("unreachable: " + link.kind() + " is parental");
			};
		}

		return "was born to";
	}

	private static Optional<FigureId> first(Relations links, FigureId figure, LinkKind kind) {
		Objects.requireNonNull(links, "links");
		Objects.requireNonNull(figure, "figure");

		// The first, not the only: a figure with two mothers is a broken record, and a read is not
		// where that is found out. RelationLedger#only is the door that calls it a defect.
		for (Relationship link : links.of(figure)) {
			if (link.kindSeenBy(figure) == kind) {
				return Optional.of(link.other(figure));
			}
		}

		return Optional.empty();
	}
}
