package com.dwarfcraft.sim.ethics;

import com.mojang.serialization.Codec;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A race template's ethics as its file writes them: trigger id to stance id, raw and unresolved
 * (§S3.1).
 *
 * <p><b>Template-only, and there is no per-entity override.</b> Every civilization of a race shares
 * this block and dereferences it rather than copying it, so two civs of one people cannot disagree
 * about murder. The seven non-canonical writers a census turned up are all out of this registry's
 * scope — five belong to warbands, which mint on a live clock, and two are live-play per-tick
 * toggles. A sparse override field here would be a field nothing writes, which is indistinguishable
 * from a field someone forgot. Whichever of those lands first adds it then.
 *
 * <p><b>Unresolved on purpose.</b> {@link Ethics} is a separate reload listener with no ordering
 * against the race table, so a stance resolved at load would be a guess about which listener ran
 * first. What is checked at load is the token: a trigger or stance that is not a well-formed
 * identifier fails the reload and names the file. What is checked at use is the reference, by
 * {@link #layer}, which is where §E3's completeness over every registered trigger is enforced and
 * where a dangling stance is still attributable to the file that wrote it.
 *
 * <p>Ids are sorted, for the reason every other table here sorts them: the block is walked to build
 * player-facing output, and a hash-ordered walk would name a different trigger first on a different
 * JVM.
 */
public final class EthicBlock {
	public static final Codec<EthicBlock> CODEC =
			Codec.unboundedMap(Identifier.CODEC, Identifier.CODEC)
					.xmap(EthicBlock::of, EthicBlock::asMap);

	private final Map<Identifier, Identifier> stances;
	private final List<Identifier> triggers;

	private EthicBlock(Map<Identifier, Identifier> stances) {
		this.stances = Map.copyOf(stances);

		List<Identifier> sorted = new ArrayList<>(this.stances.keySet());
		sorted.sort(null);
		this.triggers = List.copyOf(sorted);
	}

	public static EthicBlock of(Map<Identifier, Identifier> stances) {
		return new EthicBlock(Objects.requireNonNull(stances, "stances"));
	}

	/** The stance id this template takes on {@code trigger}, unresolved, or empty. */
	public Optional<Identifier> stance(Identifier trigger) {
		return Optional.ofNullable(stances.get(Objects.requireNonNull(trigger, "trigger")));
	}

	/** Every trigger this template speaks to, sorted. */
	public List<Identifier> triggers() {
		return triggers;
	}

	/**
	 * This block as the civilization baseline §E3's chain reads, resolved against {@code ethics}.
	 *
	 * <p>Every reference is resolved here rather than at query time, and the baseline must cover
	 * every registered trigger — both are {@link EthicLayer}'s rules, kept rather than restated.
	 * This is the dereference §S3.1 describes: a civilization holds a template pointer and asks it,
	 * and nothing between the file and the chain holds a second copy that could drift.
	 *
	 * @throws IllegalArgumentException if a trigger or stance is unregistered, or if a trigger the
	 *         pack declares has no stance here
	 */
	public EthicLayer layer(Ethics ethics) {
		return EthicLayer.of(EthicTier.CIV, ethics, stances);
	}

	public int size() {
		return triggers.size();
	}

	public boolean isEmpty() {
		return triggers.isEmpty();
	}

	/** For the codec's encoding direction only. */
	private Map<Identifier, Identifier> asMap() {
		return stances;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof EthicBlock block && stances.equals(block.stances);
	}

	@Override
	public int hashCode() {
		return stances.hashCode();
	}

	@Override
	public String toString() {
		return "EthicBlock[" + triggers.size() + " triggers]";
	}
}
