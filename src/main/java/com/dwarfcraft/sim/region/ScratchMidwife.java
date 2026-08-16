package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.birth.Midwife;
import com.dwarfcraft.sim.birth.Newborn;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.NameComposer;
import com.dwarfcraft.sim.race.Race;

import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * How a region being generated delivers a child (§5): the region-scope twin of {@link ScratchActorMint},
 * and shaped the same way for the same reason.
 *
 * <p><b>Nothing is minted here in the ledger's sense.</b> The child is written into the worker's
 * scratch buffer as a draft and becomes a figure only if the commit stage installs them (§S7.4),
 * where the third door — {@link com.dwarfcraft.sim.birth.BirthMint} — takes them. The stage cannot
 * tell which tier it is on, which is §A1's rule holding at the seam where the tiers genuinely
 * differ.
 *
 * <p><b>And no headcount moves</b> (§7.1). This is the one difference from the recruiting mint next
 * door: an actor is <em>drawn out of</em> a site's generated population and the commit stage debits
 * it, while a child was never in one — the pool is the anonymous residents a name can be drawn from,
 * and a newborn is a person who exists for no reason except that they were born. So the draft is
 * written down against its mother's settlement as a home rather than as an origin, and nothing pays.
 *
 * <p><b>What this class decides is what the tier knows and the drain cannot</b>: the id, out of this
 * buffer's own ordinals, and the name, composed in the mother's people's tongue (§S10.3). Who the
 * child <em>is</em> — race, home, genes, descent — is {@link Newborn}'s, and none of it is decided
 * twice.
 */
final class ScratchMidwife implements Midwife {
	private final RegionScope scope;

	ScratchMidwife(RegionScope scope) {
		this.scope = Objects.requireNonNull(scope, "scope");
	}

	@Override
	public Optional<FigureId> deliver(Newborn.Mother mother, Newborn.Father father, int year,
			RandomSource random) {
		Objects.requireNonNull(mother, "mother");
		Objects.requireNonNull(father, "father");
		Objects.requireNonNull(random, "random");

		RegionScratch region = scope.region();
		RegionTables tables = region.tables();

		Race people = tables.races().get(mother.race()).orElseThrow(() -> new IllegalStateException(
				"a child is being born to " + mother.figure().display() + ", who is of " + mother.race()
						+ " — not a people this region was generated against; their child's name and "
						+ "genes both come from it"));

		// The child is placed at its mother's settlement (§5), which is also what makes them a
		// resident next year and their own children a candidate pool the year after (§4.2). The drain
		// resolves her off the resident list, so a mother who lives nowhere cannot reach this.
		SiteId home = mother.home().orElseThrow(() -> new IllegalStateException(
				"a child is being born to " + mother.figure().display() + ", who lives nowhere; a "
						+ "birth places the child at its mother's site and there is none to place it at"));

		// Allocating is not minting (§S3.4): an id costs nothing and promises nothing until the
		// commit stage installs the draft that carries it.
		FigureId id = region.nextFigureId();

		FigureDraft child = Newborn.of(id,
				NameComposer.person(tables.requireLexicon(), people.language(), tables.requireGrammar(),
						random),
				mother, father, tables.races(), scope.relations(), year);

		region.addBornFigure(home, child);
		return Optional.of(id);
	}
}
