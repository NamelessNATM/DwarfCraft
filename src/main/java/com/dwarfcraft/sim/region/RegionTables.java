package com.dwarfcraft.sim.region;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.race.Races;

import java.util.Objects;
import java.util.Optional;

/**
 * The datapack tables a generation worker is allowed to read: what peoples exist, and the concepts
 * their names are composed from (§S10.3, §S3.1).
 *
 * <p><b>The trip is the point.</b> Datapack content is loaded on the server and hangs off its
 * loaders, which a worker may not reach — a reload could swap a table underneath a pass, and a
 * loader is a mutable holder of exactly the kind §S4.5 keeps off worker threads. So the server
 * thread reads them once, at submit, and hands the worker this: an immutable snapshot, resolved
 * beside the seed and the catch-up span and for the same reason (§S5.2).
 *
 * <p>A region is therefore generated against the tables that were loaded when it was requested. A
 * pack reloaded mid-session changes the regions generated after it and nothing already committed,
 * which is the same rule every other datapack-driven fact follows.
 *
 * <p><b>{@link #NONE} is what a pass with no content tables gets,</b> and it produces a region with
 * no sites and nobody in it — the honest result for a world whose packs shipped no peoples, and the
 * behaviour every region had before this existed. The lexicon is an {@link Optional} rather than an
 * empty table because {@link Lexicon} refuses to be empty by design (§S10.4): its emptiness is not
 * a legal state to represent, only an absence.
 */
public record RegionTables(Optional<Lexicon> lexicon, Races races) {
	/** No peoples and no concepts: sites are not founded and nobody is recruited. */
	public static final RegionTables NONE = new RegionTables(Optional.empty(), Races.EMPTY);

	public RegionTables {
		Objects.requireNonNull(lexicon, "lexicon");
		Objects.requireNonNull(races, "races");
	}

	public static RegionTables of(Lexicon lexicon, Races races) {
		return new RegionTables(Optional.of(lexicon), races);
	}

	/**
	 * The tables as loaded right now. Server thread only — it reads the reload listeners, which are
	 * the mutable holders this snapshot exists to keep off workers.
	 *
	 * @throws IllegalStateException before the first datapack load, which is a lifecycle bug rather
	 *         than an empty world
	 */
	public static RegionTables current() {
		return of(DwarfCraft.lexiconLoader().lexicon(), DwarfCraft.raceLoader().races());
	}

	/**
	 * Whether a region generated against these can hold anybody: a people for its headcounts, and
	 * concepts to name them from. Both or neither — a site with a population nothing can name would
	 * stall the first recruit rather than the founding, which is further from the cause.
	 */
	public boolean populates() {
		return lexicon.isPresent() && !races.isEmpty();
	}

	/** The lexicon, for a caller that has already checked {@link #populates()}. */
	public Lexicon requireLexicon() {
		return lexicon.orElseThrow(() -> new IllegalStateException(
				"a region is composing a name with no lexicon loaded; population is gated on "
						+ "populates() and this pass got past it"));
	}

	@Override
	public String toString() {
		return "RegionTables[" + races.size() + " races, "
				+ lexicon.map(table -> table.size() + " concepts").orElse("no lexicon") + "]";
	}
}
