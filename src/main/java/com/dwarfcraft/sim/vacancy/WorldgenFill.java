package com.dwarfcraft.sim.vacancy;

import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.office.Candidates;
import com.dwarfcraft.sim.office.DeclaredRule;
import com.dwarfcraft.sim.office.Lineage;
import com.dwarfcraft.sim.office.Offices;
import com.dwarfcraft.sim.office.Opening;
import com.dwarfcraft.sim.office.Roster;
import com.dwarfcraft.sim.office.RosterTier;
import com.dwarfcraft.sim.office.SeatFill;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * DF's worldgen fill function, bound: the declared rule for a seat something pushed (§6), and the
 * residue cascade for one nothing did (§7) — tier 2's roster, tier 3's mint, and tier 4.
 *
 * <h2>Tier 4 is the empty answer, and it is written nowhere</h2>
 *
 * <p>§7.5 is "advance to the next seat": no parking list, no flag, no retry counter, no relaxed
 * gate. So {@link #byCascade} hands back whatever tier 3 answered, and when that is an absence the
 * pass installs nothing, the seat stays exactly as it stood, and next year's pass scans it as a
 * vacancy again. <b>There is no tier 4 branch in this file and that is what tier 4 is</b> — a fourth
 * arm returning empty would be the same behaviour with a place for somebody to later hang a flag on.
 *
 * <p>The contrast with DF is deliberate rather than an omission. DF's <em>live-play</em> office
 * router parks a failure in a candidate list and comes back to it; the worldgen pass this is does
 * not, and building the parking structure here would be importing the other function's shape into
 * the one we are actually running.
 *
 * <h2>It lives here because tier 3 mints</h2>
 *
 * <p>Membership of {@code com.dwarfcraft.sim.vacancy} is minting rights ({@code MintCallSiteTest}),
 * and {@link SeatFill} is the seam that keeps {@code SuccessionPass} out of it: the pass decides
 * <em>when</em> a seat is filled and must not be able to mint the person who fills it. This is the
 * implementation of both arms, so this is the side of the seam that has to hold the mint.
 *
 * <h2>The stream is carried rather than passed in</h2>
 *
 * <p>{@link SeatFill} takes no {@link RandomSource} on either arm, because the pass body spends no
 * randomness and holding one would say it might. A fill is built for the year it is stepping and
 * carries that year's stream, which is what makes the seat order of §4.1 decide who spends the first
 * draw (§10): the arms are asked in Pass A's order down one stream, and a fill shared between two
 * entities would interleave them.
 */
public final class WorldgenFill implements SeatFill {
	private final Offices offices;
	private final Candidates candidates;
	private final Lineage lineage;
	private final Races races;
	private final Roster roster;
	private final MintTier mint;
	private final RandomSource random;

	/**
	 * @param offices the office table both arms resolve a rank and a by-position source through
	 * @param candidates how an id becomes somebody the gates and the pool filters can read, shared
	 *        by every arm so a figure resolves the same way whichever one ran
	 * @param lineage the child links, read by the heir arm and by nothing else
	 * @param races what childhood and adulthood are read against
	 * @param roster the entity's own people, tier 2's whole input
	 * @param mint tier 3. A tier built over {@link Holdings#none()} is one that always answers with
	 *        nobody, which is a world with no statistical layer rather than a cascade with three
	 *        tiers
	 * @param random the year's stream, spent only where §10 says
	 */
	public WorldgenFill(Offices offices, Candidates candidates, Lineage lineage, Races races,
			Roster roster, MintTier mint, RandomSource random) {
		this.offices = Objects.requireNonNull(offices, "offices");
		this.candidates = Objects.requireNonNull(candidates, "candidates");
		this.lineage = Objects.requireNonNull(lineage, "lineage");
		this.races = Objects.requireNonNull(races, "races");
		this.roster = Objects.requireNonNull(roster, "roster");
		this.mint = Objects.requireNonNull(mint, "mint");
		this.random = Objects.requireNonNull(random, "random");
	}

	@Override
	public Optional<FigureId> byDeclaredRule(Opening opening, Optional<FigureView> departing) {
		return DeclaredRule.fill(opening, departing, candidates, lineage, races, offices, random);
	}

	/**
	 * Tier 2, then tier 3, then nothing.
	 *
	 * <p>The entry gates are answered before this is called and V7.1 is where that was established:
	 * the seat's active bit is Pass B's, asked at the enqueue and again structurally by
	 * {@link Opening}; no office in any world this tree can build declares an appointer, so tier 1
	 * has nothing to branch on and the loud failure sits at the office loader; and the throttle and
	 * the landed-title detour are declared absent. So the cascade opens at tier 2 unconditionally,
	 * which is a fact about this build rather than a simplification of DF.
	 */
	@Override
	public Optional<FigureId> byCascade(Opening opening) {
		Objects.requireNonNull(opening, "opening");

		Optional<FigureId> member = RosterTier.fill(opening, roster, candidates, races, random);

		if (member.isPresent()) {
			return member;
		}

		// Tier 3's answer, whatever it is. An absence is tier 4 (§7.5) and reaches the pass as the
		// empty install: the seat is left as it stands and the walk moves on to the next one.
		return mint.fill(opening, random);
	}

	@Override
	public String toString() {
		return "WorldgenFill[" + roster + ", " + mint + "]";
	}
}
