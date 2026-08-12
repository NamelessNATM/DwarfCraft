package com.dwarfcraft.sim.save;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Read every format ever written; write only the current one (§S6.5).
 *
 * <p>A save format is a set of readers keyed by version and exactly one writer. Loading dispatches
 * on the {@code dataVersion} in the file; saving always uses the current layout and stamps the
 * current version. An old world therefore upgrades by being played — the first save after the
 * update writes the new layout — with no migration tool, no user action, and no version branch
 * anywhere in the writer.
 *
 * <p>The one-writer rule is structural here: {@link Builder#alsoReading} takes readers only, and
 * the version stamped on output is a constant of the format rather than a function of the value.
 * There is no way to express "write v1 in this case", which is the mistake this class exists to
 * prevent.
 *
 * <p>The cost is a reader that can never be deleted. Carrying one is cheap; carrying nine is a
 * decision to make deliberately, so {@link #readableVersions()} is exposed for debug output rather
 * than hidden.
 *
 * <h2>Adding a version</h2>
 * Keep the old {@link MapCodec} exactly as it was, map its output onto the new type, and register
 * it as a reader while the new layout becomes the writer:
 * <pre>{@code
 * private static final MapCodec<Thing> V1 = RecordCodecBuilder.mapCodec(...);  // frozen, forever
 * private static final MapCodec<Thing> V2 = RecordCodecBuilder.mapCodec(...);
 *
 * public static final SaveFormat<Thing> FORMAT = SaveFormat.writing(2, V2)
 *         .alsoReading(1, V1)
 *         .build();
 * }</pre>
 * A frozen reader must never be edited to track a refactor of the record it produces. Adapt it with
 * {@code xmap} instead: the bytes it parses are already on players' disks and cannot change.
 */
public final class SaveFormat<T> {
	/** The field every format stamps. Frozen: changing it makes every existing save unreadable. */
	public static final String VERSION_KEY = "dataVersion";

	private final int writeVersion;
	private final Map<Integer, MapCodec<? extends T>> readers;
	private final Codec<T> codec;

	private SaveFormat(int writeVersion, Map<Integer, MapCodec<? extends T>> readers) {
		this.writeVersion = writeVersion;
		this.readers = Map.copyOf(readers);
		this.codec = Codec.INT.partialDispatch(VERSION_KEY,
				value -> DataResult.success(writeVersion),
				this::readerFor);
	}

	/** Starts a format whose current layout is {@code codec}, written as version {@code version}. */
	public static <T> Builder<T> writing(int version, MapCodec<T> codec) {
		return new Builder<>(version, codec);
	}

	/**
	 * The codec to persist with. Decoding accepts any registered version; encoding always produces
	 * {@link #writeVersion()}.
	 */
	public Codec<T> codec() {
		return codec;
	}

	public int writeVersion() {
		return writeVersion;
	}

	/** Every version this build can load, ascending. Includes {@link #writeVersion()}. */
	public List<Integer> readableVersions() {
		List<Integer> versions = new ArrayList<>(readers.keySet());
		versions.sort(null);
		return versions;
	}

	private DataResult<MapCodec<? extends T>> readerFor(int version) {
		MapCodec<? extends T> reader = readers.get(version);

		return reader != null
				? DataResult.success(reader)
				: DataResult.error(() -> "unsupported " + VERSION_KEY + " " + version
						+ "; this build reads " + readableVersions() + " and writes " + writeVersion
						+ (version > writeVersion
								? " (the world was last opened by a newer build)"
								: " (its reader was deleted, which §S6.5 forbids)"));
	}

	public static final class Builder<T> {
		private final int writeVersion;
		private final Map<Integer, MapCodec<? extends T>> readers = new HashMap<>();

		private Builder(int writeVersion, MapCodec<T> writer) {
			if (writeVersion < 1) {
				throw new IllegalArgumentException("version must be at least 1, got " + writeVersion);
			}

			this.writeVersion = writeVersion;
			readers.put(writeVersion, Objects.requireNonNull(writer, "writer"));
		}

		/**
		 * Registers the frozen reader for an older layout. Its version must be below the current
		 * one: a reader at or above the write version would mean two codecs claiming the layout
		 * being written, and the file would decode differently depending on which one won.
		 */
		public Builder<T> alsoReading(int version, MapCodec<? extends T> reader) {
			Objects.requireNonNull(reader, "reader");

			if (version >= writeVersion) {
				throw new IllegalArgumentException("reader version " + version + " is not older than "
						+ "the written version " + writeVersion + "; exactly one codec writes");
			}

			if (version < 1) {
				throw new IllegalArgumentException("version must be at least 1, got " + version);
			}

			if (readers.putIfAbsent(version, reader) != null) {
				throw new IllegalArgumentException("two readers registered for version " + version);
			}

			return this;
		}

		public SaveFormat<T> build() {
			return new SaveFormat<>(writeVersion, readers);
		}
	}
}
