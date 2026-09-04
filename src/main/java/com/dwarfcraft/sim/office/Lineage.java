package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.FigureId;

import java.util.List;

/**
 * Whose children are whose, as the heir arm's walk reads it (§6, §1.6).
 *
 * <p>The generational gather asks one question of the world and this is it: <em>who did this figure
 * beget</em>. It asks it thousands of times over a three-century pass and it asks nothing else about
 * descent — not who a parent was, not when the link was written, not whether the pair were married.
 *
 * <p><b>A read seam rather than {@link com.dwarfcraft.sim.figure.Relations} itself</b>, which is the
 * pass's <em>write</em> surface: it can relate two figures and widow a marriage, and an arm holding
 * it could write a lineage while walking one. Nothing about a succession may author descent, and the
 * cheapest way to say so is to hand the walk something that cannot. It is also what lets the walk's
 * four properties (§1.6) be exercised against a tree written in a test rather than against a region's
 * whole relation web.
 *
 * <p>Satisfied in production by {@code Descent::children} bound to the scope's links, which reads
 * the {@link com.dwarfcraft.sim.figure.LinkKind#MOTHER} and {@code FATHER} rows the children
 * themselves stored — there is no child record and none is needed (§5.2).
 */
@FunctionalInterface
public interface Lineage {
	/**
	 * Everybody {@code figure} is a parent of, in the order the links stand in — which is the order
	 * the gather examines a generation in, so two runs of the same world produce the same candidate
	 * set and the draw over it is reproducible.
	 *
	 * <p>An empty list is the ordinary answer: most people have no children, and a lineage that
	 * runs out is how the heir search comes up dry and falls through to the by-position arm (§6).
	 */
	List<FigureId> childrenOf(FigureId figure);

	/** A world where nobody has descendants — the tree the heir arm walks off the end of at once. */
	static Lineage none() {
		return figure -> List.of();
	}
}
