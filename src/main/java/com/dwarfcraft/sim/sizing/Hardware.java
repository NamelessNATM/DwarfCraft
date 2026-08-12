package com.dwarfcraft.sim.sizing;

import com.dwarfcraft.sim.region.RegionGenerationPool;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * What this machine has, as far as founding a world is concerned.
 *
 * <p><b>Heap is the primary signal.</b> The global ledgers are always-resident (§S6.2), so a world's
 * whole population is in memory for as long as it is open, and heap is the thing figures actually
 * compete for. It is also the signal that stays honest on rented hardware: a VPS reports the host's
 * core count and the host's disk, but {@code Runtime.maxMemory()} reports the JVM's own ceiling,
 * which is what the mod is really bounded by.
 *
 * <p><b>Cores are a secondary cap and nothing more.</b> They bound the generation worker pool,
 * which is already capped at {@link RegionGenerationPool#MAX_WORKERS} for tick-budget reasons — so
 * on any machine with four usable cores this reads exactly the same as on a machine with sixty-four.
 * It is detected so the number can go in a bug report, not so it can move a recommendation.
 *
 * <p><b>Nothing here blocks anything.</b> {@link Feasibility} warns. A player who wants a world
 * their machine will struggle with is allowed to have it, told what they are asking for.
 */
public record Hardware(long maxHeapBytes, int processors, int usableWorkers, long usableDiskBytes) {
	/** Reported when the saves directory cannot be interrogated. Disk is then not judged at all. */
	public static final long UNKNOWN_DISK = -1L;

	/**
	 * This machine, with {@code savesDirectory} the folder the world would be written into.
	 *
	 * <p>The path is asked for rather than assumed because the answer differs between a client's
	 * saves folder and a server's world directory, and the whole point of the disk number is that it
	 * is the space on the volume the world will actually land on.
	 */
	public static Hardware detect(Path savesDirectory) {
		int processors = Runtime.getRuntime().availableProcessors();

		return new Hardware(
				Runtime.getRuntime().maxMemory(),
				processors,
				Math.clamp(processors - 1, 1, RegionGenerationPool.MAX_WORKERS),
				usableSpace(savesDirectory));
	}

	/**
	 * Usable space on the volume holding {@code directory}, walking up to the first parent that
	 * exists — the saves folder is created when the world is, so at menu time it usually is not
	 * there yet and its parent is what the answer depends on anyway.
	 *
	 * <p>Failure is {@link #UNKNOWN_DISK} rather than an exception or a zero: a sandbox that refuses
	 * to answer must not read as a full disk, and it must not stop the menu from opening.
	 */
	private static long usableSpace(Path directory) {
		for (Path path = directory.toAbsolutePath(); path != null; path = path.getParent()) {
			if (Files.exists(path)) {
				try {
					return Files.getFileStore(path).getUsableSpace();
				} catch (IOException | SecurityException failed) {
					return UNKNOWN_DISK;
				}
			}
		}

		return UNKNOWN_DISK;
	}

	/** Whether the disk figure means anything. */
	public boolean knowsDisk() {
		return usableDiskBytes != UNKNOWN_DISK;
	}

	/**
	 * One line, for the menu and for the bug report template. Every detected number, so that a
	 * report of "founding took forever" arrives with the machine it took forever on.
	 */
	public String describe() {
		return String.format(Locale.ROOT, "%s heap, %d cores (%d generation workers), %s free disk",
				SizingEstimate.bytesToString(maxHeapBytes), processors, usableWorkers,
				knowsDisk() ? SizingEstimate.bytesToString(usableDiskBytes) : "unknown");
	}
}
