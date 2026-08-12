package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.WarId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * World-scale state, written as spans and read by year (§A8).
 *
 * <p><b>Every query takes a year, and there is no query that does not.</b> That is the whole design
 * and it is enforced by the absence of the alternative: there is no {@code currentRuler()}, no
 * {@code isAtWar()}, no "now" overload anywhere on this type. A caller who wants the present passes
 * the present, so the present is not a second code path that can disagree with the past — it is the
 * same lookup with a different argument (§A8.2).
 *
 * <p>The pressure this removes is real. With a current-value field, a region catching up at year 40
 * asks who rules and is told who rules <em>now</em>, in year 300; every record it writes is then
 * consistent with a world that will not exist for two and a half centuries, and nothing fails. With
 * spans, the year-40 question is answerable and the year-300 question is the same method.
 *
 * <p><b>Immutable, and small.</b> It holds civilizations, reigns and wars — not people, not sites,
 * not events — so it is a structure the whole world can keep resident and a worker can be handed a
 * snapshot of without a lock (§S4.5). Every mutator returns a new history.
 *
 * <p>Overlapping reigns for one civilization are refused at construction rather than checked
 * annually: two rulers in one year is self-referential state of exactly the kind DF hard-fails on
 * (§A8.3), and catching it where the record is built names the write that did it.
 */
public record WorldHistory(List<Civilization> civilizations, List<Reign> reigns, List<War> wars) {
	public static final WorldHistory EMPTY = new WorldHistory(List.of(), List.of(), List.of());

	public static final Codec<WorldHistory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Civilization.CODEC.listOf().optionalFieldOf("civilizations", List.of())
					.forGetter(WorldHistory::civilizations),
			Reign.CODEC.listOf().optionalFieldOf("reigns", List.of()).forGetter(WorldHistory::reigns),
			War.CODEC.listOf().optionalFieldOf("wars", List.of()).forGetter(WorldHistory::wars))
			.apply(instance, WorldHistory::new));

	public WorldHistory {
		civilizations = List.copyOf(civilizations);
		reigns = List.copyOf(reigns);
		wars = List.copyOf(wars);
		rejectOverlappingReigns(reigns);
	}

	// ---- Queries. Every one of them takes the year it is asking about. ----

	/** Which civilizations stood in {@code year}. Ask with this year for now, with 40 for year 40. */
	public List<Civilization> civilizationsIn(int year) {
		List<Civilization> standing = new ArrayList<>();

		for (Civilization civilization : civilizations) {
			if (civilization.stoodIn(year)) {
				standing.add(civilization);
			}
		}

		return List.copyOf(standing);
	}

	/** Whether {@code civ} stood in {@code year}. */
	public boolean stoodIn(CivId civ, int year) {
		Objects.requireNonNull(civ, "civ");

		for (Civilization civilization : civilizations) {
			if (civilization.id().equals(civ)) {
				return civilization.stoodIn(year);
			}
		}

		return false;
	}

	/** Who ruled {@code civ} in {@code year}, or an absence — an interregnum is an ordinary answer. */
	public Optional<Reign> rulerOf(CivId civ, int year) {
		Objects.requireNonNull(civ, "civ");

		for (Reign reign : reigns) {
			if (reign.civ().equals(civ) && reign.ruledIn(year)) {
				return Optional.of(reign);
			}
		}

		return Optional.empty();
	}

	/** Which wars were running in {@code year}. */
	public List<War> warsIn(int year) {
		List<War> running = new ArrayList<>();

		for (War war : wars) {
			if (war.ranIn(year)) {
				running.add(war);
			}
		}

		return List.copyOf(running);
	}

	/** Whether these two civilizations were at war in {@code year}, in either direction. */
	public boolean atWar(CivId one, CivId other, int year) {
		Objects.requireNonNull(one, "one");
		Objects.requireNonNull(other, "other");

		for (War war : wars) {
			if (war.ranIn(year) && war.involves(one) && war.involves(other)) {
				return true;
			}
		}

		return false;
	}

	/** Every reign of {@code civ}, oldest first. The line of succession, not a point in time. */
	public List<Reign> lineOf(CivId civ) {
		Objects.requireNonNull(civ, "civ");
		List<Reign> line = new ArrayList<>();

		for (Reign reign : reigns) {
			if (reign.civ().equals(civ)) {
				line.add(reign);
			}
		}

		line.sort(Comparator.comparingInt(reign -> reign.span().from()));
		return List.copyOf(line);
	}

	// ---- Writes. Each returns a new history; nothing is edited in place. ----

	/** This history with {@code civilization} in it, replacing any record under the same id. */
	public WorldHistory with(Civilization civilization) {
		Objects.requireNonNull(civilization, "civilization");
		List<Civilization> merged = new ArrayList<>(civilizations.size() + 1);

		for (Civilization existing : civilizations) {
			if (!existing.id().equals(civilization.id())) {
				merged.add(existing);
			}
		}

		merged.add(civilization);
		return new WorldHistory(merged, reigns, wars);
	}

	/**
	 * This history with {@code reign} in it, replacing the same ruler's reign over the same civ.
	 *
	 * <p>Replacing by (civ, ruler, accession) rather than appending is what makes ending a reign an
	 * update to the record that already exists instead of a second, contradictory one.
	 */
	public WorldHistory with(Reign reign) {
		Objects.requireNonNull(reign, "reign");
		List<Reign> merged = new ArrayList<>(reigns.size() + 1);

		for (Reign existing : reigns) {
			boolean same = existing.civ().equals(reign.civ())
					&& existing.ruler().equals(reign.ruler())
					&& existing.span().from() == reign.span().from();

			if (!same) {
				merged.add(existing);
			}
		}

		merged.add(reign);
		return new WorldHistory(civilizations, merged, wars);
	}

	/** This history with {@code war} in it, replacing any record under the same id. */
	public WorldHistory with(War war) {
		Objects.requireNonNull(war, "war");
		List<War> merged = new ArrayList<>(wars.size() + 1);

		for (War existing : wars) {
			if (!existing.id().equals(war.id())) {
				merged.add(existing);
			}
		}

		merged.add(war);
		return new WorldHistory(civilizations, reigns, merged);
	}

	/** The war under {@code id}, whenever it ran. For closing one; queries go by year. */
	public Optional<War> war(WarId id) {
		Objects.requireNonNull(id, "id");

		for (War war : wars) {
			if (war.id().equals(id)) {
				return Optional.of(war);
			}
		}

		return Optional.empty();
	}

	/** The civilization under {@code id}, whether or not it still stands. */
	public Optional<Civilization> civilization(CivId id) {
		Objects.requireNonNull(id, "id");

		for (Civilization civilization : civilizations) {
			if (civilization.id().equals(id)) {
				return Optional.of(civilization);
			}
		}

		return Optional.empty();
	}

	public boolean isEmpty() {
		return civilizations.isEmpty() && reigns.isEmpty() && wars.isEmpty();
	}

	private static void rejectOverlappingReigns(List<Reign> reigns) {
		Map<CivId, List<Reign>> byCiv = new HashMap<>();

		for (Reign reign : reigns) {
			byCiv.computeIfAbsent(reign.civ(), civ -> new ArrayList<>()).add(reign);
		}

		byCiv.forEach((civ, line) -> {
			for (int i = 0; i < line.size(); i++) {
				for (int j = i + 1; j < line.size(); j++) {
					if (line.get(i).span().overlaps(line.get(j).span())) {
						throw new IllegalArgumentException("civilization " + civ.display()
								+ " has two rulers at once: " + line.get(i).ruler().display() + " "
								+ line.get(i).span() + " and " + line.get(j).ruler().display() + " "
								+ line.get(j).span() + " (§A8.3)");
					}
				}
			}
		});
	}
}
