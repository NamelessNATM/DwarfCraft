package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.id.EntityId;

import java.util.Objects;
import java.util.Optional;

/**
 * The third door into the mint (§7.1): two people had a child, so there is a person who was not
 * there before.
 *
 * <p>The twin of {@link com.dwarfcraft.sim.profession.ProfessionMint} and
 * {@link com.dwarfcraft.sim.quota.QuotaMint}, and their equal rather than their subordinate: named,
 * enumerated by the call-site test, and unreachable from outside its own package.
 *
 * <p><b>What it does not do is as load-bearing as what it does.</b> It takes no site, because a
 * birth debits no settlement (§7.1); it takes a finished draft, because {@link Newborn} makes one
 * complete and there is no intermediate person to promote (§5); and it decides nothing about who
 * the child is, because everything about that was decided from the parents.
 *
 * <h2>The membership is written here, in the same call (V5.1a)</h2>
 *
 * <p>A child belongs to what its mother belongs to, and the record of belonging is a
 * {@link FigureEntityLink} in world history rather than a field (§59.7) — so the door that makes
 * the person is the door that writes the tie, and <b>there is no arrangement of this class in which
 * one happens without the other</b>. That is the shape the vacancy pass already has for a stranger
 * promoted in year 200, and it is why this mint took a second constructor argument rather than the
 * commit stage growing a second loop it could forget to run.
 *
 * <p><b>What it costs to have got this wrong is invisible.</b> The member gate refuses a candidate
 * with no tie to the entity whose seat it is (§6.2), so a birth that minted a person and no link
 * would produce three centuries of children who are on nobody's roster, ineligible for every
 * office their parents held, and indistinguishable at every later ask from a heir arm that simply
 * found nobody.
 *
 * <p>Cheap to build: it wraps a ledger and a chronicle, both of which wrap already-resident data.
 * Build one per use.
 */
public final class BirthMint {
	private final FigureLedger figures;
	private final Chronicle history;

	public BirthMint(FigureLedger figures, Chronicle history) {
		this.figures = Objects.requireNonNull(figures, "figures");
		this.history = Objects.requireNonNull(history, "history");
	}

	/**
	 * Records the child described by {@code draft}, against nobody's headcount (§7.1), and the
	 * membership their mother's affiliation gave them (§59.7).
	 *
	 * <p>Idempotent per person exactly as the other two doors are (§S3.5): a pass replayed over the
	 * year a child was born records one child and hands back the record it already had, because the
	 * child's id is a function of the region and an ordinal rather than of when the pass ran. The
	 * link is idempotent on the same terms — {@code Chronicle} merges by the tie rather than
	 * appending — so a re-commit updates one membership instead of writing a second.
	 *
	 * <p>A child with no affiliation to copy writes no link and is not an error: a region founds
	 * nobody into anything, so it is the ordinary outcome for every birth outside a founded
	 * civilization's lineage.
	 */
	public Figure born(FigureDraft draft) {
		Objects.requireNonNull(draft, "draft");
		Figure child = figures.mint(Birth.of(draft));
		Optional<EntityId> belongsTo = draft.primaryEntity();

		if (belongsTo.isPresent()) {
			history.record(FigureEntityLink.member(child.id(), belongsTo.get()));
		}

		return child;
	}
}
