package com.dwarfcraft.client.screen;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.WorldStem;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelStorageSource;

import java.io.IOException;
import java.util.Optional;

/**
 * Taking a world creation back (§S3.2.4): stop the server that was founding, delete the world it was
 * founding, and put the player back on the screen they set the dials on with the dials still on it.
 *
 * <h2>Why there is no vanilla path to copy</h2>
 *
 * <p>Because vanilla has nothing that takes this long. {@code Minecraft.doWorldLoad} starts the
 * integrated server and then spins the client thread until {@code isReady()}, and there is no other
 * way out of that loop — no cancel, no timeout, no escape key, and in 26.2 the loop does not poll
 * window events at all, so nothing the player does with the mouse or keyboard is even delivered. For
 * a world that starts in a second and a half that is a reasonable design. For a founding that runs
 * five hundred years across every civilized region, and which §S3.2.4 may re-roll from the top for
 * as long as the terrain refuses to seat anybody, it is a hang the player has to kill the game to
 * escape. The abort is therefore three separate things — pump the input, leave the loop, and undo
 * what the loop had already set up — and this is the third.
 *
 * <p><b>The world is deleted, and that is the point rather than a side effect.</b> What is on disk
 * at this moment is a level directory the create-world screen made seconds ago, holding a
 * {@code level.dat} of exactly the settings the player is on their way back to change, and an age
 * captured over years that did not all run. It is not a world; it is the wreck of the act being
 * cancelled. Leaving it would put an unplayable entry in the saves list and take the name the player
 * is about to re-use.
 *
 * <p><b>Nothing here decides anything about the simulation.</b> The founding stopped itself, on the
 * server, when it saw the abort at a year boundary. This only clears up after it.
 */
public final class AbandonedCreation {
	private AbandonedCreation() {
	}

	/**
	 * Says what is happening, before anything that blocks.
	 *
	 * <p>Separate from {@link #unwind} and called first, because stopping the server takes as long
	 * as it takes and the client thread is what does the waiting. Everything in {@code unwind}
	 * happens with no frame drawn between its start and its end, so a screen set inside it would
	 * appear only once it was no longer true. This one is set while the client thread can still get
	 * back to its own loop and draw it.
	 */
	public static void announce(Minecraft client) {
		client.gui.setScreen(
				new GenericMessageScreen(Component.translatable("dwarfcraft.founding.abandoning")));
	}

	/**
	 * Halts {@code server}, deletes the level it was founding, and opens the world-creation screen
	 * with {@code stem}'s settings and {@code rules} restored.
	 *
	 * <p>Runs on the client thread, immediately after it has been let out of {@code doWorldLoad}, and
	 * blocks it while the server stops — which is what the player is being shown a message for. The
	 * caller has already cleared the client's own handles on the server; everything below this line
	 * is disk and screens.
	 *
	 * @param access the level the aborted creation opened. Already closed by the server's shutdown by
	 *        the time it is deleted, which is why the delete goes through a fresh access.
	 * @param rules the pending game rules {@code doWorldLoad} was handed — where all four sizing
	 *        dials live, and the reason this returns the player anywhere at all rather than to the
	 *        title screen
	 */
	public static void unwind(Minecraft client, IntegratedServer server,
			LevelStorageSource.LevelStorageAccess access, WorldStem stem,
			Optional<GameRules> rules) {
		// Blocking, because everything after it needs the level's files closed and its session lock
		// released. The founding notices the abort at its next year boundary — milliseconds — and
		// throws out of itself; this waits for that and for the ordinary shutdown of a world nobody
		// ever joined.
		server.halt(true);

		delete(client, access);
		reopen(client, stem, rules);
	}

	/**
	 * Removes the level directory the abandoned creation made.
	 *
	 * <p>Through a fresh access rather than the one that was passed in: {@code stopServer} closes the
	 * server's access on its way out, and deleting needs a live session lock. This is how vanilla's
	 * own world-deletion works, on the same class.
	 *
	 * <p>A failure here is logged and survived. The player is going back to the creation screen
	 * either way, and a directory that could not be removed is a stray save rather than a reason to
	 * strand them.
	 */
	private static void delete(Minecraft client, LevelStorageSource.LevelStorageAccess access) {
		String levelId = access.getLevelId();

		try (LevelStorageSource.LevelStorageAccess fresh =
				client.getLevelSource().createAccess(levelId)) {
			fresh.deleteLevel();
			DwarfCraft.LOGGER.info("The abandoned world '{}' is deleted; it was never founded "
					+ "(§S3.2.4)", levelId);
		} catch (IOException failed) {
			DwarfCraft.LOGGER.error("The abandoned world '{}' could not be deleted. It is a partly "
					+ "founded world and must not be played; delete it by hand", levelId, failed);
		}
	}

	/**
	 * Opens the world-creation screen on the settings the abandoned world was going to be made with.
	 *
	 * <p><b>This is what the abort is <em>for</em>.</b> Sending the player to the title screen would
	 * make abandoning a founding cost them the seed, the name, the world type and the four sizing
	 * dials — so the choice would be between waiting out a hang and losing the settings that caused
	 * it, and nobody would abort. Vanilla's own Re-Create path takes a level's settings back into the
	 * creation screen, and that is exactly the shape needed here.
	 *
	 * <p>Game rules are set separately because {@code createFromExisting} does not carry them: in
	 * 26.2 the rules a new world is made with travel beside the level settings, as the
	 * {@code Optional<GameRules>} {@code doWorldLoad} takes, and that optional is where the world
	 * size, density, pre-history years and civilization count are.
	 *
	 * <p>If any of it fails the player still gets a screen. Losing the dials is bad; being left
	 * looking at nothing is worse.
	 */
	private static void reopen(Minecraft client, WorldStem stem, Optional<GameRules> rules) {
		try {
			LevelSettings settings = stem.worldDataAndGenSettings().data().getLevelSettings();

			CreateWorldScreen screen = CreateWorldScreen.createFromExisting(client,
					() -> client.setScreenAndShow(new TitleScreen()), settings,
					new WorldCreationContext(stem.worldDataAndGenSettings().genSettings(),
							stem.registries(), stem.dataPackResources(), settings.dataConfiguration()),
					null);

			rules.ifPresent(screen.getUiState()::setGameRules);
			client.setScreenAndShow(screen);
		} catch (RuntimeException failed) {
			DwarfCraft.LOGGER.error("The world-creation screen could not be reopened after the "
					+ "founding was abandoned; the settings are lost", failed);
			client.setScreenAndShow(new TitleScreen());
		}
	}
}
