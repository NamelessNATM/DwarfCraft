package com.dwarfcraft.client.screen;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.history.FoundingMarker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Turning a player away from a world nobody founded (§S3.2.4, T2.6g).
 *
 * <p><b>Before the server, not after it.</b> A world whose founding was interrupted is refused at the
 * moment it is asked for, while the only thing that has happened is a click: no integrated server has
 * been spun, no session lock taken, nothing loaded. That is what makes this a refusal rather than a
 * complaint — {@code Minecraft.doWorldLoad} has no way out once it is entered, so a server started on
 * a husk and then stopped is a hung game, and the check has to happen on the near side of the door.
 *
 * <p><b>And it says why.</b> §S3.2.4's log line has said "must not be played" since T2.6, to a player
 * who could not see it and had nothing stopping them. What is on screen here is the same sentence
 * where it can be read, with the years the interrupted founding was asked for, so that "this world is
 * gone" arrives as a consequence of something the player did rather than as a save that mysteriously
 * will not open.
 *
 * <p><b>Refusing is the whole of it, deliberately.</b> The two alternatives were considered and both
 * are worse today. Deleting the husk for the player is a directory removed without being asked, on a
 * judgement made by a file this mod wrote — and §S3.2.4 already has a delete, on the path where the
 * player <em>did</em> ask. Re-running the founding would be re-running it against dials the world can
 * no longer produce: the marker records the years, but the sizing that shaped the Skeleton lives in
 * game rules inside a level this screen has deliberately not opened. Both stay open as design calls;
 * neither is needed for the world to be safe, which is what this is for.
 */
public final class UnfoundedWorld {
	private UnfoundedWorld() {
	}

	/** Whether the save called {@code levelId} is a world whose founding never completed. */
	public static boolean refuses(Minecraft client, String levelId) {
		return FoundingMarker.raised(directory(client, levelId));
	}

	/**
	 * Says so, and sends the player back where they came from.
	 *
	 * @param back what the world-open flow was going to do if it could not proceed — the world list
	 *        the player was looking at a moment ago
	 */
	public static void refuse(Minecraft client, String levelId, Runnable back) {
		Path directory = directory(client, levelId);

		DwarfCraft.LOGGER.warn("Refused to open '{}': its founding never completed and it must not be "
				+ "played (§S3.2.4)", levelId);

		client.setScreenAndShow(new AlertScreen(back,
				Component.translatable("dwarfcraft.founding.unfounded.title"),
				message(directory, levelId)));
	}

	/**
	 * The second sentence, as detailed as the marker on disk allows.
	 *
	 * <p><b>Two wordings, because a world refused for a bug is not a world the player put down</b>
	 * (T2.6i). The refusal is identical and the sentence must not be: "interrupted" names something
	 * the player chose, so a defect in the founding — which refuses every world, without a crash —
	 * would arrive as an accusation and send them hunting for what they did. The failure wording says
	 * whose fault it is and where the cause is written.
	 *
	 * <p>An unreadable marker still refuses — {@link FoundingMarker#raised} is the question and
	 * parsing is not — so there is a wording for a world that can say neither how many years it was
	 * asked for nor how it ended. It claims neither: guessing "interrupted" there is the same wrong
	 * accusation, one file corruption further along.
	 */
	// Package-private for the test that reads it against the language file as it really ships: a
	// missing key here renders as "dwarfcraft.founding.unfounded.message.failed" to a player who has
	// just been told their world will not open.
	static Component message(Path directory, String levelId) {
		Optional<FoundingMarker> marker = FoundingMarker.read(directory);

		return marker
				.map(found -> Component.translatable(key(found.outcome()), levelId,
						found.age().preHistoryYears()))
				.orElseGet(() -> Component.translatable(
						"dwarfcraft.founding.unfounded.message.unreadable", levelId));
	}

	private static String key(FoundingMarker.Outcome outcome) {
		return switch (outcome) {
			case INTERRUPTED -> "dwarfcraft.founding.unfounded.message";
			case FAILED -> "dwarfcraft.founding.unfounded.message.failed";
		};
	}

	/**
	 * Where the save lives, by path alone. Not through a {@code LevelStorageAccess}: opening one takes
	 * the session lock this refusal exists to avoid taking.
	 */
	private static Path directory(Minecraft client, String levelId) {
		return client.getLevelSource().getLevelPath(levelId);
	}
}
