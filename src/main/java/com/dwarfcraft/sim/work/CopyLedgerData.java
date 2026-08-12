package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The world's copy log: every act of copying, in the order it happened, forever (§2.1, §2.4).
 *
 * <p><b>Append-only, and that is the design rather than an implementation detail.</b> Nothing here
 * updates an event and nothing removes one, so the count of copies of a work is a fold over the log
 * and cannot drift from what happened. The alternative — a number on the content record — is the
 * defect §2.1 names: it would disagree with the log the first time a copy was made in a region that
 * was later dropped, and there would be no way to tell which of the two was right.
 *
 * <p><b>The by-work index is derived, never written.</b> It answers the only question anyone asks of
 * this table — how many, and which — and a persisted second copy of it could disagree with the
 * events on exactly the reload where it mattered. Same discipline as the artifact ledger's proxy
 * index.
 *
 * <p><b>Cheap to keep resident.</b> An event is two ids, an int and an optional id; a work's whole
 * history of being wanted is a handful of them, and a region that ran three centuries contributes
 * one per site-year it chose to copy. It is the smallest of the resident stores and the only one
 * that grows monotonically with simulated time, which is what §1.9 signed up for when it said events
 * are never pruned.
 *
 * <p>This class holds events and nothing else; {@link CopyLedger} owns the operations, because a
 * {@link SavedData} has to be no-arg constructible.
 */
public class CopyLedgerData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final MapCodec<CopyLedgerData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			CopyEvent.CODEC.listOf().optionalFieldOf("copies", List.of())
					.forGetter(CopyLedgerData::events))
			.apply(instance, CopyLedgerData::new));

	public static final SaveFormat<CopyLedgerData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<CopyLedgerData> CODEC = FORMAT.codec();

	/**
	 * The log, in the order it was written. Not sorted on the way out, unlike the record stores: this
	 * is a sequence rather than a set, appending never reorders it, and an unchanged log therefore
	 * already encodes to identical bytes.
	 */
	private final List<CopyEvent> log = new ArrayList<>();

	/** Derived, never written: the events of one work, which is what the count is a fold over. */
	private final Map<WorkId, List<CopyEvent>> byWork = new HashMap<>();

	/**
	 * Derived, never written: the events at one place, which is what a ruin's books are a fold over
	 * (§2.4).
	 *
	 * <p>A copy stays where it was made — that is what the per-site holdings during a pass mean and
	 * what makes a work travel — so the log already says which books are in which building, and a
	 * shelf list stored anywhere else would be a second answer to it. The index is here rather than
	 * in the distribution pass because a realisation folding the world's whole copy log to find one
	 * ruin's shelf would grow with simulated time.
	 */
	private final Map<SiteId, List<CopyEvent>> bySite = new HashMap<>();

	/**
	 * Derived, never written: the anonymous events already held, so a region committed twice does not
	 * double its own history (see {@link CopyLedger#install}). Only the anonymous ones — two
	 * identical <em>signed</em> events are one scribe copying the same work twice in a year, which is
	 * two copies and not a mistake.
	 */
	private final Set<CopyEvent> anonymous = new HashSet<>();

	public CopyLedgerData() {
	}

	private CopyLedgerData(List<CopyEvent> events) {
		for (CopyEvent event : events) {
			index(event);
		}
	}

	/** Appends {@code event}. {@link CopyLedger} is what decides an event may be written at all. */
	void append(CopyEvent event) {
		index(event);
		setDirty();
	}

	/** Whether this exact anonymous event is already logged. False for anything signed. */
	boolean holdsAnonymous(CopyEvent event) {
		return anonymous.contains(Objects.requireNonNull(event, "event"));
	}

	/** Every copy of {@code work} that was ever made, oldest first. Empty for a work nobody copied. */
	List<CopyEvent> of(WorkId work) {
		return List.copyOf(byWork.getOrDefault(Objects.requireNonNull(work, "work"), List.of()));
	}

	/** Every copy made at {@code site}, oldest first. Empty for a place that copied nothing. */
	List<CopyEvent> at(SiteId site) {
		return List.copyOf(bySite.getOrDefault(Objects.requireNonNull(site, "site"), List.of()));
	}

	/** How many copy events name {@code work}. One less than how many copies exist (§2.1). */
	int count(WorkId work) {
		return byWork.getOrDefault(Objects.requireNonNull(work, "work"), List.of()).size();
	}

	/** How many acts of copying the world remembers. */
	public int size() {
		return log.size();
	}

	/** How many distinct works anybody ever wanted a second copy of. */
	public int workCount() {
		return byWork.size();
	}

	/** The whole log, oldest first. */
	public List<CopyEvent> events() {
		return List.copyOf(log);
	}

	private void index(CopyEvent event) {
		log.add(event);
		byWork.computeIfAbsent(event.work(), work -> new ArrayList<>()).add(event);
		bySite.computeIfAbsent(event.site(), site -> new ArrayList<>()).add(event);

		if (event.scribe().isEmpty()) {
			anonymous.add(event);
		}
	}
}
