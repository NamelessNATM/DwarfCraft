package com.dwarfcraft.sim.name;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Every loaded {@link NameType}, keyed by its id: §S10.7's grammar table. Immutable; a reload builds
 * a new one.
 *
 * <p>Not to be confused with {@link Grammar}, which is the other table naming reads — that one is
 * keyed by part-of-speech tag and says how to <em>say</em> a slot. This one is keyed by name type
 * and says which slots a name of that kind gets in the first place. §S10.7's two independent ids are
 * two independent tables.
 *
 * <p><b>An undeclared name type throws rather than widening.</b> {@link Grammar} widens an unknown
 * tag to a standalone noun because a saved name outlives the pack that tagged it and still has to
 * render. Nothing here is read at render time: this table is consulted when a name is
 * <em>composed</em>, so an unknown id is a caller asking for a kind of name no pack defines, and the
 * quiet answer — fall back to class A — would compose bare compounds for regions forever without a
 * symptom (§S10.4 widens fallbacks; it does not invent rates).
 */
public final class NameGrammar {
	private final Map<Identifier, NameType> byType;
	private final List<Identifier> types;

	private NameGrammar(Map<Identifier, NameType> byType) {
		this.byType = Map.copyOf(byType);

		List<Identifier> sorted = new ArrayList<>(this.byType.keySet());
		sorted.sort(null);
		this.types = List.copyOf(sorted);
	}

	/**
	 * The table for {@code byType}.
	 *
	 * @throws IllegalArgumentException if it is empty. Every figure is minted with a name, so a
	 *         world that declares no name types is one that can name nobody — a failure worth having
	 *         at load rather than at the first founding.
	 */
	public static NameGrammar of(Map<Identifier, NameType> byType) {
		Objects.requireNonNull(byType, "byType");

		if (byType.isEmpty()) {
			throw new IllegalArgumentException("no name types loaded; a world with an empty grammar "
					+ "table can compose no names at all (§S10.7)");
		}

		return new NameGrammar(byType);
	}

	/**
	 * The row for {@code nameType}.
	 *
	 * @throws IllegalArgumentException if no pack declares it. See the class note on why this does
	 *         not widen.
	 */
	public NameType of(Identifier nameType) {
		NameType row = byType.get(Objects.requireNonNull(nameType, "nameType"));

		if (row == null) {
			throw new IllegalArgumentException(nameType + " is not a declared name type; declared: "
					+ types);
		}

		return row;
	}

	public boolean defines(Identifier nameType) {
		return byType.containsKey(nameType);
	}

	/** Every declared name type, sorted, so the same world reads the same on any JVM. */
	public List<Identifier> types() {
		return types;
	}

	public int size() {
		return byType.size();
	}
}
