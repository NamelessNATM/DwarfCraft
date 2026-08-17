package com.dwarfcraft.sim.history;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.time.WorldAge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.StringRepresentable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * A world says, on its own disk, that its founding is not finished (§S3.2.4, T2.6g).
 *
 * <h2>Why an emptier husk was not the fix</h2>
 *
 * <p>T2.6e closed every write of ours into an abandoned world and found the limit of that approach:
 * vanilla saves the level on the way down whatever happened during the start, so a level directory
 * that survives a failed delete still holds a {@code level.dat} and whatever founding state reached
 * disk on shutdown — including the captured age, which is the one record that makes an unfounded
 * world look founded. Suppressing that save would need a mixin on the save path and would only make
 * the husk <em>empty</em>. Empty is not the property that matters. <b>The hazard is not that bytes
 * exist; it is that a world nobody founded can be opened and played.</b> So the verdict is persisted
 * instead, and the world refuses.
 *
 * <h2>The ordering, which is the whole design</h2>
 *
 * <p><b>Raised before the founding, dropped on completion — never written by the abort.</b> A marker
 * written where {@link FoundingAborted} is caught could only ever cover a founding that got as far as
 * its own catch block, and the case with no cover at all is the one where nothing of ours runs: the
 * player killing the game during the window §S3.2.4's abort exists for. Recording the <em>interval</em>
 * rather than the outcome is what covers a process that was killed, and it is why the absence of this
 * file — not the presence of some "aborted" flag — is what says a world is playable.
 *
 * <p><b>And why it is a file rather than {@code SavedData}.</b> Two reasons, either sufficient.
 * Saved data reaches disk on the level's save schedule, and the schedule is exactly what a killed
 * process does not honour. And it is readable only through an open level, whereas the one reader that
 * matters runs on the client before any server exists — refusing a world after starting a server on
 * it is not refusing it. So this sits beside {@code level.dat}, is written the moment it is raised,
 * and is read by path alone.
 *
 * <p>Durable enough for the threat it is against: a killed game leaves the bytes with the operating
 * system, which writes them out whether or not the process that asked is still alive. A power cut
 * mid-founding can lose the marker, and can lose {@code level.dat} beside it.
 *
 * <h2>What it does not cover</h2>
 *
 * <p>The operator's founding ({@code PreGeneration}) raises nothing, and must not. That path already
 * solves this by ordering — it writes the world's age <em>last</em>, so a founding interrupted between
 * two slices leaves a world that is simply unfounded and founds again from the beginning. A marker
 * there would refuse a world that is safe to open, which is the opposite of this class's job.
 *
 * <h2>Why it also records which way the founding ended (T2.6i)</h2>
 *
 * <p>The refusal is the same either way — a founding that did not finish did not finish — but the
 * sentence the player reads is not. "Interrupted" describes a choice they made, and a defect in the
 * founding path reaches them through exactly this file: every world refuses, nothing crashes, and the
 * only trace of the real cause is a log they have no reason to open. So the ending is written down
 * where the refusal can read it, and {@link Outcome#FAILED} says the words "not anything you did".
 */
public record FoundingMarker(WorldAge age, Outcome outcome) {
	public static final int DATA_VERSION = 2;

	/**
	 * How the founding this marker belongs to stopped.
	 *
	 * <p>Two states because there are two audiences: a player who put a founding down and wants their
	 * dials back, and a player who was handed a broken world by a bug. Nothing here decides whether to
	 * refuse — {@link #raised} does, and it answers the same for both.
	 */
	public enum Outcome implements StringRepresentable {
		/**
		 * Nothing recorded an ending: what {@link #raise} writes, and what a marker still says if the
		 * process that wrote it never ran another line.
		 *
		 * <p><b>The default is the state that covers the case nothing of ours can write from.</b> A
		 * player killing the game mid-founding, a machine losing power, a player pressing the abort —
		 * all three leave this, and all three are honestly described as an interruption.
		 */
		INTERRUPTED("interrupted"),

		/**
		 * The founding threw something that was not the abort: a bug, and the world is its casualty
		 * rather than its cause.
		 *
		 * <p>Written over the raised marker at the point the throwable is caught, which is the only
		 * moment that knows the difference.
		 */
		FAILED("failed");

		private final String name;

		Outcome(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	/**
	 * Beside {@code level.dat} rather than under {@code data/}: {@code data/} is saved-data's
	 * territory and this is deliberately not saved data. The name carries the mod id because it sits
	 * in a directory vanilla owns.
	 */
	public static final String FILE_NAME = "dwarfcraft_founding.dat";

	/**
	 * Frozen (§S6.5). A marker written before T2.6i is one a build that could only be interrupted
	 * wrote, so that is what it is read as — and it is the reading that describes nothing the player
	 * did not do.
	 */
	private static final MapCodec<FoundingMarker> V1 = RecordCodecBuilder.mapCodec(
			instance -> instance.group(
					WorldAge.CODEC.fieldOf("age").forGetter(FoundingMarker::age))
					.apply(instance, age -> new FoundingMarker(age, Outcome.INTERRUPTED)));

	private static final MapCodec<FoundingMarker> V2 = RecordCodecBuilder.mapCodec(
			instance -> instance.group(
					WorldAge.CODEC.fieldOf("age").forGetter(FoundingMarker::age),
					StringRepresentable.fromEnum(Outcome::values).fieldOf("outcome")
							.forGetter(FoundingMarker::outcome))
					.apply(instance, FoundingMarker::new));

	public static final SaveFormat<FoundingMarker> FORMAT =
			SaveFormat.writing(DATA_VERSION, V2).alsoReading(1, V1).build();

	public static final Codec<FoundingMarker> CODEC = FORMAT.codec();

	public FoundingMarker {
		Objects.requireNonNull(age, "age");
		Objects.requireNonNull(outcome, "outcome");
	}

	/** Where the marker for {@code levelDirectory} lives, whether or not one is there. */
	public static Path file(Path levelDirectory) {
		return levelDirectory.resolve(FILE_NAME);
	}

	/**
	 * Whether {@code levelDirectory} holds a world whose founding never completed.
	 *
	 * <p><b>Existence, not content — and that asymmetry with {@link #read} is deliberate.</b> A
	 * marker written by a build that is newer than this one, or half-written, or corrupt, is still a
	 * founding that was interrupted; a refusal that needed the file to parse would open exactly the
	 * worlds whose records are least trustworthy.
	 */
	public static boolean raised(Path levelDirectory) {
		return Files.isRegularFile(file(levelDirectory));
	}

	/**
	 * Writes down that a founding of {@code age} is starting in {@code levelDirectory}.
	 *
	 * <p><b>A failure is logged and survived, and that is not a shrug.</b> This runs on the server
	 * thread inside {@code SERVER_STARTED}, and the client that started that server is spinning in
	 * {@code Minecraft.doWorldLoad} until {@code isReady()} — a loop with no exit for a server that
	 * dies (which is what {@code MinecraftWorldLoadMixin} documents). Throwing here would turn an
	 * unwritable byte into a permanently hung game. What is lost instead is this world's guard, said
	 * plainly in the log, which is the same exposure every world had before T2.6g.
	 */
	public static void raise(Path levelDirectory, WorldAge age) {
		Path file = file(levelDirectory);

		try {
			write(file, new FoundingMarker(age, Outcome.INTERRUPTED));

			DwarfCraft.LOGGER.info("The founding of this world is under way and {} says so; until it "
					+ "completes, this world will refuse to be opened (§S3.2.4)", file);
		} catch (IOException | RuntimeException failed) {
			DwarfCraft.LOGGER.error("The founding marker {} could not be written, so a founding "
					+ "interrupted from here on will leave a world that opens as if it had been "
					+ "founded (§S3.2.4)", file, failed);
		}
	}

	/**
	 * Writes down that the founding of {@code age} did not stop because anyone asked it to: it threw,
	 * and {@code failure} is what it threw.
	 *
	 * <p><b>The log line here is the point of the method as much as the file is</b> (T2.6i). The
	 * refusal this leaves behind is silent by design — no crash, a world that simply will not open —
	 * so a defect in the founding path has no other trace, and the throwable is logged at the moment
	 * it is caught rather than left for whoever thinks to look.
	 *
	 * <p><b>A failure to record the failure changes nothing about safety.</b> The marker raised before
	 * the years is still standing, so the world is still refused; what is lost is only the wording,
	 * which falls back to the interruption the player did not cause. Written for the same reason
	 * {@link #raise} survives its own failure: this runs on the server thread with a client spinning
	 * on {@code isReady()}, and the original throwable is what deserves to reach the caller.
	 */
	public static void failed(Path levelDirectory, WorldAge age, Throwable failure) {
		Path file = file(levelDirectory);

		DwarfCraft.LOGGER.error("The founding of this world failed — this is a defect in the founding "
				+ "and not a world the player abandoned. The world is not founded and will refuse to "
				+ "open; {} records why (§S3.2.4)", file, failure);

		try {
			write(file, new FoundingMarker(age, Outcome.FAILED));
		} catch (IOException | RuntimeException unwritable) {
			DwarfCraft.LOGGER.error("The founding marker {} could not be updated, so this world will "
					+ "refuse to open as one the player interrupted rather than as one that failed",
					file, unwritable);
		}
	}

	private static void write(Path file, FoundingMarker marker) throws IOException {
		Tag encoded = CODEC.encodeStart(NbtOps.INSTANCE, marker).getOrThrow();

		NbtIo.write((CompoundTag) encoded, file);
	}

	/**
	 * Drops the marker: the founding completed, and this world is a world.
	 *
	 * <p>Called from the one place a founding finishes, and from nowhere a founding stops. A failure
	 * here leaves a founded world refusing to open, so the log says which file to remove — the same
	 * treatment {@code AbandonedCreation} gives its own failed delete, and for the same reason: the
	 * player is owed the name of the thing standing in their way.
	 */
	public static void clear(Path levelDirectory) {
		Path file = file(levelDirectory);

		try {
			if (Files.deleteIfExists(file)) {
				DwarfCraft.LOGGER.info("The founding completed; {} is dropped and this world is open "
						+ "to be played", file);
			}
		} catch (IOException failed) {
			DwarfCraft.LOGGER.error("The founding completed but its marker {} could not be removed. "
					+ "This world is founded and will nonetheless refuse to open until that file is "
					+ "deleted by hand", file, failed);
		}
	}

	/**
	 * What the marker says, for a refusal that can name the years that were asked for.
	 *
	 * <p>Empty when there is no marker <em>and</em> when there is one that cannot be read. Never the
	 * question of whether to refuse — that is {@link #raised} — only of how much can be said about
	 * why.
	 */
	public static Optional<FoundingMarker> read(Path levelDirectory) {
		Path file = file(levelDirectory);

		if (!Files.isRegularFile(file)) {
			return Optional.empty();
		}

		try {
			return CODEC.parse(NbtOps.INSTANCE, NbtIo.read(file))
					.resultOrPartial(error -> DwarfCraft.LOGGER.error(
							"The founding marker {} is there but unreadable ({}); the world it belongs "
									+ "to is refused either way", file, error));
		} catch (IOException | RuntimeException failed) {
			// RuntimeException as well as IOException: a file that is not NBT at all — which is what
			// a process killed mid-write can leave — comes back as a ReportedNbtException rather than
			// as a read failure, and an unreadable marker must not become an unhandled one.
			DwarfCraft.LOGGER.error("The founding marker {} could not be read; the world it belongs "
					+ "to is refused either way", file, failed);
			return Optional.empty();
		}
	}
}
