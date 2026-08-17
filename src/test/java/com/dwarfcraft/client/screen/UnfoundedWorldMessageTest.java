package com.dwarfcraft.client.screen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.history.FoundingMarker;
import com.dwarfcraft.sim.time.WorldAge;

import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * T2.6i: what a refused world tells the player about why it is refused.
 *
 * <p>The refusal itself is T2.6g's and is the same for every world that did not finish founding.
 * What is asserted here is the sentence, because the sentence is the whole difference between a
 * player who knows they pressed abort and a player looking for the thing they did wrong — which is
 * what a bug in the founding would otherwise turn into, silently, on every world they create.
 *
 * <p>Against the language file as it really ships, for {@code FoundingReadoutTest}'s reason: a
 * missing key does not crash, it renders as its own name on the screen the player is stuck on.
 */
class UnfoundedWorldMessageTest {
	private static final WorldAge AGE = WorldAge.clamping(500);

	@BeforeAll
	static void installTheLanguage() {
		ShippedLanguage.install();
	}

	@Test
	void anInterruptedFoundingSaysItWasInterrupted(@TempDir Path level) {
		FoundingMarker.raise(level, AGE);

		String message = rendered(level);

		assertTrue(message.contains("interrupted"), message);
		assertTrue(message.contains("500"), "the years the interrupted founding was asked for: "
				+ message);
	}

	/**
	 * <b>The line this task exists for.</b> A founding that threw is not a world anybody put down,
	 * and the player is owed both halves of that: that it failed, and that the failure is not theirs.
	 */
	@Test
	void aFailedFoundingSaysItFailedAndThatItIsNotThePlayersDoing(@TempDir Path level) {
		FoundingMarker.raise(level, AGE);
		FoundingMarker.failed(level, AGE, new IllegalStateException("a defect in the founding"));

		String message = rendered(level);

		assertTrue(message.contains("failed"), message);
		assertTrue(message.contains("not anything you did"), message);
		assertFalse(message.contains("interrupted"),
				"a world broken by a bug is described as something the player chose: " + message);
	}

	/** Two endings, two sentences — and a shipped language file that has both. */
	@Test
	void theTwoEndingsDoNotReadTheSame(@TempDir Path interrupted, @TempDir Path failed) {
		FoundingMarker.raise(interrupted, AGE);
		FoundingMarker.raise(failed, AGE);
		FoundingMarker.failed(failed, AGE, new IllegalStateException("a defect in the founding"));

		assertNotEquals(rendered(interrupted), rendered(failed));

		assertFalse(rendered(failed).contains("dwarfcraft.founding"),
				"the failure wording has no entry in the shipped language file");
	}

	/**
	 * A marker too damaged to say how it ended claims neither. Guessing "interrupted" there is the
	 * same accusation the failure wording exists to avoid, one file corruption further along.
	 */
	@Test
	void aMarkerThatCannotBeReadBlamesNobody(@TempDir Path level) throws IOException {
		Files.writeString(FoundingMarker.file(level), "not nbt, and not half of it either");

		String message = rendered(level);

		assertFalse(message.contains("interrupted"), message);
		assertFalse(message.contains("dwarfcraft.founding"), message);
		assertTrue(message.contains("never finished"), message);
	}

	private static String rendered(Path level) {
		Component message = UnfoundedWorld.message(level, "New World");

		return message.getString();
	}
}
