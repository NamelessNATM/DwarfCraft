package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.title.TitleTuple;

import net.minecraft.util.RandomSource;

import java.util.Optional;

/**
 * What a work is called. Separate from the library that records it, for the same reason
 * {@link com.dwarfcraft.sim.quota.ActorDrafts} is separate from the mint: naming is the title
 * pipeline's business (§2.2), and the per-site step's business is only that somebody wrote
 * something.
 *
 * <p>A title is the choices that made it, never the text they made (§2.2) — the set, the line, the
 * binding and the seed — rendered at the point of display. So a work written by a dwarven scribe in
 * year 40 still renders correctly in a language the player has since learned, and a pack that
 * rewrites the lines retitles it in every existing save.
 */
@FunctionalInterface
public interface Titles {
	/**
	 * A title for something written in {@code year}, or empty if nothing titled it.
	 *
	 * <p>Absent is legal and load-bearing: a form that draws from no text set gets no title at all
	 * (§2.2), and letters and dialogs ship that way. A caller that turns the absence into a
	 * placeholder has deleted that design.
	 */
	Optional<TitleTuple> title(int year, RandomSource random);

	/**
	 * Titles nothing.
	 *
	 * <p><b>Not a stub, and specifically not a placeholder.</b> §2.2 makes untitled a first-class
	 * outcome — a form that draws from no text set gets no title at all, and letters and dialogs
	 * ship that way — so a scope wired with this produces works that are legitimately anonymous in
	 * the same sense a letter is, rather than works carrying a fake title or an empty string.
	 *
	 * <p>What it stands in for is the trip that gets the loaded {@link
	 * com.dwarfcraft.sim.text.TextSets} onto a region worker, the way the Skeleton already is. Until
	 * then the pipeline has no lines to draw from, and drawing from none is exactly what it returns.
	 */
	static Titles untitled() {
		return (year, random) -> Optional.empty();
	}
}
