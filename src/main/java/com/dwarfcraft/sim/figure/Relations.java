package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;

import java.util.List;

/**
 * Who is what to whom (§A4 stage 8, §5.2). The pass's write surface for figure-to-figure links.
 *
 * <p>Recording is idempotent per pair and kind: two actors who meet again in a later year do not
 * acquire a second friendship, they keep the one they have. That is what makes a three-century pass
 * produce a web of bonds rather than a list of every year anybody stood next to anybody. Two kinds
 * between the same pair are two records, because a spouse who is also a rival is two facts.
 */
public interface Relations {
	/**
	 * Records that {@code subject}'s {@code kind} is {@code object}, from {@code year} — read in that
	 * order: {@code relate(child, MOTHER, mother, year)}. Does nothing if that link already exists;
	 * the first time it was true is the one that counts.
	 *
	 * @throws IllegalArgumentException if {@code kind} is not {@link LinkKind#stored()}
	 */
	void relate(FigureId subject, LinkKind kind, FigureId object, int year);

	/**
	 * Turns the marriage between {@code one} and {@code other} into a deceased-spouse link, and
	 * answers whether there was one to turn. Idempotent: a pair already widowed is left alone and
	 * reports false, so a pass that meets the same dead spouse twice does nothing twice.
	 *
	 * <p><b>The row is rewritten, not superseded.</b> A bond is {@code (pair, kind)}, so appending a
	 * deceased-spouse record would leave the spouse record beside it — and then
	 * {@link LinkKind#SPOUSE} would no longer mean "married, both alive", every reader of it would
	 * need to remember to subtract the pairs that also hold the other kind, and a widow who remarried
	 * would hold two spouse links, which {@link RelationLedger#only} exists to call a defect. This is
	 * the shape everything downstream that reads descent will read (§3.4): one row per marriage, its
	 * kind saying whether it is still one, and {@link Relationship#widowed()} deciding in one place
	 * that the year on it stays the year they married.
	 *
	 * <p>Nothing here checks that anybody died — the store holds no death years and cannot. Which of
	 * the two died is not a fact this record keeps either, and does not need to be: the link is
	 * symmetric, and each figure's own record says whether they are the survivor.
	 */
	boolean widow(FigureId one, FigureId other);

	/** Every link recorded, oldest first. */
	List<Relationship> all();

	/**
	 * Every link {@code figure} is party to, from either end. A mother's children and a child's
	 * mother come out of the same records; {@link Relationship#kindSeenBy} says which way each reads.
	 */
	List<Relationship> of(FigureId figure);

	/** A scope where nobody is anything to anybody. */
	static Relations none() {
		return new Relations() {
			@Override
			public void relate(FigureId subject, LinkKind kind, FigureId object, int year) {
			}

			@Override
			public boolean widow(FigureId one, FigureId other) {
				return false;
			}

			@Override
			public List<Relationship> all() {
				return List.of();
			}

			@Override
			public List<Relationship> of(FigureId figure) {
				return List.of();
			}
		};
	}
}
