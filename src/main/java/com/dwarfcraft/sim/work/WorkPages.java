package com.dwarfcraft.sim.work;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * What one physical object has written in it, and how long the work it holds runs.
 *
 * <p>{@link Pages} is the answer, and {@link BookProjection} takes this rather than that class
 * because a cover is not a narrator: projecting a book is resolving ids and clamping a title to
 * thirty-two characters, and it should be testable without a claim ledger, a knowledge tree and a
 * datapack's worth of sentence banks behind it.
 *
 * <p>Extends {@link WorkLength} because the two questions have one answer — a work is exactly as
 * long as the pages it produces — and splitting them would let a caller pair a length from one
 * source with pages from another, which is the disagreement this whole change exists to remove.
 */
public interface WorkPages extends WorkLength {
	/**
	 * The pages of {@code excerpt}, in reading order, or empty if there is nothing to read: a work
	 * the ledger has lost, or a volume past the end of what the work now narrates to.
	 */
	List<Component> of(WorkCarrier.Excerpt excerpt);
}
