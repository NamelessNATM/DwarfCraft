package com.dwarfcraft.sim.profession;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * One villager's profession changing, reduced to the four facts that decide whether it is a
 * workstation claim (§S3.2) — and deliberately nothing else.
 *
 * <p>No entity, no level, no brain: the classification is a pure function, so the rule §S3.3 turns
 * on can be driven over every transition the game produces without a world to run them in. The game
 * side of the hook does the extracting; this does the deciding.
 *
 * <p>An empty profession means jobless. Vanilla spells that {@code minecraft:none}, but nothing here
 * knows the id — a datapack profession is an ordinary present value, and the absence is the absence.
 */
public record ProfessionChange(
		Optional<Identifier> previous,
		Optional<Identifier> taken,
		boolean holdsJobSite,
		boolean adult) {
	public ProfessionChange {
		Objects.requireNonNull(previous, "previous");
		Objects.requireNonNull(taken, "taken");
	}

	/**
	 * Whether this is the one event that mints (§S3.2): a grown, jobless villager standing on a
	 * workstation it has just claimed acquires a profession.
	 *
	 * <p>Each clause excludes a transition that must not mint, and between them they cover
	 * everything §S3.3 names:
	 *
	 * <ul>
	 *   <li>{@code taken} present — losing a job is not taking one, and nothing demotes anyway
	 *       (§S3.5).
	 *   <li>{@code previous} empty — someone who already has a profession is levelling up from
	 *       trade, not claiming. They were minted when they first claimed.
	 *   <li>{@code holdsJobSite} — a profession arriving without a claimed workstation behind it is
	 *       a spawn, a structure, or a cured zombie villager getting its old job back. None of those
	 *       is a claim, and a cure in particular is contact-shaped: minting on it would make figure
	 *       count a function of player traffic, which is exactly the divergence §S3.3 exists for.
	 *   <li>{@code adult} — a newborn is statistical until it grows up and claims something (§S3.2).
	 * </ul>
	 *
	 * <p>Trade, combat, conversation and proximity are absent from this list because they do not
	 * change a profession at all, and so never reach the hook that builds this record.
	 */
	public boolean isWorkstationClaim() {
		return taken.isPresent() && previous.isEmpty() && holdsJobSite && adult;
	}
}
