package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The stored half of the artifact ledger: every locatable object the world has minted (§2.4).
 *
 * <p>Resident like the content ledger, and for a smaller reason than that one has: this table is
 * the bounded set the belief layer hangs off, so it is smaller than the content ledger by
 * construction and is the thing that keeps beliefs bounded at all.
 *
 * <p>The by-work index is rebuilt from the records rather than written beside them. It answers the
 * only question anyone asks of this table from outside — "is this book findable" — and a persisted
 * second copy of it could disagree with the records on exactly the reload where it mattered.
 *
 * <p>This class holds records and nothing else; {@link ArtifactLedger} owns the operations, because
 * a {@link SavedData} has to be no-arg constructible.
 */
public class ArtifactLedgerData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<ArtifactRecord>> ENTRIES_CODEC =
			ArtifactRecord.CODEC.listOf().validate(ArtifactLedgerData::rejectDuplicates);

	private static final MapCodec<ArtifactLedgerData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("artifacts", List.of()).forGetter(ArtifactLedgerData::entries))
			.apply(instance, ArtifactLedgerData::new));

	public static final SaveFormat<ArtifactLedgerData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<ArtifactLedgerData> CODEC = FORMAT.codec();

	/** Iteration order is never observed; {@link #entries()} sorts so encoding is stable. */
	private final Map<ArtifactId, ArtifactRecord> records = new HashMap<>();

	/** Derived, never written: which artifact proxies a given work, if any. */
	private final Map<WorkId, ArtifactId> byWork = new HashMap<>();

	public ArtifactLedgerData() {
	}

	private ArtifactLedgerData(List<ArtifactRecord> entries) {
		for (ArtifactRecord entry : entries) {
			index(entry);
		}
	}

	/** The record for {@code id}, or a well-formed absence. A map probe, never a load. */
	Optional<ArtifactRecord> find(ArtifactId id) {
		return Optional.ofNullable(records.get(Objects.requireNonNull(id, "id")));
	}

	/** The proxy for {@code work}, or the silence that means it was never proxied (§2.4). */
	Optional<ArtifactRecord> findProxy(WorkId work) {
		return Optional.ofNullable(byWork.get(Objects.requireNonNull(work, "work")))
				.map(records::get);
	}

	boolean contains(ArtifactId id) {
		return records.containsKey(Objects.requireNonNull(id, "id"));
	}

	/** Writes {@code entry}. {@link ArtifactLedger} is what decides an id may be written at all. */
	void put(ArtifactRecord entry) {
		index(entry);
		setDirty();
	}

	/** How many locatable objects the world holds. The bound on the belief layer, as a number. */
	public int size() {
		return records.size();
	}

	/** Every record, ordered by id so an unchanged ledger always encodes to identical bytes. */
	public List<ArtifactRecord> entries() {
		List<ArtifactRecord> entries = new ArrayList<>(records.values());
		entries.sort(Comparator.comparing(entry -> entry.id().uuid()));
		return entries;
	}

	private void index(ArtifactRecord entry) {
		records.put(entry.id(), entry);
		byWork.put(entry.proxies(), entry.id());
	}

	/**
	 * Two records under one id, or two proxies for one work: both are ambiguity the reader would
	 * resolve by file order, and the second is the one that would silently give a book two places
	 * to be. Refuse the save instead.
	 */
	private static DataResult<List<ArtifactRecord>> rejectDuplicates(List<ArtifactRecord> entries) {
		Set<ArtifactId> seenIds = new HashSet<>(entries.size());
		Set<WorkId> seenWorks = new HashSet<>(entries.size());

		for (ArtifactRecord entry : entries) {
			if (!seenIds.add(entry.id())) {
				return DataResult.error(() -> "duplicate artifact record for " + entry.id().display());
			}

			if (!seenWorks.add(entry.proxies())) {
				return DataResult.error(() -> "work " + entry.proxies().display()
						+ " is proxied twice; a locatable object has one place to be");
			}
		}

		return DataResult.success(entries);
	}
}
