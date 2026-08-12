package com.dwarfcraft.sim.recall;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded event shape. Immutable; a reload builds a new one rather than mutating this.
 *
 * <p><b>Empty is legal here, unlike {@code ContentForms} and {@code KnowledgeFlags}.</b> Those two
 * fail on an empty table because an empty one is a system that silently stops working — scribes who
 * write nothing, books that teach nothing. A world with no event shapes still narrates: every
 * account binds no slots, and a bank's slot-free lines are exactly what a teller who can name nobody
 * draws (§2.3). That is a thinner world, not a broken one, and it is the same widening a type with
 * no bank at all already takes.
 *
 * <p>Ids are sorted for the reason every other table here sorts them: a hash-ordered walk would
 * report the same pack differently on a different JVM.
 */
public final class EventShapes {
	/** The table a pack ships no event types in. Every account made against it binds nothing. */
	public static final EventShapes NONE = new EventShapes(Map.of());

	private final Map<Identifier, EventShape> shapes;
	private final List<Identifier> ids;

	private EventShapes(Map<Identifier, EventShape> shapes) {
		this.shapes = Map.copyOf(shapes);

		List<Identifier> sorted = new ArrayList<>(this.shapes.keySet());
		sorted.sort(null);
		this.ids = List.copyOf(sorted);
	}

	public static EventShapes of(Map<Identifier, EventShape> shapes) {
		return new EventShapes(Objects.requireNonNull(shapes, "shapes"));
	}

	/**
	 * The shape of {@code type}, or empty. An event type nothing declares slots for is an event
	 * nobody can name a participant in — an account of it still carries its year and its type, and
	 * still reaches the type's sentence bank.
	 */
	public Optional<EventShape> shape(Identifier type) {
		return Optional.ofNullable(shapes.get(Objects.requireNonNull(type, "type")));
	}

	/** Every declared event type, sorted. */
	public List<Identifier> ids() {
		return ids;
	}

	public int size() {
		return shapes.size();
	}
}
