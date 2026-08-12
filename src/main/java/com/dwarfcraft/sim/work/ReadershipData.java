package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Who has read what (§2.5) — the first of the three layers, and the one the other two are folded
 * out of.
 *
 * <p><b>A set, not a log.</b> Readership is a state rather than a sequence, so a second reading of
 * the same work by the same person collapses into the first and the file does not move. Deliberately
 * unlike {@link CopyLedgerData} next door, which is append-only because two identical copies are two
 * books; two identical readings are one reader.
 *
 * <p><b>The by-work index is what feeds the canon layer.</b> "Is this work well known here" is a
 * count of its readers filtered by civilization (§2.5), and it is a fold over this table rather than
 * a stored flag for the reason the copy count is a fold: a stored number is a second answer, and the
 * two disagree the first reload after a region is dropped. The threshold that turns a count into
 * canon is a tuning constant and is deferred (§2.9); what is not deferred is that the count exists
 * and is cheap to ask for.
 *
 * <p><b>Only what the form bookkeeps is here.</b> {@link Reading} is the gate — a form declaring no
 * readership produces no row, which is why this table is bounded by works people publish rather than
 * by every letter anyone ever opened. What the reader <em>learned</em> is never gated that way and
 * lands in the knowledge pool regardless (§2.5).
 *
 * <p>Ops live on the data rather than in a wrapper: recording is one set insert, and a wrapper would
 * exist only to forward it.
 */
public class ReadershipData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final MapCodec<ReadershipData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Readership.CODEC.listOf().optionalFieldOf("readerships", List.of())
					.forGetter(ReadershipData::entries))
			.apply(instance, ReadershipData::new));

	public static final SaveFormat<ReadershipData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<ReadershipData> CODEC = FORMAT.codec();

	/**
	 * The set itself. A duplicate in the file is a duplicate absorbed rather than a refusal, unlike
	 * every keyed store: two rows saying the same person read the same work carry no disagreement to
	 * pick between, so there is nothing for a reader to get wrong.
	 */
	private final Set<Readership> held = new LinkedHashSet<>();

	/** Derived, never written: who has read a given work — the fold the canon layer reads. */
	private final Map<WorkId, Set<FigureId>> byWork = new HashMap<>();

	/** Derived, never written: what a given person has read — a reader's own shelf. */
	private final Map<FigureId, Set<WorkId>> byReader = new HashMap<>();

	public ReadershipData() {
	}

	private ReadershipData(List<Readership> entries) {
		for (Readership entry : entries) {
			index(entry);
		}
	}

	/**
	 * Records that {@code reader} has read {@code work}, and answers whether that was news.
	 *
	 * <p>{@link Reading} is what decides a readership may be recorded at all; this method does not
	 * consult the form and must not, because bookkeeping is the one thing a form decides and having
	 * it decided in two places is how the two come to disagree.
	 */
	public boolean record(FigureId reader, WorkId work) {
		Readership entry = new Readership(reader, work);

		if (!index(entry)) {
			return false;
		}

		setDirty();
		return true;
	}

	/** Whether {@code reader} has read {@code work} — the readership layer's whole question. */
	public boolean hasRead(FigureId reader, WorkId work) {
		Objects.requireNonNull(reader, "reader");
		return byReader.getOrDefault(reader, Set.of()).contains(Objects.requireNonNull(work, "work"));
	}

	/**
	 * Everyone the world remembers reading {@code work}, ordered by id.
	 *
	 * <p>The canon layer's input: filter these by civilization and a count comes out (§2.5). Sorted
	 * rather than in insertion order, because a caller drawing one of these under a seeded stream
	 * would otherwise get a different reader on either side of a reload (§S5.1).
	 */
	public List<FigureId> readers(WorkId work) {
		Objects.requireNonNull(work, "work");
		List<FigureId> readers = new ArrayList<>(byWork.getOrDefault(work, Set.of()));
		readers.sort(Comparator.comparing(FigureId::uuid));
		return List.copyOf(readers);
	}

	/** How many people have read {@code work}. The canon fold, when the ids are not wanted. */
	public int readerCount(WorkId work) {
		Objects.requireNonNull(work, "work");
		return byWork.getOrDefault(work, Set.of()).size();
	}

	/** Everything {@code reader} has read, ordered by id. What an NPC can recognise, and quote. */
	public List<WorkId> readBy(FigureId reader) {
		Objects.requireNonNull(reader, "reader");
		List<WorkId> works = new ArrayList<>(byReader.getOrDefault(reader, Set.of()));
		works.sort(Comparator.comparing(WorkId::uuid));
		return List.copyOf(works);
	}

	/** How many readerships the world remembers, over every work. */
	public int size() {
		return held.size();
	}

	/** How many works anybody has ever read. */
	public int readWorkCount() {
		return byWork.size();
	}

	/**
	 * Every readership, ordered by work and then reader so an unchanged table always encodes to
	 * identical bytes. Insertion order would make one reload rewrite the file (§S6.2).
	 */
	public List<Readership> entries() {
		List<Readership> entries = new ArrayList<>(held);
		entries.sort(Comparator.comparing((Readership entry) -> entry.work().uuid())
				.thenComparing(entry -> entry.reader().uuid()));
		return List.copyOf(entries);
	}

	/** Files {@code entry} under both indexes, answering whether it was not already held. */
	private boolean index(Readership entry) {
		if (!held.add(entry)) {
			return false;
		}

		byWork.computeIfAbsent(entry.work(), work -> new LinkedHashSet<>()).add(entry.reader());
		byReader.computeIfAbsent(entry.reader(), reader -> new LinkedHashSet<>()).add(entry.work());
		return true;
	}
}
