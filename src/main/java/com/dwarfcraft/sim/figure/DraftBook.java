package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A {@link FigureBook} over drafts — the shape a region's scratch buffer holds during a catch-up
 * (§S7.4).
 *
 * <p>A death revises the draft in place rather than appending a second one: a person written down
 * in the year they took a profession and again in the year they died is one record whose latest
 * state says they are dead, which is exactly what {@code RegionScratch.addFigure} already does with
 * the drafts it is handed. Nothing here mints, debits or commits — these are candidates until the
 * commit stage installs them, and most of them never will be (§S7.4).
 *
 * <p>Thread-confined by use rather than by check: one worker builds one region and owns its buffer,
 * and this is part of that buffer.
 */
public final class DraftBook implements FigureBook {
	private final Map<FigureId, FigureDraft> drafts = new LinkedHashMap<>();

	public DraftBook() {
	}

	public DraftBook(Collection<FigureDraft> drafts) {
		for (FigureDraft draft : drafts) {
			add(draft);
		}
	}

	/** Puts a draft in the book, replacing any earlier state of the same person. */
	public void add(FigureDraft draft) {
		drafts.put(Objects.requireNonNull(draft, "draft").id(), draft);
	}

	public Optional<FigureDraft> draft(FigureId figure) {
		return Optional.ofNullable(drafts.get(Objects.requireNonNull(figure, "figure")));
	}

	/** Every draft, in the order the people were first written down. */
	public List<FigureDraft> drafts() {
		return List.copyOf(drafts.values());
	}

	@Override
	public Collection<FigureId> figures() {
		return List.copyOf(drafts.keySet());
	}

	@Override
	public Collection<Life> living() {
		List<Life> living = new ArrayList<>(drafts.size());

		for (FigureDraft draft : drafts.values()) {
			if (!draft.isDead()) {
				living.add(new Life(draft.id(), draft.race(), draft.birthYear(), draft.homeSite()));
			}
		}

		return living;
	}

	@Override
	public boolean isDead(FigureId figure) {
		FigureDraft draft = drafts.get(Objects.requireNonNull(figure, "figure"));
		return draft != null && draft.isDead();
	}

	@Override
	public void recordDeath(FigureId figure, int year, Identifier cause) {
		FigureDraft draft = drafts.get(Objects.requireNonNull(figure, "figure"));

		if (draft == null) {
			throw new IllegalArgumentException("figure " + figure.display() + " died in year " + year
					+ " but is not in this book; a pass buries who it can see (§A1)");
		}

		// Throws if they are already dead. Dying twice is a pass stepping someone it has buried,
		// which is a defect in the loop rather than something to absorb quietly.
		drafts.put(figure, draft.died(year, cause));
	}

	@Override
	public void recordDeed(FigureId figure, Identifier deed) {
		FigureDraft draft = drafts.get(Objects.requireNonNull(figure, "figure"));

		if (draft == null) {
			throw new IllegalArgumentException("figure " + figure.display() + " did " + deed
					+ " but is not in this book; a pass records what it can see (§A1)");
		}

		drafts.put(figure, draft.withDeed(deed));
	}

	@Override
	public DeedCounts deeds(FigureId figure) {
		FigureDraft draft = drafts.get(Objects.requireNonNull(figure, "figure"));
		return draft == null ? DeedCounts.EMPTY : draft.deeds();
	}

	@Override
	public Genome genes(FigureId figure) {
		FigureDraft draft = drafts.get(Objects.requireNonNull(figure, "figure"));
		return draft == null ? Genome.EMPTY : draft.genes();
	}

	@Override
	public Optional<EntityId> primaryEntity(FigureId figure) {
		FigureDraft draft = drafts.get(Objects.requireNonNull(figure, "figure"));
		return draft == null ? Optional.empty() : draft.primaryEntity();
	}

	public int size() {
		return drafts.size();
	}

	@Override
	public String toString() {
		return "DraftBook[" + drafts.size() + " drafts]";
	}
}
