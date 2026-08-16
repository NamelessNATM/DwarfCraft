package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The stored half of the conception queue: every booking the sweep has made and no pass has
 * honoured yet (§4.3).
 *
 * <p><b>Always-loaded, for the reason the marriage queue is (§S6.2).</b> A booking is a fact about
 * two people in an evictable region, honoured by a later pass — one held in the region that made it
 * would be dropped the moment that region was evicted, and the birth would simply never happen with
 * nothing anywhere saying so.
 *
 * <p><b>Small by construction.</b> A site books at most its own quota in a year, and every row is
 * drained by the pass after the one that made it. The store is a year of bookings, not a history of
 * them: what records a birth is the parentage link (§5.2), and this row is gone before that is
 * written.
 *
 * <p>This class holds records and nothing else; {@link ConceptionQueue} owns the operations,
 * because a {@link SavedData} has to be no-arg constructible.
 */
public class ConceptionQueueData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<Conception>> ENTRIES_CODEC =
			Conception.CODEC.listOf().validate(ConceptionQueueData::rejectDuplicates);

	private static final MapCodec<ConceptionQueueData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ENTRIES_CODEC.optionalFieldOf("booked", List.of()).forGetter(ConceptionQueueData::entries))
			.apply(instance, ConceptionQueueData::new));

	public static final SaveFormat<ConceptionQueueData> FORMAT =
			SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<ConceptionQueueData> CODEC = FORMAT.codec();

	/** Insertion-ordered so a session's own reads are stable; {@link #entries()} sorts for the file. */
	private final Map<FigureId, Conception> bookings = new LinkedHashMap<>();

	public ConceptionQueueData() {
	}

	private ConceptionQueueData(List<Conception> entries) {
		for (Conception booking : entries) {
			bookings.putIfAbsent(booking.mother(), booking);
		}
	}

	/** Whether this mother is already booked. The question the sweep's idempotence turns on. */
	boolean contains(FigureId mother) {
		return bookings.containsKey(Objects.requireNonNull(mother, "mother"));
	}

	/** Writes {@code booking}. {@link ConceptionQueue} is what decides it may be written at all. */
	void put(Conception booking) {
		bookings.putIfAbsent(booking.mother(), booking);
		setDirty();
	}

	/**
	 * Forgets a booking, and answers whether there was one. A booking is spent by the pass it was
	 * owed to, conceived or not (§4.3).
	 */
	boolean remove(FigureId mother) {
		if (bookings.remove(Objects.requireNonNull(mother, "mother")) == null) {
			return false;
		}

		setDirty();
		return true;
	}

	/** How many bookings are waiting. */
	public int size() {
		return bookings.size();
	}

	/** Every booking, in a fixed order so an unchanged queue always encodes to identical bytes. */
	public List<Conception> entries() {
		List<Conception> entries = new ArrayList<>(bookings.values());
		entries.sort(Comparator.comparing(booking -> booking.mother().uuid()));
		return entries;
	}

	/**
	 * Two rows for one mother is unrecoverable ambiguity: which father survives would depend on file
	 * order, and both rows would be drained as two pregnancies at once.
	 */
	private static DataResult<List<Conception>> rejectDuplicates(List<Conception> entries) {
		Set<FigureId> seen = new HashSet<>(entries.size());

		for (Conception booking : entries) {
			if (!seen.add(booking.mother())) {
				return DataResult.error(() -> "duplicate booked conception for " + booking);
			}
		}

		return DataResult.success(entries);
	}
}
