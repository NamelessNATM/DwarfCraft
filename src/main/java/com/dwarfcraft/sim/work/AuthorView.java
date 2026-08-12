package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameRenderer;

import net.minecraft.network.chat.Component;

import java.util.Objects;
import java.util.Optional;

/**
 * What resolving a work's author hands back, and the byline it renders (§2.1).
 *
 * <p>The composition event pairs an author to a work and the work is never destroyed, so a book
 * from year 200 read in year 400 routinely names a figure whose region was evicted long ago. That
 * is a normal state rather than an exceptional one, and it is the concrete case tombstones were
 * built to pay for: the ladder has three rungs and <b>no caller may assume the top one</b>.
 *
 * <table>
 *   <caption>The ladder</caption>
 *   <tr><th>What resolved</th><th>Byline</th></tr>
 *   <tr><td>A full {@link com.dwarfcraft.sim.figure.Figure}</td><td><em>Urist Stonebeard</em></td></tr>
 *   <tr><td>A {@link com.dwarfcraft.sim.figure.Tombstone}</td>
 *       <td><em>Urist Stonebeard, of whom nothing else is remembered</em></td></tr>
 *   <tr><td>Nothing, or nobody was ever recorded</td><td><em>an unknown hand</em></td></tr>
 * </table>
 *
 * <p>DF's own display path has two outcomes — the real name, or the clause silently omitted —
 * because it has no stub to fall back to. The middle rung is the whole return on tombstones, and it
 * costs one small record.
 *
 * <p><b>Nothing here is ever repaired.</b> There is no integrity sweep and no reconciliation pass:
 * a failed lookup produces a byline, which is why tolerating the failure is cheaper than preventing
 * it.
 */
public record AuthorView(Optional<Name> name, boolean isRemembered) {
	/** Nobody was recorded, or the ledger has never heard of whoever was. */
	public static final AuthorView UNKNOWN = new AuthorView(Optional.empty(), false);

	public AuthorView {
		Objects.requireNonNull(name, "name");

		if (isRemembered && name.isEmpty()) {
			throw new IllegalArgumentException(
					"an author with no name cannot be remembered; that is the unknown rung");
		}
	}

	/**
	 * The view for whatever the figure ledger answered with. Deliberately takes the interface: a
	 * caller that instanceof-checked its way to a full record would have re-introduced the branch
	 * this type exists to delete.
	 */
	public static AuthorView of(FigureView figure) {
		Objects.requireNonNull(figure, "figure");
		return new AuthorView(Optional.of(figure.name()), !figure.isStripped());
	}

	/**
	 * The whole ladder in one call: whatever the ledger answered with, or the unknown rung.
	 *
	 * <p><b>The only place the three rungs are spelled out.</b> A second caller writing the fall-
	 * through itself would be one edit away from writing two of the rungs and forgetting the third,
	 * and the third is the one that only shows up in a save old enough to have stripped somebody.
	 *
	 * <p>Takes the {@link Optional} because absent and unresolvable are different facts that render
	 * the same way — nobody was ever recorded, against nobody is remembered — and no caller has ever
	 * needed to tell them apart at the byline. {@link FigureLedger#resolve} never loads a region
	 * (§S6.2), so neither does this: a byline is a tooltip, and a tooltip must not stall on disk.
	 */
	public static AuthorView resolve(FigureLedger figures, Optional<FigureId> author) {
		Objects.requireNonNull(figures, "figures");
		Objects.requireNonNull(author, "author");

		return author.flatMap(figures::resolve)
				.map(AuthorView::of)
				.orElse(UNKNOWN);
	}

	/**
	 * How the byline reads, for the observer this renderer renders for.
	 *
	 * <p>A {@link Component} rather than a string because that is what everything downstream of a
	 * bespoke screen would want (§2.1). {@link BookProjection} flattens it, because vanilla's author
	 * field is a {@code String} and nothing can be done about that; the flattening happens at the
	 * projection, where re-deriving the item throws the flattened text away, and never on the
	 * ledger.
	 *
	 * <p>The clauses carry their own English fallback rather than relying on the language file,
	 * because a dedicated server's {@code Language} loads vanilla's {@code en_us.json} and nothing
	 * else — a bare key would project the literal string {@code dwarfcraft.book.author.unknown}
	 * onto every anonymous book in a headless world.
	 */
	public Component byline(NameRenderer names) {
		Objects.requireNonNull(names, "names");

		if (name.isEmpty()) {
			return Component.translatableWithFallback(
					"dwarfcraft.book.author.unknown", "an unknown hand");
		}

		String rendered = names.render(name.get());

		return isRemembered
				? Component.literal(rendered)
				: Component.translatableWithFallback("dwarfcraft.book.author.forgotten",
						"%s, of whom nothing else is remembered", rendered);
	}
}
