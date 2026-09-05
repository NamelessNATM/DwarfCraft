package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.id.FigureId;

import java.util.Objects;
import java.util.Optional;

/**
 * The two things that can put somebody in a seat, as the pass body sees them: the declared-rule
 * function the drain runs per queue entry (§6), and the residue cascade the leftovers go through
 * (§7).
 *
 * <h2>Why the body holds them at arm's length</h2>
 *
 * <p>{@link SuccessionPass} is the order the four steps run in and nothing else. It sorts, it
 * materialises, it walks the queue forward, it walks the leftovers, and it installs whatever comes
 * back — and it spends no randomness, reads no roster and mints nobody. <b>Everything that chooses a
 * person is behind this interface</b>, which is what keeps the body out of
 * {@code com.dwarfcraft.sim.vacancy}: membership of that package is minting rights
 * ({@code MintCallSiteTest}), and the pass that decides <em>when</em> a seat is filled has no
 * business being able to mint the person who fills it. The cascade's tier 3 does, and its
 * implementation of this interface is what goes in there.
 *
 * <p>The split is also what makes the drain's contract testable on its own. Whether the queue clears,
 * whether the empty seat is what persists, and whether a departing holder the record cannot produce
 * degrades rather than throws are properties of the walk, and they hold for an arm that fills
 * everything, an arm that fills nothing, and every arm in between.
 *
 * <h2>Both arms may answer with nobody, and that is an outcome rather than a failure</h2>
 *
 * <p>The declared-rule function returns having done nothing for 24 of DF's 30 offices (§1.2), and
 * the cascade's tier 4 is "advance to the next seat" (§7.5). An empty answer leaves the seat vacant,
 * writes nothing at all, and is retried next year — which is a different thing from an exception,
 * and the pair "nothing happened" and "the pass did not run" is one this project keeps having to
 * tell apart.
 */
public interface SeatFill {
	/**
	 * Nobody, from either arm. The whole of {@link #byDeclaredRule} is V6.1's and the whole of
	 * {@link #byCascade} is V7.1–V7.4's, and this is what the body does while it is handed neither.
	 *
	 * <p><b>Not a stub standing in for held work.</b> It is the answer a world with no candidates
	 * gives — every seat stays vacant, every queue entry is still consumed, and every seat is retried
	 * next year — and it is the fixture the drain's own criteria are stated against, because a walk
	 * that clears its queue only when somebody is found is a walk that accumulates in exactly the
	 * years a polity has nobody left.
	 */
	SeatFill NOBODY = new SeatFill() {
		@Override
		public Optional<FigureId> byDeclaredRule(Opening opening, Optional<FigureView> departing) {
			Objects.requireNonNull(opening, "opening");
			Objects.requireNonNull(departing, "departing");

			return Optional.empty();
		}

		@Override
		public Optional<FigureId> byCascade(Opening opening) {
			Objects.requireNonNull(opening, "opening");

			return Optional.empty();
		}

		@Override
		public String toString() {
			return "SeatFill.NOBODY";
		}
	};

	/**
	 * The declared-rule function (§60.4): the heir arm if a departing holder exists and the office
	 * declares hereditary succession, the by-position arm otherwise.
	 *
	 * <p>Run once per queue entry and never over the residue, because the residue's seats are the
	 * ones nothing pushed — a seat nobody has ever held has no departing holder to search from, and
	 * an office whose declared rule has already been asked this pass is not asked twice.
	 *
	 * @param departing who left the seat, resolved. <b>Empty on a seat nobody ever held and empty on
	 *        a figure the record can no longer produce</b>, and the two are deliberately the same
	 *        input: what the heir arm needs is somebody to gather child links from, and a figure the
	 *        ledger has forgotten supplies that no better than a seat that was never sat in. Both
	 *        fall through to the by-position arm (§4.3)
	 * @return the successor, or empty to leave the seat for the residue cascade in this same pass
	 */
	Optional<FigureId> byDeclaredRule(Opening opening, Optional<FigureView> departing);

	/**
	 * The residue cascade (§60.5): the entry gates, then tier 2's roster, tier 3's mint out of a
	 * settlement, and tier 4, which does nothing.
	 *
	 * <p>This is the main road rather than the fallback (§1.2). It is offered every seat still empty
	 * when the drain is done — the ones the drain's arm declined and the ones nothing enqueued alike
	 * — in Pass A's order, least senior first, which is what decides who spends which draw (§10).
	 *
	 * <p><b>Both of DF's per-seat entry gates are already answered before an implementation of this
	 * is called, and V7.1 is where that was established rather than assumed.</b> DF opens the cascade
	 * by testing that the seat is active, rolling the throttle, taking the landed-title detour, and
	 * then choosing tier 1 if the office declares an appointer and tier 2 otherwise (§1.4). Here:
	 *
	 * <ul>
	 *   <li><b>active</b> — asked once, at Pass B's enqueue ({@code SeatScan}), so an inactive seat
	 *       is not on the worklist this is walked over at all; and asked again structurally by
	 *       {@link Opening}, which refuses to be constructed around one. No draw rides on either,
	 *       which is the property §1.4 is about;
	 *   <li><b>the tier choice</b> — <b>there is nothing to branch on</b>. Tier 1 is held on an
	 *       agreement system (§7.1, §9) and its token is not a field {@link Office} carries, so no
	 *       office value in any world this tree can build declares an appointer and the {@code else}
	 *       is not load-bearing <em>here</em>. The loud failure §7.1 asks for sits at the only door
	 *       the token has, which is {@code OfficeLoader}'s held-field refusal: a pack declaring it
	 *       fails the load, naming the tier and the system that closes it, rather than loading into a
	 *       world where that seat is quietly filled by a roster draw nobody promised;
	 *   <li>the throttle roll is declared absent for want of markets (§8.4) and the landed-title
	 *       detour for want of holdable land (§9).
	 * </ul>
	 *
	 * <p>So a cascade bound here opens at tier 2 unconditionally. <b>That is a fact about the build
	 * and not a simplification of DF</b>, and it re-arms with the tier: the day an agreement system
	 * lands, the token becomes a field, this branch becomes real, and the marker test that has been
	 * failing since V7.1 is what says so.
	 *
	 * @return whoever takes the seat, or empty to leave it vacant, unparked and unflagged, for next
	 *         year's pass to retry (§7.5)
	 */
	Optional<FigureId> byCascade(Opening opening);
}
