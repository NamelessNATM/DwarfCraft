package com.dwarfcraft.sim.office;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Set;

/**
 * Which professions are religious ones, for the succession gate that reads them (succession.md
 * §6.2, §7.2).
 *
 * <h2>Why there is a set at all</h2>
 *
 * <p>DF's eligibility predicate refuses a candidate whose profession is prophet, pilgrim or monk
 * unless the entity being filled is a religion. The three are pushed together whenever a
 * civilization has gods and no raws token declares any of them, so the gate is not data-driven
 * there either — it is a list of professions the code names.
 *
 * <p><b>Of the four gates the succession pass runs, this is the one the shipped tree already has an
 * input for</b> (succession.md §2.3): a figure carries a profession, and it comes from two
 * producers. Worldgen writes {@link com.dwarfcraft.sim.quota.ActorDrafts#UNEXPLAINED} for everybody
 * it mints, and {@link com.dwarfcraft.sim.profession.WorkstationHook} writes the villager
 * profession that was actually claimed. Exactly one profession in reach of either is a religious
 * office, and it is the cleric.
 *
 * <h2>An id rather than the profession type</h2>
 *
 * <p>{@code VillagerProfession.CLERIC} is the honest reference and it is not the one written here:
 * that type reaches trade sets, points of interest and sound events on the way in, and this is a
 * pure predicate read by a pass that tests and tools run without a game (the reason
 * {@link com.dwarfcraft.sim.figure.Tombstone.DeathPlace} is not a {@code GlobalPos}). So the id is
 * written out and one test touches the type to pin the two together. A vanilla rename fails that
 * test rather than silently emptying this set, which is the failure worth catching: an empty set is
 * a gate that runs, passes everyone, and looks built.
 *
 * <h2>Here rather than beside the professions, and that is a rule rather than a preference</h2>
 *
 * <p>Membership of {@code com.dwarfcraft.sim.profession} is minting rights — anything in it can
 * build the token {@code FigureLedger.mint} demands — so a file added there is a new way for the
 * world to produce people and {@code MintCallSiteTest} reviews the list. This reads a profession
 * and mints nobody, so it belongs on the reading side. It is one of the succession gates, and it
 * sits with them.
 *
 * <h2>Not a way of saying "is not a priest"</h2>
 *
 * <p>The set grows when something mints a religious profession — a religion system with a priest
 * hierarchy is the re-arming condition, and it is the same one that makes
 * {@link CandidateGates}'s "unless the entity is a religion" branch reachable. Until then the gate
 * is real and narrow: it refuses the one villager who claimed a brewing stand, and it refuses
 * nobody worldgen has ever produced.
 */
public final class ReligiousProfessions {
	/** Vanilla's priest. Asserted against {@code VillagerProfession.CLERIC} by the guard. */
	public static final Identifier CLERIC = Identifier.withDefaultNamespace("cleric");

	private static final Set<Identifier> IDS = Set.of(CLERIC);

	private ReligiousProfessions() {
	}

	/** Every profession that counts as a religious one, and the whole of what the gate reads. */
	public static Set<Identifier> ids() {
		return IDS;
	}

	/** Whether {@code profession} is one of them. */
	public static boolean includes(Identifier profession) {
		return IDS.contains(Objects.requireNonNull(profession, "profession"));
	}
}
