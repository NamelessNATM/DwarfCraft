package com.dwarfcraft.sim.journal;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Everyone's journal: what each person was told, and what each has written down (§2.5).
 *
 * <p><b>One file, two halves, and neither can be lost.</b> Acquisitions and notes are stored
 * together because they are one artefact to the player and because two files are two things that
 * can be present without each other — a save holding entries and no notes would be
 * indistinguishable from a player who never wrote any. Both halves are persisted rather than
 * derived; nothing here is rebuilt from anything else, so nothing here can be dropped by a pass
 * that decides it is redundant.
 *
 * <p><b>Global and resident, like the pools beside it.</b> A journal is not a property of where its
 * owner is standing: what you were told in one region is still what you were told in the next, and
 * a figure whose region has been evicted still remembers who told them. It is hung off the
 * overworld for the same reason (§S6.2).
 *
 * <h2>Appending is the only operation</h2>
 *
 * <p>There is no {@code update}, no {@code remove}, no {@code close} and no way to reach a stored
 * row and change it. That is §2.5's rule as a property of the store rather than as a discipline
 * callers keep: learning that the tower fell appends a second entry beside the one saying it stood,
 * and the player weighs them. {@code JournalNeverClosesTest} reads this class's source and fails on
 * the commit that adds a mutator.
 *
 * <h2>Entries are a set; notes are a log</h2>
 *
 * <p>An acquisition is absorbed if it is already held, exactly as a readership is. Reading the same
 * book twice is not two sources agreeing — it is one source, and a journal that grew every time a
 * player reopened a book would both mislead the corroboration signal (§2.6) and grow without bound
 * on an action the player can repeat freely. Two <em>different</em> sources saying the same thing
 * are two rows, which is the whole point, and so are one source's two statements about different
 * years: the claim's date is part of what makes it the row it is.
 *
 * <p>Notes are not deduplicated. A player who writes the same sentence twice meant to, and
 * absorbing the second would be the store editing what a person said.
 *
 * <p>Ops live on the data rather than in a wrapper, as the knowledge pools' do: appending is one
 * insert, and a wrapper would exist only to forward it.
 */
public class JournalData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final MapCodec<JournalData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Acquisition.CODEC.listOf().optionalFieldOf("entries", List.of())
					.forGetter(JournalData::entries),
			JournalNote.CODEC.listOf().optionalFieldOf("notes", List.of())
					.forGetter(JournalData::notes))
			.apply(instance, JournalData::new));

	public static final SaveFormat<JournalData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<JournalData> CODEC = FORMAT.codec();

	/**
	 * Every entry, in the order it was learned. A set, so a duplicate is absorbed; ordered, so an
	 * unchanged journal encodes to identical bytes without being sorted on the way out.
	 *
	 * <p>The order is the order things were learned in, and it is presentation only — no row takes
	 * any part of its identity from where it sits, which is what §2.2 forbids. The date a reader
	 * weighs a source by is on the row.
	 */
	private final Set<Acquisition> entries = new LinkedHashSet<>();

	/** Derived, never written: one person's journal, which is the only way anyone reads this. */
	private final Map<FigureId, List<Acquisition>> byLearner = new LinkedHashMap<>();

	private final List<JournalNote> notes = new ArrayList<>();

	private final Map<FigureId, List<JournalNote>> byAuthor = new LinkedHashMap<>();

	public JournalData() {
	}

	private JournalData(List<Acquisition> entries, List<JournalNote> notes) {
		entries.forEach(this::index);
		notes.forEach(this::index);
	}

	/**
	 * Files that {@code entry}'s learner was told this, and answers whether it is new to them.
	 *
	 * <p>False means the same source has already said the same thing, which is the re-read case and
	 * marks nothing dirty. It never means the entry was rejected for disagreeing with one already
	 * held: nothing here compares a row against the rows around it.
	 */
	public boolean record(Acquisition entry) {
		Objects.requireNonNull(entry, "entry");

		if (!index(entry)) {
			return false;
		}

		setDirty();
		return true;
	}

	/** Files a note. Always new: notes are a log and two identical ones are two things written. */
	public void write(JournalNote note) {
		index(Objects.requireNonNull(note, "note"));
		setDirty();
	}

	/**
	 * {@code learner}'s journal, in the order they learned it. Empty for someone who has been told
	 * nothing, which is not a failed lookup.
	 */
	public List<Acquisition> entries(FigureId learner) {
		return List.copyOf(byLearner.getOrDefault(Objects.requireNonNull(learner, "learner"),
				List.of()));
	}

	/**
	 * What {@code learner} has been told about one thing, from every source that spoke to it.
	 *
	 * <p>This is the query the contradiction is read through: two accounts of where the tower stood
	 * come back as two rows, each with its source and its date, in the order they were heard.
	 * Nothing is reconciled, nothing is ranked, and the answer is not narrowed to the freshest —
	 * that judgement is §2.6's, and it is the player's to make.
	 */
	public List<Acquisition> about(FigureId learner, SimId about) {
		Objects.requireNonNull(about, "about");

		return entries(learner).stream()
				.filter(entry -> entry.claimed().map(claim -> claim.about().equals(about))
						.orElse(false))
				.toList();
	}

	/** What {@code author} has written down, oldest first. */
	public List<JournalNote> notes(FigureId author) {
		return List.copyOf(byAuthor.getOrDefault(Objects.requireNonNull(author, "author"), List.of()));
	}

	/** Every entry the world is holding, across everyone. */
	public List<Acquisition> entries() {
		return List.copyOf(entries);
	}

	/** Every note, across everyone. */
	public List<JournalNote> notes() {
		return List.copyOf(notes);
	}

	/** How many things anyone has been told. */
	public int size() {
		return entries.size();
	}

	/** How many notes anyone has written. */
	public int noteCount() {
		return notes.size();
	}

	/** How many people have a journal at all. */
	public int journalCount() {
		Set<FigureId> owners = new LinkedHashSet<>(byLearner.keySet());
		owners.addAll(byAuthor.keySet());
		return owners.size();
	}

	private boolean index(Acquisition entry) {
		if (!entries.add(entry)) {
			return false;
		}

		byLearner.computeIfAbsent(entry.learner(), learner -> new ArrayList<>()).add(entry);
		return true;
	}

	private void index(JournalNote note) {
		notes.add(note);
		byAuthor.computeIfAbsent(note.author(), author -> new ArrayList<>()).add(note);
	}
}
