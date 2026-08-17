package com.dwarfcraft.client.screen;

import com.dwarfcraft.sim.history.FoundingInProgress;
import com.dwarfcraft.sim.history.RejectReason;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What the loading screen says about the founding it is waiting on (§S3.2.4).
 *
 * <p><b>The information already existed and went only to a log.</b> T2.6 timed every attempt and
 * carried the running total out of the loop, into a file the one person who needs it — a player
 * watching a world being created — cannot open, in the one phase of the game where there is no
 * console. Three facts turn a frozen screen into a wait somebody can reason about: which attempt is
 * running, how long it has been running, and why the last one was thrown away. The third is the one
 * that makes lowering the dial an obvious move rather than a guess.
 *
 * <p>Its own class rather than lines inside the mixin, because a mixin is the worst place in the
 * project to put anything that can be got wrong quietly: this is ordinary code, and
 * {@code FoundingReadoutTest} reads it against the shipped language file.
 */
public final class FoundingReadout {
	private FoundingReadout() {
	}

	/**
	 * The founding, in the two or three lines that go under the progress bar.
	 *
	 * <p>Empty when nothing is being founded, which is every ordinary world load: a world that was
	 * founded on a previous start says nothing here rather than saying it is founding no attempts.
	 */
	public static List<Component> lines(FoundingInProgress.Attempt attempt) {
		List<Component> lines = new ArrayList<>();

		if (attempt == null) {
			return lines;
		}

		// The first attempt is not called "attempt 1". Naming it would tell a player who will never
		// see a second one that a count exists and that theirs might climb, which is a worry the
		// overwhelmingly common case has not earned. It becomes a count when there is a count.
		lines.add(attempt.hasDiscarded()
				? Component.translatable("dwarfcraft.founding.attempt", attempt.index() + 1,
						duration(attempt.elapsedMillis()))
				: Component.translatable("dwarfcraft.founding.elapsed",
						duration(attempt.elapsedMillis())));

		if (attempt.hasDiscarded()) {
			lines.add(Component.translatable("dwarfcraft.founding.discarded", attempt.index(),
					duration(attempt.rejectedMillis())).withStyle(ChatFormatting.GRAY));
		}

		// Why, not just how many. "Attempt 4" is a number to endure; "no site this world could seat a
		// civilization at" is a sentence that says which dial to move.
		for (RejectReason reason : attempt.lastDiscarded()) {
			lines.add(Component.translatable("dwarfcraft.founding.reason",
					Component.translatable(reasonKey(reason))).withStyle(ChatFormatting.YELLOW));
		}

		return lines;
	}

	/**
	 * A reason in the player's language.
	 *
	 * <p>{@link RejectReason#description()} is the operator's sentence and stays in the log where it
	 * is. A screen the player reads goes through the language file like everything else on one, and
	 * the key is derived from the constant so that a fourth reason cannot ship without a string —
	 * {@code FoundingReadoutTest} walks the enum.
	 */
	public static String reasonKey(RejectReason reason) {
		return "dwarfcraft.founding.reason." + reason.name().toLowerCase(Locale.ROOT);
	}

	/**
	 * A wait, as a person would say it: {@code 8s}, {@code 1m 04s}, {@code 12m 30s}.
	 *
	 * <p>Minutes appear because a large founding takes them, and the point of putting a clock on this
	 * screen at all is that four minutes and a hang look identical without one.
	 */
	public static String duration(long millis) {
		long seconds = Math.max(0L, millis) / 1000L;

		return seconds < 60L
				? seconds + "s"
				: seconds / 60L + "m " + String.format(Locale.ROOT, "%02ds", seconds % 60L);
	}
}
