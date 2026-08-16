package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * {@link Relations} held in memory: what a region's pass writes into, and what the commit stage
 * reads out of on its way to {@link RelationLedgerData}.
 *
 * <p>Keyed by {@link Relationship.Bond}, so recording the same link twice keeps the first record.
 * A later meeting does not restart a friendship, and a pass that runs the same year twice — a
 * region regenerated from its seed — produces the identical web rather than a doubled one.
 *
 * <p>Scratch, and sized like it. {@link #of} is a scan: a region's pass holds thousands of links at
 * most and the alternative is an index that has to be kept correct for the length of a pass to save
 * a walk nothing does per year. The persisted tier, which holds a world's worth and is asked one
 * figure at a time, indexes instead.
 */
public final class RelationBook implements Relations {
	private final Map<Relationship.Bond, Relationship> links = new LinkedHashMap<>();

	public RelationBook() {
	}

	public RelationBook(List<Relationship> existing) {
		for (Relationship link : existing) {
			links.putIfAbsent(link.bond(), link);
		}
	}

	@Override
	public void relate(FigureId subject, LinkKind kind, FigureId object, int year) {
		Relationship link = new Relationship(subject, object, kind, year);
		links.putIfAbsent(link.bond(), link);
	}

	/**
	 * Rewrites the pair's spouse row in place, which for a {@link LinkKind#symmetric()} kind is a
	 * remove and a put: the two kinds are two keys, so one map entry cannot be edited into the other.
	 *
	 * <p>The rewritten row moves to the end of the insertion order, and that is not observable as
	 * anything but order — {@link #all()} feeds the commit, which is keyed (§S4.5), and the persisted
	 * tier sorts before it encodes. A pass regenerated from its seed converts the same rows in the
	 * same years, so the order it ends in is the same order too.
	 */
	@Override
	public boolean widow(FigureId one, FigureId other) {
		Relationship married = links.remove(new Relationship.Bond(one, other, LinkKind.SPOUSE));

		if (married == null) {
			return false;
		}

		Relationship widowed = married.widowed();

		// putIfAbsent for the reason every other write here uses it: if the pair somehow already
		// holds a deceased-spouse row, the earlier record is the true one and the spouse row still
		// had to go.
		links.putIfAbsent(widowed.bond(), widowed);
		return true;
	}

	@Override
	public List<Relationship> all() {
		return List.copyOf(links.values());
	}

	@Override
	public List<Relationship> of(FigureId figure) {
		Objects.requireNonNull(figure, "figure");
		List<Relationship> theirs = new ArrayList<>();

		for (Relationship link : links.values()) {
			if (link.involves(figure)) {
				theirs.add(link);
			}
		}

		return List.copyOf(theirs);
	}

	public int size() {
		return links.size();
	}
}
