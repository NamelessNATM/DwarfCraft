package com.dwarfcraft.sim.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

class NameTest {
	private static final Identifier DWARVISH = id("dwarfcraft:dwarvish");
	private static final Identifier PERSON = id("dwarfcraft:person");

	private static final Name URIST = new Name(DWARVISH, PERSON, List.of(
			new Name.Part(id("dwarfcraft:iron"), id("dwarfcraft:front_compound")),
			new Name.Part(id("dwarfcraft:oath"), id("dwarfcraft:noun"))));

	/**
	 * The done-criterion for §S10.1: adding a text slot to the name tuple fails here rather than
	 * shipping. A baked string is invisible until someone needs a second renderer, by which point
	 * every save on disk carries it — the reference implementation bakes the first name and can
	 * never translate it. Reflection is the check because the mistake is a field, not a call.
	 */
	@Test
	void noSlotOfTheNameTupleCanHoldText() {
		Deque<Class<?>> queue = new ArrayDeque<>(List.of(Name.class));
		Set<Class<?>> seen = new HashSet<>(queue);

		while (!queue.isEmpty()) {
			Class<?> type = queue.pop();

			for (RecordComponent component : type.getRecordComponents()) {
				String slot = type.getSimpleName() + "." + component.getName();

				for (Class<?> used : typesIn(component.getGenericType())) {
					assertTrue(!CharSequence.class.isAssignableFrom(used),
							slot + " holds " + used.getSimpleName() + ": a name is stored as meaning, "
									+ "not as text (§S10.1). Use a concept id and let a renderer "
									+ "produce the text (§S10.2).");

					// Only our own records are part of the tuple; Identifier is an id whose internal
					// strings are the id itself, and descending into it would be a false positive.
					if (used.isRecord() && used.getName().startsWith("com.dwarfcraft.") && seen.add(used)) {
						queue.push(used);
					}
				}
			}
		}

		assertTrue(seen.contains(Name.Part.class), "the walk never reached Name.Part; "
				+ "the check would pass on a tuple it never inspected");
	}

	@Test
	void aNameRoundTripsThroughItsCodec() {
		Tag encoded = Name.CODEC.encodeStart(NbtOps.INSTANCE, URIST).getOrThrow();

		assertEquals(URIST, Name.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());
	}

	@Test
	void aNameWithNoPartsIsRejected() {
		assertThrows(IllegalArgumentException.class, () -> new Name(DWARVISH, PERSON, List.of()));

		Tag partless = Name.CODEC.encodeStart(NbtOps.INSTANCE, URIST).getOrThrow();

		assertTrue(Name.CODEC.parse(NbtOps.INSTANCE, strippedOfParts(partless)).isError(),
				"a name that renders to nothing is a defect, not a value to load (§S10.4)");
	}

	/** Every class mentioned by {@code type}, including type arguments: {@code List<Part>} yields both. */
	private static List<Class<?>> typesIn(Type type) {
		List<Class<?>> types = new ArrayList<>();

		switch (type) {
			case Class<?> raw -> types.add(raw.isArray() ? raw.getComponentType() : raw);
			case ParameterizedType parameterized -> {
				types.addAll(typesIn(parameterized.getRawType()));

				for (Type argument : parameterized.getActualTypeArguments()) {
					types.addAll(typesIn(argument));
				}
			}
			default -> throw new AssertionError("unhandled slot type " + type
					+ "; the check must understand every shape a name slot can take");
		}

		return types;
	}

	private static Tag strippedOfParts(Tag name) {
		return NbtOps.INSTANCE.remove(name, "parts");
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
