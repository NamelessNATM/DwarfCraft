package com.dwarfcraft.sim.language;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded language, keyed by id. Immutable; a reload builds a new one rather than mutating this.
 *
 * <p>Unlike the lexicon, an empty table is legal. A language is only ever reached through a name
 * that already names it, and a name whose language is missing renders through the English fallback
 * (§S10.4) — so nothing here is the widest fallback for anything, and refusing to load would take
 * out name rendering over a datapack that simply ships no tongues yet.
 *
 * <p>Ids are sorted before being exposed, for the same reason the lexicon sorts its candidate
 * tables: a random-language pick (§S11.4) over a hash-ordered list would differ between JVMs and
 * break worldgen reproducibility.
 */
public final class Languages {
	public static final Languages EMPTY = new Languages(Map.of());

	private final Map<Identifier, Language> byId;
	private final List<Identifier> ids;
	private final List<Identifier> authored;

	private Languages(Map<Identifier, Language> byId) {
		this.byId = Map.copyOf(byId);

		List<Identifier> sorted = new ArrayList<>(this.byId.keySet());
		sorted.sort(null);
		this.ids = List.copyOf(sorted);
		this.authored = this.ids.stream().filter(id -> !this.byId.get(id).generated()).toList();
	}

	public static Languages of(Map<Identifier, Language> byId) {
		Objects.requireNonNull(byId, "byId");
		return byId.isEmpty() ? EMPTY : new Languages(byId);
	}

	/**
	 * The tongue {@code language} names, or empty if no pack ships it.
	 *
	 * <p><b>This lookup is made afresh every time a name is composed or rendered, and that is
	 * deliberate (§S3.1.2).</b> A race declares a translation token; nothing between the race table
	 * and this call holds a {@link Language}, and nothing stores one — a {@link
	 * com.dwarfcraft.sim.name.Name} carries the token, not the cipher, and a civilization carries
	 * neither. The obvious optimisation is to resolve once at mint and keep the index, which is
	 * exactly the cache that outlives its source: a datapack reload swaps the table underneath it and
	 * every name generated before the reload goes on rendering through a tongue no pack ships any
	 * more. A map lookup per slot is not a cost worth that.
	 */
	public Optional<Language> get(Identifier language) {
		return Optional.ofNullable(byId.get(language));
	}

	/** Every loaded language id, sorted. */
	public List<Identifier> ids() {
		return ids;
	}

	/**
	 * The languages a random pick may return: everything not marked {@code generated}, sorted.
	 *
	 * <p>This is the one place origin is allowed to matter (§S11.4). A world mints a divine tongue
	 * for the pantheons that need one (§S11.2, §S11.3); handing that same tongue back as the mother
	 * language of an ordinary mountain-hall would spend the register the player is learning to
	 * recognise. Every other question — how it renders, how it is stored, how it loads — has the
	 * same answer for both kinds, and any second branch on {@link Language#generated} is a defect.
	 */
	public List<Identifier> authored() {
		return authored;
	}

	/**
	 * A uniformly random authored language, or empty if a pack shipped none. Callers that want a
	 * specific minted tongue name it (§S11.2) rather than hoping a random pick returns it.
	 */
	public Optional<Identifier> randomPick(RandomSource random) {
		Objects.requireNonNull(random, "random");

		return authored.isEmpty()
				? Optional.empty()
				: Optional.of(authored.get(random.nextInt(authored.size())));
	}

	public int size() {
		return byId.size();
	}
}
