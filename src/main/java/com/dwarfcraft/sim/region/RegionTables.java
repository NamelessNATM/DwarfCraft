package com.dwarfcraft.sim.region;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.work.ContentForms;
import com.dwarfcraft.sim.work.Titles;

import java.util.Objects;
import java.util.Optional;

/**
 * The datapack tables a generation worker is allowed to read: what peoples exist, the concepts their
 * names are composed from, the shapes those names take, and what the works they write are called
 * (§S10.3, §S10.7, §S3.1, §2.2).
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
 * a legal state to represent, only an absence. {@link NameGrammar} and {@link ContentForms} are
 * optional for the same reason and refuse emptiness for their own — a world with no forms is a
 * composition step with nothing to pick rather than a world without books.
 *
 * <p><b>The grammar rides with the lexicon because composing a name needs both.</b> The concepts say
 * what a name can be made of and the grammar table says which slots it gets (§S10.7's two
 * independent ids are two independent tables) — so a worker handed one and not the other could name
 * nobody, and {@link #populates()} gates on both rather than letting the first recruit discover it.
 *
 * <p><b>The forms and the sets ride together and are read together.</b> §2.2's pipeline needs both —
 * the form says which set a title is drawn from and the set holds the lines — so a worker given one
 * and not the other would compose works that are untitled for a reason no pack could see. Either
 * absence therefore titles nothing, which is the state every region was in before this trip existed.
 */
public record RegionTables(Optional<Lexicon> lexicon, Optional<NameGrammar> grammar, Races races,
		Optional<ContentForms> forms, TextSets sets) {
	/** No peoples, nothing to name them from and no forms: nothing is founded and nobody recruited. */
	public static final RegionTables NONE = new RegionTables(Optional.empty(), Optional.empty(),
			Races.EMPTY, Optional.empty(), TextSets.EMPTY);

	public RegionTables {
		Objects.requireNonNull(lexicon, "lexicon");
		Objects.requireNonNull(grammar, "grammar");
		Objects.requireNonNull(races, "races");
		Objects.requireNonNull(forms, "forms");
		Objects.requireNonNull(sets, "sets");
	}

	/** A pass that can name people and cannot title what they write. What a titling test is not. */
	public static RegionTables of(Lexicon lexicon, NameGrammar grammar, Races races) {
		return new RegionTables(Optional.of(lexicon), Optional.of(grammar), races, Optional.empty(),
				TextSets.EMPTY);
	}

	public static RegionTables of(Lexicon lexicon, NameGrammar grammar, Races races,
			ContentForms forms, TextSets sets) {
		return new RegionTables(Optional.of(lexicon), Optional.of(grammar), races, Optional.of(forms),
				sets);
	}

	/**
	 * The tables as loaded right now. Server thread only — it reads the reload listeners, which are
	 * the mutable holders this snapshot exists to keep off workers.
	 *
	 * @throws IllegalStateException before the first datapack load, which is a lifecycle bug rather
	 *         than an empty world
	 */
	public static RegionTables current() {
		return of(DwarfCraft.lexiconLoader().lexicon(), DwarfCraft.nameTypeLoader().nameTypes(),
				DwarfCraft.raceLoader().races(), DwarfCraft.contentFormLoader().forms(),
				DwarfCraft.textSetLoader().sets());
	}

	/**
	 * Whether a region generated against these can hold anybody: a people for its headcounts, concepts
	 * to name them from, and a grammar saying what shape that name takes. All or none — a site with a
	 * population nothing can name would stall the first recruit rather than the founding, which is
	 * further from the cause.
	 *
	 * <p>Peoples, not races: a pack shipping only wild entries can name beasts and can found no
	 * settlements, and reading that as a populated world would produce sites nobody lives in
	 * (§A6.5).
	 */
	public boolean populates() {
		return lexicon.isPresent() && grammar.isPresent() && !races.peoples().isEmpty();
	}

	/** The lexicon, for a caller that has already checked {@link #populates()}. */
	public Lexicon requireLexicon() {
		return lexicon.orElseThrow(() -> new IllegalStateException(
				"a region is composing a name with no lexicon loaded; population is gated on "
						+ "populates() and this pass got past it"));
	}

	/** The grammar table, for a caller that has already checked {@link #populates()}. */
	public NameGrammar requireGrammar() {
		return grammar.orElseThrow(() -> new IllegalStateException(
				"a region is composing a name with no grammar table loaded; population is gated on "
						+ "populates() and this pass got past it"));
	}

	/**
	 * How a region titles what its people write (§2.2), or {@link Titles#untitled()} for a pass that
	 * was handed no forms — which is not a degraded pipeline but a scope with no lines to draw from.
	 *
	 * <p>Nothing is resolved into a title subject: a worker holds no world, so the references a work
	 * carries name nothing it could look up, and every title takes §2.2's {@code [NOUN]} fallback.
	 * Today that is every work, because the narrative engine reads an empty event log.
	 */
	public Titles titles() {
		return forms.<Titles>map(loaded -> Titles.generated(loaded, sets, Titles.Subjects.none()))
				.orElseGet(Titles::untitled);
	}

	@Override
	public String toString() {
		return "RegionTables[" + races.size() + " races, "
				+ lexicon.map(table -> table.size() + " concepts").orElse("no lexicon") + ", "
				+ grammar.map(table -> table.size() + " name types").orElse("no grammar") + ", "
				+ forms.map(loaded -> loaded.size() + " forms").orElse("no forms") + "]";
	}
}
