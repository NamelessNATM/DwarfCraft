package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * {@link Relations} held in memory: what a region's pass writes into, and what the commit stage
 * reads out of.
 *
 * <p>Keyed by the unordered pair, so recording the same two people twice keeps the first record.
 * A later meeting does not restart a friendship, and a pass that runs the same year twice — a
 * region regenerated from its seed — produces the identical web rather than a doubled one.
 */
public final class RelationBook implements Relations {
	private final Map<Pair, Relationship> bonds = new LinkedHashMap<>();

	public RelationBook() {
	}

	public RelationBook(List<Relationship> existing) {
		for (Relationship relationship : existing) {
			bonds.putIfAbsent(Pair.of(relationship), relationship);
		}
	}

	@Override
	public void relate(FigureId one, FigureId other, Identifier kind, int year) {
		Relationship relationship = new Relationship(one, other, kind, year);
		bonds.putIfAbsent(Pair.of(relationship), relationship);
	}

	@Override
	public List<Relationship> all() {
		return List.copyOf(bonds.values());
	}

	@Override
	public List<Relationship> of(FigureId figure) {
		Objects.requireNonNull(figure, "figure");
		List<Relationship> theirs = new ArrayList<>();

		for (Relationship relationship : bonds.values()) {
			if (relationship.involves(figure)) {
				theirs.add(relationship);
			}
		}

		return List.copyOf(theirs);
	}

	public int size() {
		return bonds.size();
	}

	/** The unordered pair, which is the identity of a relationship. */
	private record Pair(FigureId first, FigureId second) {
		static Pair of(Relationship relationship) {
			return new Pair(relationship.first(), relationship.second());
		}
	}
}
