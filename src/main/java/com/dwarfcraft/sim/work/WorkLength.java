package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.WorkId;

/**
 * How long a work runs, in pages.
 *
 * <p>The seam between binding and narration. A work's length is how much its author had to say
 * (§2.3), which means the real answer comes from {@link Pages} — the claim ledger, the author's
 * knowledge pool, the sentence banks and the event shapes. Loot generation and scribe copying have
 * to bind whole works into volumes and have no business holding any of that, so they take one of
 * these instead and stay ledger-thin.
 *
 * <p>Which also keeps the invariant enforceable: a caller that cannot reach a narrator cannot
 * invent a page count either, because there is nowhere left to read one from.
 */
@FunctionalInterface
public interface WorkLength {
	/**
	 * How many pages {@code work} runs to, as it narrates right now.
	 *
	 * <p>Always at least one. A work whose author can say nothing about any of its subjects still
	 * has a title page, which is a page — and a book of no pages is an item that cannot be opened.
	 */
	int pages(WorkId work);
}
