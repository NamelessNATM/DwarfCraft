package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.WorkId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The carrier half of §2.1: what a physical object says about which works it holds.
 *
 * <p>This is the whole of the item's simulation state, and it is deliberately tiny — a list of
 * (work id, volume, damage) entries. Everything a player reads off a book is looked up from the
 * global ledger through those ids, or narrated at display; nothing about the work is copied onto
 * the item.
 *
 * <p><b>Nothing here is a page number.</b> Length is derived from narration (§2.3), so a stored
 * range would be a coordinate into a text that changes length whenever a bank is deepened — the
 * same competing-source-of-truth defect the content ledger fixed by dropping its rolled page count,
 * and worse here, because these ride on items in saves that cannot be enumerated to migrate.
 *
 * <p><b>That is what makes a book survive its origin.</b> The content record is global and always
 * resident (§S6.2), so a book in an inventory resolves after the monastery that wrote it has been
 * evicted, after the region has been dropped and re-derived, and after the last person who
 * remembers the author is a stub. There is no repair pass and no dangling-reference case, because
 * the failure mode is a work that resolves to an absence rather than a book that resolves to a
 * crash.
 *
 * <p>A list rather than a single entry, because §2.1 says one codex binds several works. A plain
 * book is a one-element list, and the two cases are the same code path — a codex is not a special
 * kind of item, it is an item carrying more than one excerpt.
 *
 * <p>The item never stores a copy count, and neither does the ledger: how many copies exist is a
 * query against the copy events (§2.1). A number on the item would drift the moment two books
 * disagreed, and there is nothing here for it to have been copied from.
 */
public record WorkCarrier(List<Excerpt> excerpts) {
	public static final Codec<WorkCarrier> CODEC = Excerpt.CODEC.listOf()
			.validate(WorkCarrier::validate)
			.xmap(WorkCarrier::new, WorkCarrier::excerpts);

	public static final StreamCodec<ByteBuf, WorkCarrier> STREAM_CODEC = Excerpt.STREAM_CODEC
			.apply(ByteBufCodecs.list())
			.map(WorkCarrier::new, WorkCarrier::excerpts);

	public WorkCarrier {
		excerpts = List.copyOf(Objects.requireNonNull(excerpts, "excerpts"));
		validate(excerpts).getOrThrow(IllegalArgumentException::new);
	}

	/** A plain book: one whole volume of one work. */
	public static WorkCarrier of(WorkId work, int volume) {
		return new WorkCarrier(List.of(Excerpt.of(work, volume)));
	}

	/** A book that has lost part of the volume it holds (§2.1). */
	public static WorkCarrier damaged(WorkId work, int volume, Damage damage) {
		return new WorkCarrier(List.of(new Excerpt(work, volume, damage)));
	}

	/** Whether this object holds any of {@code work}. */
	public boolean carries(WorkId work) {
		Objects.requireNonNull(work, "work");

		for (Excerpt excerpt : excerpts) {
			if (excerpt.work().equals(work)) {
				return true;
			}
		}

		return false;
	}

	/**
	 * A book with more than one excerpt on it. Not a different item and not a different component —
	 * the distinction is a count, which is why binding two books together needs no new type.
	 */
	public boolean isCodex() {
		return excerpts.size() > 1;
	}

	private static DataResult<List<Excerpt>> validate(List<Excerpt> excerpts) {
		if (excerpts.isEmpty()) {
			// An item that carries nothing should not be carrying the component: an empty list and
			// an absent component would be two encodings of the same fact, and every reader would
			// have to handle both.
			return DataResult.error(() -> "a carrier with no excerpts carries no work; "
					+ "an item that holds nothing has no carrier component at all");
		}

		Set<Excerpt> seen = new HashSet<>(excerpts.size());

		for (Excerpt excerpt : excerpts) {
			if (!seen.add(excerpt)) {
				// Two different volumes of one work is a legitimate codex. The identical one twice
				// is a binding pass that ran twice, and silently keeping both would print the same
				// volume's narration into the object twice over.
				return DataResult.error(() -> "carrier lists " + excerpt + " twice");
			}
		}

		return DataResult.success(excerpts);
	}

	/**
	 * One work, which volume of it this object is, and what it has lost. The id is a reference
	 * (§S2.1): it may resolve to a work, or to nothing at all if the ledger has never heard of it,
	 * and the item is readable either way.
	 *
	 * <p><b>An ordinal, never a page range.</b> How long a work runs is how much its author had to
	 * say, narrated at display out of their knowledge pool (§2.3), so page numbers are not stable
	 * enough to be an address — a deepened bank moves every one of them. The ordinal is: volume two
	 * is volume two whatever its contents turn out to be this load, and <b>nothing may derive it
	 * from a length</b>, which is why it is the one number here that is stored.
	 */
	public record Excerpt(WorkId work, int volume, Damage damage) {
		/** The first volume, whole — what binding a work that fits in one book produces. */
		public static final int FIRST_VOLUME = 1;

		private static final Codec<Excerpt> CURRENT = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.WORK.fieldOf("work").forGetter(Excerpt::work),
				Codec.intRange(FIRST_VOLUME, Integer.MAX_VALUE).fieldOf("volume")
						.forGetter(Excerpt::volume),
				Damage.CODEC.optionalFieldOf("damage", Damage.NONE).forGetter(Excerpt::damage))
				.apply(instance, Excerpt::new));

		/**
		 * Frozen, and kept forever: an excerpt as written while carriers stored page ranges.
		 *
		 * <p>Unlike a ledger, this rides on items — in inventories, in chests, in shulkers inside
		 * other shulkers, in saves nobody can enumerate to migrate. There is no pass that could
		 * rewrite them all, so this reader does not expire and there is no version after which it
		 * may be deleted.
		 */
		private static final Codec<Excerpt> V1 = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.WORK.fieldOf("work").forGetter(Excerpt::work),
				PageRange.CODEC.fieldOf("pages").forGetter(excerpt -> PageRange.whole(1)))
				.apply(instance, Excerpt::fromRange));

		// Ordered so the current layout is tried first and the old one is the fallback: the two are
		// told apart by "volume" against "pages", and an excerpt has always had exactly one of them.
		public static final Codec<Excerpt> CODEC = Codec.withAlternative(CURRENT, V1);

		public static final StreamCodec<ByteBuf, Excerpt> STREAM_CODEC = StreamCodec.composite(
				SimIdCodecs.WORK_STREAM, Excerpt::work,
				ByteBufCodecs.VAR_INT, Excerpt::volume,
				Damage.STREAM_CODEC, Excerpt::damage,
				Excerpt::new);

		public Excerpt {
			Objects.requireNonNull(work, "work");
			Objects.requireNonNull(damage, "damage");

			if (volume < FIRST_VOLUME) {
				throw new IllegalArgumentException("carrier holds volume " + volume + " of "
						+ work.display() + "; volumes are numbered from one");
			}
		}

		/** An intact volume. */
		public static Excerpt of(WorkId work, int volume) {
			return new Excerpt(work, volume, Damage.NONE);
		}

		/**
		 * An old range read as what it was describing.
		 *
		 * <p>The volume is where the range starts, which is exactly what
		 * {@link Volumes#volumeOfLegacyRange} always derived it to be — so a book that read as volume
		 * two before this change reads as volume two after it, which is the guarantee that matters:
		 * an upgraded item must not become a different volume.
		 *
		 * <p>A range that did not start on a volume boundary was a book missing its front, and is
		 * read as one. A truncated <em>end</em> is not recoverable here and reads as intact: telling
		 * a short last volume from a torn one needs the work's length, this runs inside a codec with
		 * no ledger to ask, and guessing would tear books nobody ever tore.
		 */
		private static Excerpt fromRange(WorkId work, PageRange pages) {
			return new Excerpt(work, Volumes.volumeOfLegacyRange(pages),
					Volumes.startsMidVolume(pages) ? Damage.OPENING : Damage.NONE);
		}

		@Override
		public String toString() {
			return work.display() + " volume " + volume
					+ (damage.isDamaged() ? " (" + damage.getSerializedName() + " lost)" : "");
		}
	}
}
