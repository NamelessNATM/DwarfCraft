package com.dwarfcraft.sim.profession;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Who a live villager is in the simulation's terms, worked out at the moment they claim a
 * workstation.
 *
 * <p>The hook knows <em>that</em> a claim happened; this knows <em>whose</em> claim it was. Turning
 * a villager into a draft needs the site their headcount comes out of, their race, a name, a birth
 * year and a stable id — none of which live in the entity, and all of which are region-scoped facts
 * the live bridge has yet to grow. That work is not this task's, so it sits behind this interface
 * rather than being guessed at inside the trigger.
 *
 * <p><b>Currently unimplemented, deliberately.</b> {@link #forLevel} returns {@link #UNRESOLVED},
 * which resolves nobody, so a live claim today is detected, classified and then dropped — the mint
 * stays the mint, and no half-invented identity reaches the ledger. Wiring the real resolver is a
 * one-line change here, and the rest of the path is already in place and tested.
 *
 * <p>Two contracts an implementation must honour, because the trigger depends on them:
 *
 * <ul>
 *   <li>The {@link FigureDraft}'s id must be <em>derived</em> from the person, not allocated, and
 *       must be the same id every time that person claims. Minting is one-shot per person (§S3.5)
 *       and the ledger enforces that by id; a fresh id per claim would mint the same villager twice
 *       and debit their site twice with it.
 *   <li>The origin site must be one whose pool actually holds someone of that race. The debit is
 *       what produces the figure, so a wrong site does not mis-attribute a mint — it refuses it.
 * </ul>
 */
public interface ClaimantResolver {
	/**
	 * The resolver for {@code level}. Returns {@link #UNRESOLVED} until the live bridge exists;
	 * callers must not treat an empty resolution as an error.
	 */
	static ClaimantResolver forLevel(ServerLevel level) {
		Objects.requireNonNull(level, "level");
		return UNRESOLVED;
	}

	/**
	 * The resolver that knows nobody. Not a failure mode: a villager the simulation has no record of
	 * is a villager it has no record of, and dropping the claim leaves them statistical.
	 */
	ClaimantResolver UNRESOLVED = (level, villager, workstation, profession) -> Optional.empty();

	/**
	 * Who claimed {@code workstation}, or an absence if the simulation cannot say.
	 *
	 * <p>Takes the villager's uuid rather than the entity (§S2.1) — nothing here may cache an
	 * {@link net.minecraft.world.entity.Entity} — and the workstation as a {@link GlobalPos}, since
	 * a job site is a position in a named dimension and not a bare {@link net.minecraft.core.BlockPos}.
	 */
	Optional<Claimant> resolve(ServerLevel level, UUID villager, GlobalPos workstation,
			Identifier profession);

	/**
	 * A resolved person and the site that pays for them. The pairing is the same one
	 * {@link ProfessionTaken} carries, for the same reason (§S3.4): a claimant without an origin
	 * would be a figure the mint could install for free.
	 */
	record Claimant(SiteId origin, FigureDraft draft) {
		public Claimant {
			Objects.requireNonNull(origin, "origin");
			Objects.requireNonNull(draft, "draft");
		}
	}
}
