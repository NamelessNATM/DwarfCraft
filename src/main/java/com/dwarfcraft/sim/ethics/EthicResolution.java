package com.dwarfcraft.sim.ethics;

import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The answer to "what is the position on this act", and the two entry points that produce it (§E2,
 * §E6).
 *
 * <p><b>Two roots, one walk, one set of data.</b> {@link #forFigure} enters the chain at the
 * personal tier and {@link #forJurisdiction} enters it at the culture tier; below that they are the
 * same descent through the same layers. There is no legal table, no second stance enum and no
 * "is this the law" flag on the query — a consumer says which question it is asking by choosing an
 * entry point, and the difference in the answer falls out of where the walk started.
 *
 * <p>Crime, punishment and law root at the jurisdiction; reaction, conversation and plots root at
 * the figure. Jurisdiction-rooted resolution does not read the personal tier at all, which is not
 * an optimisation: a magistrate asking what the law prescribes must get the same answer regardless
 * of who is standing in front of them, and a walk that merely happened to skip an empty personal
 * layer would give a different one the day that figure hardened on theft.
 *
 * <p><b>Nothing here loads and nothing here throws</b> (§E6). Resolution takes a chain and a
 * trigger id: there is no site, no region and no ledger in the signature, so there is nothing for a
 * later "just load it and ask" fallback to attach to. An unregistered trigger, an unstanced one and
 * a chain whose sparse tiers are both empty all answer — with {@link Ethics#notApplicable()} in the
 * first case and the baseline's position in the last. Null arguments are the one exception, and
 * they are a caller bug rather than a state resolution has to represent.
 *
 * <p>Pure, so a per-pass memo keyed on {@code (chain, trigger)} is available to catch-up if
 * profiling ever asks for one — discarded with the pass, never stored (§E6).
 */
public record EthicResolution(Identifier trigger, EthicStance stance, Optional<EthicTier> tier) {
	/** §E6's order, minus nothing: a figure is read by everything above them. */
	private static final List<EthicTier> FIGURE_ROOT =
			List.of(EthicTier.PERSONAL, EthicTier.CULTURE, EthicTier.CIV);

	/** The same chain entered below the personal tier. What an authority prescribes (§E2). */
	private static final List<EthicTier> JURISDICTION_ROOT =
			List.of(EthicTier.CULTURE, EthicTier.CIV);

	public EthicResolution {
		Objects.requireNonNull(trigger, "trigger");
		Objects.requireNonNull(stance, "stance");
		Objects.requireNonNull(tier, "tier");
	}

	/**
	 * What this person thinks of {@code trigger}: personal, then culture, then civ, then
	 * {@code NOT_APPLICABLE}. For reaction, conversation and plots (§E2).
	 */
	public static EthicResolution forFigure(EthicChain chain, Identifier trigger) {
		return walk(chain, trigger, FIGURE_ROOT);
	}

	/**
	 * What this authority prescribes for {@code trigger}: culture, then civ, then
	 * {@code NOT_APPLICABLE}. For crime, punishment and law (§E2). Personal overrides are not read.
	 */
	public static EthicResolution forJurisdiction(EthicChain chain, Identifier trigger) {
		return walk(chain, trigger, JURISDICTION_ROOT);
	}

	/**
	 * Which tier answered, or empty when the chain fell through. Legibility: a command or tooltip
	 * that says "your culture holds this appalling" is a different sentence from one that says "the
	 * law does", and the difference is the only reason resolution reports the tier at all.
	 *
	 * <p>Empty means the trigger is not registered — the baseline is complete over the ones that
	 * are (§E3), so a registered trigger always has an answer from somewhere.
	 */
	@Override
	public Optional<EthicTier> tier() {
		return tier;
	}

	/** Whether the chain had nothing to say and the documented default answered instead. */
	public boolean isDefault() {
		return tier.isEmpty();
	}

	/** Whether the stance is one the law hands down rather than one the street does (§E2). */
	public boolean formalSanction() {
		return stance.formalSanction();
	}

	@Override
	public String toString() {
		return "EthicResolution[" + trigger + " -> " + stance
				+ (tier.isEmpty() ? " (default)" : " from " + tier.get()) + "]";
	}

	private static EthicResolution walk(EthicChain chain, Identifier trigger, List<EthicTier> root) {
		Objects.requireNonNull(chain, "chain");
		Objects.requireNonNull(trigger, "trigger");

		for (EthicTier tier : root) {
			Optional<EthicStance> stance = chain.layer(tier).stance(trigger);

			if (stance.isPresent()) {
				return new EthicResolution(trigger, stance.get(), Optional.of(tier));
			}
		}

		return new EthicResolution(trigger, chain.ethics().notApplicable(), Optional.empty());
	}
}
