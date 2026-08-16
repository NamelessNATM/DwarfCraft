package com.dwarfcraft.sim.legends;

import com.dwarfcraft.sim.ethics.Cultures;
import com.dwarfcraft.sim.ethics.EthicLayer;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.work.WrittenContent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What a stretch of simulated history actually produced, read back out of it.
 *
 * <p><b>This is the answer to "did the pass do anything".</b> A machine that runs three hundred
 * years and writes nothing is indistinguishable, from inside, from one that runs three hundred
 * years and writes plenty — every stage returns void and every year closes the same way. So the
 * question is asked from outside, against the state the stages wrote into: books somebody wanted
 * enough to copy, people who knew each other, cultures that ended up believing something their
 * civilization does not.
 *
 * <p>It is also the legibility surface (CLAUDE.md): every one of these is a simulated fact a player
 * can be affected by, so every one of them has to be inspectable rather than inferred from
 * behaviour.
 *
 * <p><b>A read model, not a store.</b> Nothing persists this and nothing simulates against it — it
 * is assembled from the books on demand, so it cannot drift from what actually happened and cannot
 * become a thing systems consult instead of the record.
 */
public record Legends(List<FamousWork> works, List<Author> authors, List<Bond> bonds,
		List<DriftedCulture> cultures) {
	public Legends {
		works = List.copyOf(works);
		authors = List.copyOf(authors);
		bonds = List.copyOf(bonds);
		cultures = List.copyOf(cultures);
	}

	/**
	 * Reads the legends out of one pass's state.
	 *
	 * <p>{@code copies > 1} is the bar for a work, because one copy is what writing it implies
	 * (§2.1): a manuscript nobody ever copied is a thing that happened, not a thing anybody
	 * remembers. Fame here is entirely "somebody wanted this again", asked of the copy events rather
	 * than read off a stored count.
	 */
	public static Legends of(Library library, Relations relations, Cultures cultures,
			Iterable<CivId> civilizations) {
		List<FamousWork> famous = new ArrayList<>();

		for (WrittenContent work : library.works()) {
			int copies = library.copies(work.id());

			if (copies > 1) {
				famous.add(new FamousWork(work.id(), work.title(), work.author(), copies));
			}
		}

		// Who wrote, and how much. Counted off the composition events rather than off the works,
		// because an anonymous work has no author to attribute and a work is not the same fact as
		// the act of writing it (§2.4).
		Map<FigureId, Integer> written = new LinkedHashMap<>();

		for (Library.CompositionEvent composition : library.compositions()) {
			written.merge(composition.author(), 1, Integer::sum);
		}

		List<Author> authors = new ArrayList<>(written.size());

		for (Map.Entry<FigureId, Integer> entry : written.entrySet()) {
			authors.add(new Author(entry.getKey(), entry.getValue()));
		}

		List<Bond> bonds = new ArrayList<>();
		Set<FigureId> known = new HashSet<>();

		for (Relationship relationship : relations.all()) {
			bonds.add(new Bond(relationship.from(), relationship.to(), relationship.kind(),
					relationship.since()));
			known.add(relationship.from());
			known.add(relationship.to());
		}

		List<DriftedCulture> drifted = new ArrayList<>();

		for (CivId civ : civilizations) {
			EthicLayer layer = cultures.layer(civ);

			if (!layer.isEmpty()) {
				drifted.add(new DriftedCulture(civ, layer, cultures.shifts(civ).size()));
			}
		}

		return new Legends(famous, authors, bonds, drifted);
	}

	/** Whether the pass produced any history worth the name. */
	public boolean isEmpty() {
		return works.isEmpty() && authors.isEmpty() && bonds.isEmpty() && cultures.isEmpty();
	}

	/** Everyone who knows somebody. */
	public Set<FigureId> figuresWithRelationships() {
		Set<FigureId> known = new HashSet<>();

		for (Bond bond : bonds) {
			known.add(bond.first());
			known.add(bond.second());
		}

		return Set.copyOf(known);
	}

	@Override
	public String toString() {
		return "Legends[" + works.size() + " copied works, " + authors.size() + " authors, "
				+ bonds.size() + " bonds, " + cultures.size() + " drifted cultures]";
	}

	/**
	 * A work somebody wanted a second copy of. The title is the tuple that made it rather than text
	 * (§2.2) and is rendered where it is displayed, not here; it is absent for a work nothing titled.
	 */
	public record FamousWork(WorkId id, java.util.Optional<TitleTuple> title,
			java.util.Optional<FigureId> author, int copies) {
		public FamousWork {
			Objects.requireNonNull(id, "id");
			Objects.requireNonNull(title, "title");
			Objects.requireNonNull(author, "author");
		}
	}

	/**
	 * Somebody who wrote something, and how many works they left (§2.4).
	 *
	 * <p>Capped at three by construction — an author at their third work is off the {@code scribe}
	 * list and is never offered a fourth — so this count is bounded by the rule rather than by
	 * anything here having trimmed it.
	 */
	public record Author(FigureId figure, int works) {
		public Author {
			Objects.requireNonNull(figure, "figure");

			if (works < 1) {
				throw new IllegalArgumentException(figure.display() + " is on the authors list with "
						+ works + " works; the list is people who wrote something");
			}
		}
	}

	/** Two people who know each other, and since when. */
	public record Bond(FigureId first, FigureId second, LinkKind kind, int since) {
	}

	/** A culture holding at least one stance its civilization's baseline does not (§E3). */
	public record DriftedCulture(CivId civ, EthicLayer layer, int shifts) {
		public DriftedCulture {
			Objects.requireNonNull(civ, "civ");
			Objects.requireNonNull(layer, "layer");
		}
	}
}
