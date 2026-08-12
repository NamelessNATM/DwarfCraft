package com.dwarfcraft.sim.recall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.ShippedKnowledge;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * What the event shape loader refuses (§2.3).
 *
 * <p>Every refusal here exists because <b>a vaguer account is a legal state in this layer</b>. A
 * slot that quietly stopped existing produces prose that names one fewer person, and prose that
 * names one fewer person is exactly what a half-informed author is supposed to write — so nothing
 * downstream can ever tell a typo from the design, and the file that made it is the last place it
 * can be caught.
 */
class EventShapeLoaderTest {
	@TempDir
	Path root;

	/** The shipped types, and every gate on them resolving against the shipped tree. */
	@Test
	void theShippedShapesLoadAndTheirGatesAreRealFlags() {
		EventShapes shapes = ShippedEventShapes.load();
		KnowledgeFlags flags = ShippedKnowledge.load();

		assertTrue(shapes.ids().contains(Identifier.parse("dwarfcraft:battle")));
		assertEquals(shapes.ids().stream().sorted().toList(), shapes.ids(), "ids are sorted");

		for (Identifier type : shapes.ids()) {
			EventShape shape = shapes.shape(type).orElseThrow();

			assertFalse(shape.slots().isEmpty(), type + " declares no slots at all");

			for (EventShape.Slot slot : shape.slots()) {
				slot.requires().ifPresent(gate -> assertTrue(flags.flag(gate).isPresent(),
						type + " gates [" + slot.token() + "] behind " + gate
								+ ", which the shipped tree does not declare"));
			}
		}
	}

	/**
	 * The refusal that matters most: a gate nobody declares is a slot no teller can ever speak, and
	 * it reads exactly like a slot the banks were deliberately written without.
	 */
	@Test
	void aGateNoPackDeclaresIsRefused() {
		write("thing.json", """
				{"roles": [{"token": "FOE", "requires": "dwarfcraft:history/lineage/no_such_flag"}]}""");

		assertTrue(assertThrows(IllegalStateException.class, this::load).getMessage()
				.contains("no_such_flag"));
	}

	/** A field the entry does not declare is a typo, and a typo here loses a slot in silence. */
	@Test
	void anUnknownFieldIsRefused() {
		write("thing.json", """
				{"slots": [{"token": "FOE"}]}""");

		assertTrue(assertThrows(IllegalStateException.class, this::load).getMessage()
				.contains("slots"));
	}

	/** A slot shadowing the shared vocabulary would make one authored line mean two things. */
	@Test
	void aSlotShadowingTheSharedVocabularyIsRefused() {
		write("thing.json", """
				{"roles": [{"token": "ADJ"}]}""");

		assertTrue(assertThrows(IllegalStateException.class, this::load).getMessage()
				.contains("event_shape/thing.json"),
				"the refusal must name the file somebody has to go and fix");
	}

	/** Lowercase reaches no slot: the substituter only recognises {@code [TOKEN]}. */
	@Test
	void aSlotThatIsNotATokenNameIsRefused() {
		write("thing.json", """
				{"roles": [{"token": "foe"}]}""");

		assertThrows(IllegalStateException.class, this::load);
	}

	/** Two declarations of one slot cannot say which gate was meant. */
	@Test
	void aSlotDeclaredTwiceIsRefused() {
		write("thing.json", """
				{"roles": [{"token": "FOE"}, {"token": "FOE"}]}""");

		assertThrows(IllegalStateException.class, this::load);
	}

	/**
	 * An empty table is legal, unlike the loaders that hard-fail on one: every account binds nothing
	 * and the banks' slot-free lines still tell the event. A thinner world, not a broken one.
	 */
	@Test
	void aPackWithNoShapesLoadsEmpty() {
		write("ignored.txt", "not a shape");

		assertEquals(0, ShippedEventShapes.load(List.of(root)).size());
	}

	private EventShapes load() {
		return ShippedEventShapes.load(List.of(TestPacks.SHIPPED, root));
	}

	private void write(String file, String contents) {
		try {
			Path target = root.resolve("data/dwarfcraft/dwarfcraft/event_shape").resolve(file);
			Files.createDirectories(target.getParent());
			Files.writeString(target, contents);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
