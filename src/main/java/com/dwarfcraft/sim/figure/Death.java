package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * The fact that somebody died, and the argument {@link FigureLedger#record} accepts (T4.1b).
 *
 * <p><b>The ledger's fifth door, and the first one that is not a mint.</b> The four mint doors
 * ({@link com.dwarfcraft.sim.profession.ProfessionTaken}, {@link com.dwarfcraft.sim.quota.QuotaTopUp},
 * {@link com.dwarfcraft.sim.birth.Birth}, {@link com.dwarfcraft.sim.history.CivFounded}) each turn a
 * draft into a record. This one revises a record that already exists, which until now nothing
 * anywhere could do: a region's people are killed as drafts and installed already dead, so the
 * ledger had a write path for arriving and none for leaving. A world-tier figure never passes
 * through a draft — he is minted at founding and stays a record — so without this there is no
 * expressible way for a king to die.
 *
 * <p><b>No public constructor and no public factory,</b> in the pattern the four mint doors
 * established. {@link LedgerBook} is the only thing that can build one, which keeps §A7.1's claim
 * true in both directions: {@link FigureBook#recordDeath} is the only writer of a death anywhere in
 * the simulation, and this is where the world tier's copy of it lands.
 *
 * <p><b>A class and not a record</b>, for the reason {@link com.dwarfcraft.sim.history.CivFounded}
 * is one: a record's canonical constructor is public, and a token anybody can build is not a
 * capability. The shape here is the shape all four mint doors have.
 */
public final class Death {
	private final FigureId figure;
	private final int year;
	private final Identifier cause;

	private Death(FigureId figure, int year, Identifier cause) {
		this.figure = Objects.requireNonNull(figure, "figure");
		this.year = year;
		this.cause = Objects.requireNonNull(cause, "cause");
	}

	/** Package-private on purpose: {@link LedgerBook} is the only thing that may say this. */
	static Death of(FigureId figure, int year, Identifier cause) {
		return new Death(figure, year, cause);
	}

	/** Who died. */
	public FigureId figure() {
		return figure;
	}

	/**
	 * The year they died: the year the pass that buried them was running (§A2), never a current-year
	 * read.
	 */
	public int year() {
		return year;
	}

	/** What killed them (§A7.1), decided in the year of death and never revised. */
	public Identifier cause() {
		return cause;
	}

	@Override
	public String toString() {
		return "Death[" + figure.display() + " in " + year + " of " + cause + "]";
	}
}
