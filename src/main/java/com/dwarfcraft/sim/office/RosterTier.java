package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Tier 2 of the residue cascade (§60.5, §7.2, §1.4): the seat goes to somebody on the entity's own
 * roster who is free to take it.
 *
 * <p>The tier the main road runs through. 24 of DF's 30 offices declare no succession token at all,
 * so the declared-rule function answers with nobody and every worldgen fill is the cascade (§1.2) —
 * and with tier 1 held for want of an agreement system (§7.1), this is the first tier a seat of ours
 * can actually be filled from. What it does is build a pool out of the roster, filter it, and take
 * one.
 *
 * <h2>The fast path is the only path, and the predicate is not called</h2>
 *
 * <p>DF's pool builder takes a fast path whenever the office's four allowed/rejected creature and
 * class lists are all empty, <b>and the fast path never calls the eligibility predicate</b> (§1.4).
 * Vanilla declares none of those lists anywhere, so the fast path is what every real world takes and
 * the slow one is a branch nothing enters. It is not built. {@code TheFastPathIsTheOnlyPathTest}
 * carries the census and the re-arming condition: the day a template declares one of the four, the
 * slow path is owed and this tier grows a predicate call it does not have today.
 *
 * <p>So the filters below are <b>the pool builder's own</b>, not {@link CandidateGates}. That is
 * DF's shape rather than a shortcut of ours, and §7.4 is the trap it produces: the "holds no office"
 * filter here and the gate list's precedence rejection agree on every case this tree can currently
 * produce, and they are two rules — one says <em>one seat each</em>, the other says <em>only move
 * up</em>. A candidate holding an office junior to this seat is admitted by the gate list and
 * refused here, which is the shape that separates them, and it is asserted on both sides.
 *
 * <p>Two facts are read the same way the gate list reads them, and they are readings rather than
 * gates: what counts as a religion, and where a people's childhood ends. Those are shared
 * ({@link CandidateGates#isReligion}, the race's own {@code adult_age}) precisely because a fork
 * would let one path crown a child the other refuses.
 *
 * <h2>What the pool asks, and what has nothing to ask with</h2>
 *
 * <p>Alive, adult, holding no office at all, and not a religious profession unless the entity being
 * filled is a religion. Membership is not asked, because the pool <em>is</em> the roster: a figure
 * that reaches this is on it by construction ({@link Roster}).
 *
 * <p>DF also excludes anybody holding a mercenary, slave or prisoner link to the entity. <b>There is
 * no such link to read</b>: {@code EntityLinkKind} ships member and worship, because those are the
 * two the founding writes, and a kind nothing mints is a case every reader handles to say nothing
 * about. The exclusion is declared absent with that census beside it and re-arms on a link kind of
 * one of those three. The ghost bit and the active curse are absent one level further out — no
 * ghosts and no curses exist in this tree at all (§9) — and the same guard says so.
 *
 * <h2>The winner is erased from the pool, and the erasure is the office filter</h2>
 *
 * <p>DF removes the drawn figure from the pool vector so that nobody takes two seats in one pass.
 * Ours is rebuilt per opening off {@link Opening#seats()}, which is the entity's seats <b>as they
 * stand at this point in the pass</b> — so the figure the residue seated two seats ago is holding an
 * office by the time the next seat asks, and the filter that keeps officeholders out is what erases
 * them. One rule doing both jobs rather than a vector and a rule that have to agree; and it is why
 * §4.4 keeps the drain and the residue in one body, since the seat list is what carries the fact
 * across.
 *
 * <h2>The pick spends what §10 says and nothing more</h2>
 *
 * <p>One candidate is taken deterministically and <b>consumes no draw at all</b> — DF's
 * {@code n <= 1} branch never reaching the generator — and more than one is a uniform draw over the
 * pool, never a score, never the first eligible, and never roster order (§2.2). Written the same way
 * as {@link HeirArm#fill} and {@link ByPositionArm#fill} because §11's draw-count parity is one
 * measurement across all three.
 */
public final class RosterTier {
	private RosterTier() {
	}

	/**
	 * Who takes {@code opening} off the entity's roster, or nobody — which advances to tier 3
	 * (§7.3), not to a retry of this one.
	 *
	 * @param roster the entity's people, living and dead. Read for the seat's own entity rather than
	 *        for one the caller names, so a pass cannot be handed the wrong polity's roster
	 * @param candidates how an id becomes a record the filters can read. The arms' seam, so a figure
	 *        resolves the same way in every tier, and an id the world can no longer produce is
	 *        skipped rather than thrown over
	 * @param races what childhood is read against — the people's own {@code adult_age}, which is the
	 *        threshold the gate list and the marriage gate both read
	 * @param random spent only on a pool of more than one (§10.1)
	 */
	public static Optional<FigureId> fill(Opening opening, Roster roster, Candidates candidates,
			Races races, RandomSource random) {
		Objects.requireNonNull(random, "random");

		List<FigureId> pool = pool(opening, roster, candidates, races);

		if (pool.isEmpty()) {
			return Optional.empty();
		}

		// §10.1, and it is the rule rather than a shortcut: a single candidate is taken without
		// touching the stream, so a world with exactly one candidate everywhere spends nothing and
		// §11's parity census can measure the tiers against zero.
		return Optional.of(pool.size() == 1 ? pool.getFirst() : pool.get(random.nextInt(pool.size())));
	}

	/**
	 * Everybody on the entity's roster who may take {@code opening}, in the roster's own order.
	 *
	 * <p>Public because it is the half that is worth reading on its own: the draw is three lines and
	 * the pool is the tier. No {@link Offices} is taken and none is wanted — precedence is the gate
	 * list's rule and this one refuses every officeholder outright, so a tier that could resolve a
	 * rank would be a tier that could start comparing them (§7.4).
	 *
	 * <p>The filters are in no load-bearing order: each reads facts no other reads, and a candidate
	 * failing two is out for both reasons. Holding an office is asked first only because it is the
	 * one question answered without producing the figure at all.
	 */
	public static List<FigureId> pool(Opening opening, Roster roster, Candidates candidates,
			Races races) {
		Objects.requireNonNull(opening, "opening");
		Objects.requireNonNull(roster, "roster");
		Objects.requireNonNull(candidates, "candidates");
		Objects.requireNonNull(races, "races");

		EntityId entity = opening.seat().entity();
		Set<FigureId> seated = seated(opening);
		Set<FigureId> seen = new LinkedHashSet<>();
		List<FigureId> admitted = new ArrayList<>();

		for (FigureId member : roster.membersOf(entity)) {
			// A roster naming somebody twice is one person, and a pool listing them twice is a
			// uniform draw that is not uniform over people (ByPositionArm#pool's reason).
			if (!seen.add(member) || seated.contains(member)) {
				continue;
			}

			candidates.at(member)
					.filter(candidate -> admits(candidate, opening, entity, races))
					.ifPresent(candidate -> admitted.add(candidate.id()));
		}

		return List.copyOf(admitted);
	}

	/**
	 * Whether the roster member themselves — rather than their seats — is free to be drawn.
	 *
	 * <p>Exhaustive without a default, which is the sanctioned form of this branch (§S2.3): a stub
	 * carries no race and no profession, so the two questions that keep children and priests out of
	 * thrones cannot be asked of one at all, and "nothing is known about them" is not a
	 * qualification. It is the same refusal {@link Gate#STRIPPED_RECORD} is, arrived at
	 * independently because this path runs no gate list — and unreachable today for the same reason,
	 * since nothing strips a figure into that shape (§S8.4).
	 */
	private static boolean admits(Candidate candidate, Opening opening, EntityId entity,
			Races races) {
		Optional<Figure> known = switch (candidate.figure()) {
			case Figure record -> Optional.of(record);
			case Tombstone stub -> Optional.empty();
		};

		if (known.isEmpty()) {
			return false;
		}

		Figure figure = known.get();

		// The roster keeps its dead (§1.7 is why it must: six of the eight routes that end a tenure
		// leave everybody alive, so liveness is not what a vacancy is made of) and the pool is of the
		// living. This is the tier's own test, as the heir walk's is its own.
		if (figure.isDead()) {
			return false;
		}

		if (!peopleOf(figure, races, opening).isAdult(figure.ageIn(opening.year()))) {
			return false;
		}

		return !ReligiousProfessions.includes(figure.profession())
				|| CandidateGates.isReligion(entity);
	}

	/**
	 * Everybody sitting in any seat of this entity, read mid-pass — the "holds no office at all"
	 * filter, and the erasure that stops one figure taking two seats in a pass.
	 *
	 * <p>Any office, at any rank, including one the seat being filled would be a promotion from.
	 * That is what makes this a different rule from the precedence rejection rather than a stricter
	 * spelling of it (§7.4), and the difference is invisible in the shipped world because a
	 * promotion is the only way anybody comes to hold two.
	 */
	private static Set<FigureId> seated(Opening opening) {
		Set<FigureId> holders = new LinkedHashSet<>();

		for (Seat seat : opening.seats()) {
			seat.current().ifPresent(holders::add);
		}

		return holders;
	}

	private static Race peopleOf(Figure figure, Races races, Opening opening) {
		return races.get(figure.race()).orElseThrow(() -> new IllegalStateException("roster member "
				+ figure.id().display() + " is of race " + figure.race() + ", which this scope has no "
				+ "entry for in year " + opening.year() + "; the pool reads that people's adulthood "
				+ "threshold, and guessing it seats children in " + opening.office().id()));
	}
}
