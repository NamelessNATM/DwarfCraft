package com.dwarfcraft.sim.history;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * The two ways a founding can fail at world scale (§S3.2.4), each of which the player's
 * {@link RejectPolicy} answers with Reject or Ignore.
 *
 * <h2>A reason is not an error</h2>
 *
 * <p>Both are legal outcomes of a legal world. A founding that raises one has finished correctly and
 * produced a world the player may not want — which is why the answer is a setting and not a branch,
 * and why nothing in here throws.
 *
 * <h2>Re-rolling can only fix what the seed decides, and nothing here is the seed's any more</h2>
 *
 * <p>{@link #rerollable} is the difference between a reason a different attempt might not raise and
 * a reason every attempt raises identically, and it exists because Reject means <em>regenerate</em>:
 * a Reject on a reason the seed does not decide is a loop that runs forever at the cost of a whole
 * founding per turn. {@link FoundingAttempts} reads it and refuses that loop out loud.
 *
 * <p><b>{@code NO_PLACEMENT_LOCATIONS} was the one re-rollable reason and it is deleted rather than
 * kept.</b> It said <em>no site this world could seat a civilization at</em>, and it was raisable
 * only because our seat pool dealt each civilized region to at most one civilization. That
 * exclusivity was ours: DF quarters a crowded region's score instead of excluding anybody, so a world
 * seats its dial however small it is ({@link CivSeats}). Replacing the hard exclusion with a soft
 * penalty removed the state the reason described, and a reason kept alive past the mechanism it named
 * is a toggle the player can set that decides nothing.
 *
 * <p>So <b>every remaining reason is the loaded packs' rather than the seed's</b> — which templates
 * ship, which peoples they name — and is the same on every attempt from the first to the
 * ten-thousandth. The re-roll machinery stays: {@link #rerollable} is what refuses a Reject that
 * cannot converge, and it does that job by answering false for everything until a reason the seed
 * decides exists again.
 */
public enum RejectReason {
	/**
	 * Nobody to put there: the pool refilled empty, so the founding gave up with the dial unspent
	 * (§S3.2.3's stall).
	 *
	 * <p>The loaded packs' answer, not the seed's, and it covers both ways the pool can come back
	 * empty. Either no template ships a civilization block or every one of them names peoples the
	 * registry does not have (T2.4b) — or every template that could found one has spent its placement
	 * quota, which is unreachable at the shipped value and reachable by turning it down
	 * ({@link PlacementPool#QUOTA}). <b>Both are the same observation and neither is re-rollable</b>:
	 * a different attempt draws from the same tables against the same quotas.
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
	 * <p><b>A stall has two readings again, and only one of them is a reason.</b> It used to be two —
	 * a pool with no candidate pairs never had a civilization to seat, and a pool with pairs it could
	 * not seat had terrain the world did not have — and F1.2 retired the second along with the
	 * exclusive seat pool. F1.4 brought it back from the other end: a template declares the biomes its
	 * people will found in, and a people whose founding biomes do not occur anywhere in the civilized
	 * extent is refused by every region it is offered. So {@link CivPlacement.Report#cause} is what is
	 * read here rather than {@code stalled()}, and the two arms part company:
	 *
	 * <ul>
	 * <li>{@link ShortfallCause#NO_CANDIDATE_PEOPLES} is the packs' doing — no pairing was left to
	 * draw, whether none ever existed or every quota is spent — and that is this reason.
	 * <li>{@link ShortfallCause#NOWHERE_TO_STAND} is the world's, and it raises <b>nothing</b>. It is
	 * neither the packs' nor re-rollable in any sense we can act on: our seed is the player's and our
	 * terrain is Minecraft's, so there is no other world to go and get (D19). Raising a reason for it
	 * would put the shipped Reject default in front of a legal world and refuse it out loud, on
	 * behalf of a toggle that could not fix it. The world proceeds short and says so — which is what
	 * {@link FoundingOutcome} is for.
	 * </ul>
	 *
	 * <p>The pool stays a parameter rather than being dropped, because the next reason to land is
	 * likelier to read it than not.
	 *
	 * @param pool the pool the founding drew from, after it ran
	 * @param report what the founding placed (§S3.2.3)
	 */
	public static Set<RejectReason> raisedBy(PlacementPool pool, CivPlacement.Report report) {
		Objects.requireNonNull(pool, "pool");
		Objects.requireNonNull(report, "report");

		Set<RejectReason> raised = EnumSet.noneOf(RejectReason.class);

		if (report.cause() == ShortfallCause.NO_CANDIDATE_PEOPLES) {
			raised.add(NO_ENTITY_DEFINITIONS);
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
