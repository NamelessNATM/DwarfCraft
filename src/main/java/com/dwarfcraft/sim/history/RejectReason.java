package com.dwarfcraft.sim.history;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * The three ways a founding can fail at world scale (§S3.2.4), each of which the player's
 * {@link RejectPolicy} answers with Reject or Ignore.
 *
 * <h2>A reason is not an error</h2>
 *
 * <p>All three are legal outcomes of a legal world. A founding that raises one has finished
 * correctly and produced a world the player may not want — which is why the answer is a setting and
 * not a branch, and why nothing in here throws.
 *
 * <h2>Re-rolling can only fix what the seed decides</h2>
 *
 * <p>{@link #rerollable} is the difference between a reason a different attempt might not raise and
 * a reason every attempt raises identically, and it exists because Reject means <em>regenerate</em>:
 * a Reject on a reason the seed does not decide is a loop that runs forever at the cost of a whole
 * founding per turn. {@link FoundingAttempts} reads it and refuses that loop out loud.
 *
 * <p>The split is not a judgement call. Terrain is a function of the seed, so a world with nowhere
 * to seat a civilization is this world's problem. The other two are functions of the loaded data
 * packs — which templates ship, which peoples they name — and are the same on every attempt from the
 * first to the ten-thousandth.
 */
public enum RejectReason {
	/**
	 * Nowhere to put them: the placement loop gave up with the dial unspent and a pool that still
	 * had pairs to deal (§S3.2.3's stall).
	 *
	 * <p><b>The one reason a re-roll can fix</b>, because the sites a civilization can be founded at
	 * are the seed's.
	 */
	NO_PLACEMENT_LOCATIONS("no site this world could seat a civilization at", true),

	/**
	 * Nobody to put there: no (template, people) pair exists at all, so the pool refills empty and
	 * the first cycle is the barren one.
	 *
	 * <p>The loaded packs' answer, not the seed's — either no template ships a civilization block or
	 * every one of them names peoples the registry does not have (T2.4b).
	 */
	NO_ENTITY_DEFINITIONS("no template/people pairing a civilization could be founded from", false),

	/**
	 * Nobody the player could be: no founded civilization is one a player figure can bind to.
	 *
	 * <p><b>Built as a slot, and unreachable by construction</b> — see
	 * {@link #raisedBy} for what that means and why it is not the same as absent.
	 */
	NO_CONTROLLABLE_ENTITY("no civilization a player figure could be bound to", false);

	private final String description;
	private final boolean rerollable;

	RejectReason(String description, boolean rerollable) {
		this.description = description;
		this.rerollable = rerollable;
	}

	/**
	 * Whether another attempt at the same world seed could fail to raise this — whether the reason is
	 * the seed's or the data's.
	 */
	public boolean rerollable() {
		return rerollable;
	}

	/** What the reason says, in the words a log line or a menu tooltip needs. */
	public String description() {
		return description;
	}

	/**
	 * Whether a founding could have <em>demanded</em> a controllable civilization, which is what the
	 * third reason is raised against.
	 *
	 * <p><b>False, and that is the whole of the deferral.</b> Player figure binding is out of this
	 * entry (§S3, Deferred), so no path exists that needs a civilization a player could be bound to;
	 * a reason raised against a demand nobody makes would reject every world ever generated, on the
	 * default toggle, before anyone had written the code that could satisfy it.
	 *
	 * <p><b>Why the slot is built now rather than then.</b> Everything downstream of the reason — the
	 * toggle, the default, the re-roll, the Ignore log — is identical for all three, and retrofitting
	 * a third reason into a policy that had shipped with two means changing a persisted setting's
	 * shape rather than turning a constant. The reason exists, is answerable, and is handled; what it
	 * has no source of is a demand.
	 */
	private static final boolean PLAYER_BINDING_DEMANDS_A_CONTROLLABLE_CIV = false;

	/**
	 * Which reasons a finished placement raises — the bridge from §S3.2.3's report to §S3.2.4's
	 * toggle, written once here so that the mint's caller (§S3.3) does not invent a second reading of
	 * the same report.
	 *
	 * <p><b>A founding that seated its dial raises nothing</b>, and that includes a dial of zero: a
	 * world asked for no civilizations succeeded at having none, whatever the pool held.
	 *
	 * <p><b>The two reachable reasons are told apart by the pool and not by the loop</b>, because
	 * from inside the loop they are the same observation — a cycle that placed nothing. The
	 * difference is whether there was anything to place: a pool with no candidate pairs never had a
	 * civilization to seat, and a pool with pairs it could not seat has terrain the world does not
	 * have. Only the second is worth another attempt, which is exactly what {@link #rerollable}
	 * carries.
	 *
	 * <p><b>Quota exhaustion is not a third case here.</b> Every template spending its quota also
	 * ends in a barren cycle, and it reads as {@link #NO_PLACEMENT_LOCATIONS} — which is unreachable
	 * rather than wrong: the dial's ceiling is <em>derived</em> from the quota
	 * ({@code CivilizationCount.MAX} = {@code QUOTA} × the shipped templates), so a world cannot ask
	 * for more than the quotas can supply. A pack that ships a fourth template moves that ceiling and
	 * this stays true; one that turns the quota down below the ceiling breaks the derivation, not
	 * this reading of it.
	 *
	 * @param pool the pool the founding drew from, after it ran
	 * @param report what the founding placed (§S3.2.3)
	 */
	public static Set<RejectReason> raisedBy(PlacementPool pool, CivPlacement.Report report) {
		Objects.requireNonNull(pool, "pool");
		Objects.requireNonNull(report, "report");

		Set<RejectReason> raised = EnumSet.noneOf(RejectReason.class);

		if (report.stalled()) {
			raised.add(pool.candidates().isEmpty() ? NO_ENTITY_DEFINITIONS : NO_PLACEMENT_LOCATIONS);
		}

		// The third reason's slot, and it is reached only when something asks for a civilization the
		// player could be. Nothing does yet, so this arm is unreachable by construction — not
		// omitted, and not a stub that silently answers "fine": flipping the constant is the whole of
		// wiring it up, and everything below this line already handles what it would raise.
		if (PLAYER_BINDING_DEMANDS_A_CONTROLLABLE_CIV && report.placed().isEmpty()) {
			raised.add(NO_CONTROLLABLE_ENTITY);
		}

		return raised;
	}
}
