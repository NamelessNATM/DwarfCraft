package com.dwarfcraft.sim.gene;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every gene one figure carries, mixed once when they were born and stored with them (§6, §D3).
 *
 * <p><b>Stored rather than derived, unlike personality, sex, orientation and the death year.</b>
 * Those are functions of identity alone and cost a hash to answer. A gene is a function of ancestry,
 * so deriving one is not a computation but a walk up a line — and the line is deliberately lossy.
 * Six of every seven figures a region generates are dropped by the notability cut, so a walk that
 * reaches an ancestor whose own parents were never committed stops there and rolls fresh: a face
 * that changes because of what a filter happened to keep. Storage depends on nothing.
 *
 * <p><b>What is stored is the answer, not the inputs.</b> Reading a figure's genes is a map lookup
 * on a record the ledger already holds. Nothing resolves a parent, so nothing loads a region to
 * render a face, and a figure whose parents were tombstoned centuries ago still has one.
 *
 * <p><b>Keyed by trait id, so an empty genome is the ordinary case and not a missing one.</b> Every
 * shipped race declares no traits (§D1), so every figure minted today carries an empty genome and
 * the field costs nothing on disk. A pack that adds a trait leaves every existing figure's existing
 * genes alone — they are keyed, not positional — and their descendants inherit the new trait from
 * whatever those parents rolled, which is nothing, so it rolls for them once and is inherited from
 * there.
 *
 * <p>Entries encode as a list sorted by trait id rather than as a map, for the reason every other
 * table in the mod does: an unchanged figure must always encode to identical bytes, and a map codec
 * emits whatever order the hash gave it.
 */
public final class Genome {
	/** No genes: what every figure of every shipped race carries, and a legal thing to carry. */
	public static final Genome EMPTY = new Genome(Map.of());

	public static final Codec<Genome> CODEC = Entry.CODEC.listOf()
			.flatXmap(Genome::fromEntries, Genome::toEntries);

	private final Map<Identifier, Gene> byTrait;

	private Genome(Map<Identifier, Gene> byTrait) {
		this.byTrait = Map.copyOf(byTrait);
	}

	public static Genome of(Map<Identifier, Gene> byTrait) {
		Objects.requireNonNull(byTrait, "byTrait");
		return byTrait.isEmpty() ? EMPTY : new Genome(byTrait);
	}

	/**
	 * The gene this figure carries for {@code traitId}, or empty.
	 *
	 * <p>Absent is an ordinary answer with two ordinary causes: their people does not declare the
	 * trait, or they were born before it was declared. Neither is an error and neither is repaired —
	 * a figure is not re-genned because a datapack changed, so a consumer reading a trait its subject
	 * has no gene for renders what it renders for a race that has none.
	 */
	public Optional<Gene> get(Identifier traitId) {
		return Optional.ofNullable(byTrait.get(Objects.requireNonNull(traitId, "traitId")));
	}

	/** Every trait this figure carries a gene for, keyed as stored. */
	public Map<Identifier, Gene> asMap() {
		return byTrait;
	}

	public int size() {
		return byTrait.size();
	}

	public boolean isEmpty() {
		return byTrait.isEmpty();
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Genome genome && byTrait.equals(genome.byTrait);
	}

	@Override
	public int hashCode() {
		return byTrait.hashCode();
	}

	@Override
	public String toString() {
		if (byTrait.isEmpty()) {
			return "Genome[]";
		}

		Map<Identifier, Gene> sorted = new LinkedHashMap<>();

		for (Entry entry : toStableEntries()) {
			sorted.put(entry.trait(), new Gene(entry.expressed(), entry.carried()));
		}

		return "Genome" + sorted;
	}

	private static DataResult<Genome> fromEntries(List<Entry> entries) {
		Map<Identifier, Gene> byTrait = new HashMap<>(entries.size());

		for (Entry entry : entries) {
			if (!inBand(entry.expressed()) || !inBand(entry.carried())) {
				// Refused rather than clamped: a gene is an unsigned byte everywhere it is produced,
				// so a value outside that band was not written by this mod and guessing what it meant
				// would install a face nobody rolled.
				return DataResult.error(() -> "gene " + entry.expressed() + "/" + entry.carried()
						+ " for trait " + entry.trait() + " is outside 0.." + Trait.MAX_VALUE);
			}

			Gene gene = new Gene(entry.expressed(), entry.carried());

			if (byTrait.putIfAbsent(entry.trait(), gene) != null) {
				// Which of the two the figure shows would depend on file order, and a face that
				// depends on file order is the thing storing genes was supposed to end.
				return DataResult.error(() -> "figure carries two genes for trait " + entry.trait());
			}
		}

		return DataResult.success(of(byTrait));
	}

	private static boolean inBand(int value) {
		return value >= 0 && value <= Trait.MAX_VALUE;
	}

	private static DataResult<List<Entry>> toEntries(Genome genome) {
		return DataResult.success(genome.toStableEntries());
	}

	private List<Entry> toStableEntries() {
		List<Entry> entries = new ArrayList<>(byTrait.size());

		byTrait.forEach((trait, gene) ->
				entries.add(new Entry(trait, gene.expressed(), gene.carried())));
		entries.sort((left, right) -> left.trait().compareTo(right.trait()));
		return Collections.unmodifiableList(entries);
	}

	/**
	 * One trait's gene, as written: the two slots side by side, which is the shape DF stores its
	 * appearance and colour genes in whatever the trait does with them.
	 *
	 * <p>Raw ints rather than a {@link Gene}, because a {@code Gene} refuses a value outside the byte
	 * band by throwing, and a decoder that throws takes the world down instead of reporting a bad
	 * save. {@link #fromEntries} does that check and returns it as a failure.
	 */
	private record Entry(Identifier trait, int expressed, int carried) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("trait").forGetter(Entry::trait),
				Codec.INT.fieldOf("expressed").forGetter(Entry::expressed),
				Codec.INT.fieldOf("carried").forGetter(Entry::carried))
				.apply(instance, Entry::new));
	}
}
