package com.dwarfcraft.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * T2.6f: what is on screen for the minute between the abort being accepted and the world being gone.
 *
 * <p>Against the language file as it really ships, for {@code FoundingReadoutTest}'s reason: a
 * missing key renders as {@code dwarfcraft.founding.abandoning.saving} in the middle of a screen the
 * player is stuck on with no console — and this is the screen they are looking at while deciding
 * whether the game has crashed.
 */
class AbandoningWorldTest {
	@BeforeAll
	static void installTheLanguage() {
		ShippedLanguage.install();
	}

	/**
	 * <b>The click landed, and Minecraft is what is taking the time.</b> Both, because the player has
	 * just abandoned a founding that was itself minutes long: without the second sentence the wait
	 * reads as the thing they cancelled carrying on regardless.
	 */
	@Test
	void itSaysTheAbortLandedAndWhoIsTakingTheTime() {
		List<String> lines = read(0L);

		assertEquals(3, lines.size(), lines::toString);
		assertTrue(lines.getFirst().toLowerCase().contains("abandoning"), lines::toString);
		assertTrue(lines.get(1).toLowerCase().contains("saving"),
				() -> "the wait is not attributed to the save: " + lines.get(1));
	}

	/**
	 * <b>And the clock is the part that does the work.</b> Measured at 56 seconds of vanilla chunk
	 * saving with nothing on screen, which is indistinguishable from a hung game — and a player who
	 * kills a hung game here leaves exactly the husk this delete exists to prevent. A number that
	 * moves is the difference.
	 */
	@Test
	void theClockIsOnItAndItMoves() {
		assertTrue(read(0L).get(1).contains("0s"), () -> "no clock at all: " + read(0L));
		assertTrue(read(TimeUnit.SECONDS.toMillis(56)).get(1).contains("56s"),
				() -> "the clock did not follow the wait: " + read(TimeUnit.SECONDS.toMillis(56)));
		assertTrue(read(TimeUnit.SECONDS.toMillis(83)).get(1).contains("1m 23s"),
				() -> "a wait past a minute is not said as one: " + read(TimeUnit.SECONDS.toMillis(83)));
	}

	/**
	 * What happens next is on it too. The whole point of the abort is that the dials come back, and a
	 * player who does not know that is a player weighing "wait" against "lose my settings" again.
	 */
	@Test
	void itSaysWhatComesAfterTheWait() {
		assertTrue(read(0L).getLast().toLowerCase().contains("settings"),
				() -> "the screen does not say the settings survive: " + read(0L));
	}

	private static List<String> read(long elapsedMillis) {
		return AbandoningWorld.lines(elapsedMillis).stream().map(Component::getString).toList();
	}
}
