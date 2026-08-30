package com.dwarfcraft.sim.office;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Pass A: the order the succession pass walks an entity's offices in (§4.1). <b>Least senior
 * first</b> — the throne is filled last.
 *
 * <h2>The direction is counterintuitive and nothing else in the build would notice it</h2>
 *
 * <p>DF's pass insertion-sorts its copy <em>descending</em> on precedence and then walks it forward,
 * and precedence is a number where lower is more senior (§1.3). So the monarch's seat is the last
 * one filled in any pass that has several vacancies, and the natural implementation — sort by
 * precedence, walk forward, seniors first — is wrong in a way that produces a perfectly plausible
 * world.
 *
 * <p><b>What it changes is who spends which draw.</b> Every pick in the cascade is uniform over a
 * pool the previous pick was erased from (§10), so the seat that goes first takes the first draw and
 * every later seat draws from a stream and a pool that both moved. Reversing the order therefore
 * changes who ends up in every seat without changing a single count: the same number of seats are
 * filled, by the same arms, out of the same roster, and no assertion in this tree about totals or
 * about arm shares would move. That is the bond-drift class exactly, which is why the guard for this
 * is a fixture of three offices of known precedence rather than a census that would come out green.
 *
 * <p>The ordering also has nothing to do with the rule that stops a fresh promotee taking a second
 * seat — that is the pool builder rejecting anyone who holds any office (§1.3, §7.4). The two agree
 * on every case this tree can currently produce and only one of them is the reason.
 *
 * <h2>It writes nothing</h2>
 *
 * <p>The entity's declared roster is <em>copied</em> and the copy is sorted. Roster order is
 * load-bearing on its own account — a civilization's first ruler is seated in the office declared
 * last ({@link com.dwarfcraft.sim.race.CivTemplate#lawMakingOffice()}), so a pass that sorted the
 * list in place would reach back and change who founded the world. Nothing here mutates its
 * argument and nothing here is stored: the order is recomputed per pass, from the record and the
 * office table alone.
 *
 * <h2>Ties keep declaration order, and dangling ids are ordered nowhere</h2>
 *
 * <p>The sort is stable, so two offices at one precedence are walked in the order the roster wrote
 * them. That is the only order there is to fall back on — precedence has already said the two are
 * equally senior — and it is reproducible across JVMs, which a hash-ordered or unspecified
 * tie-break would not be.
 *
 * <p>An id no pack ships resolves to an absence, and <b>an absence holds no position on precedence,
 * so it is not sorted anywhere and does not appear</b> (§S3.6.3, {@link Offices#get}). This is the
 * degrading read the rest of the tree makes, and it is not a silent drop of a real office: an office
 * with no entry has no precedence to sort on, no threshold to activate a seat against, and nothing
 * downstream could do anything with it. What keeps that from hiding a typo is the test over the
 * shipped data, not a check here.
 *
 * <h2>Beside the office table rather than beside the pass</h2>
 *
 * <p>The rest of the succession pass belongs in {@code com.dwarfcraft.sim.vacancy}, and this does
 * not: membership of that package is minting rights, because every file added beside {@link
 * com.dwarfcraft.sim.vacancy.Promotion} can build the token that draws a person out of a settlement
 * ({@code MintCallSiteTest}). Pass A is a comparison over the office table that writes nothing and
 * mints nobody, so it is the office table's neighbour and the enumerated door list stays as short as
 * it was.
 */
public final class OfficeOrder {
	/**
	 * Descending on precedence: the least senior office first. The direction is written once, here,
	 * so that the sort and anything that later wants to ask "which seat goes first" cannot disagree.
	 */
	public static final Comparator<Office> LEAST_SENIOR_FIRST =
			Comparator.comparingInt(Office::precedence).reversed();

	private OfficeOrder() {
	}

	/**
	 * The offices {@code declared} names, resolved and ordered least senior first — Pass A's whole
	 * output, and the order Pass B materialises seats in and the residue cascade walks them in
	 * (§4.2, §4.4).
	 *
	 * <p>Universal over whatever declared the roster, which is a civilization's template and a site
	 * government both (§60.2): the pass is one body handed a list of ids, and neither producer gets
	 * an ordering of its own.
	 *
	 * @param declared the entity's offices in declaration order, unmodified by this call
	 * @return a copy, immutable, holding one entry per declared id the office table knows
	 */
	public static List<Office> leastSeniorFirst(List<Identifier> declared, Offices offices) {
		Objects.requireNonNull(declared, "declared");
		Objects.requireNonNull(offices, "offices");

		List<Office> order = new ArrayList<>(declared.size());

		for (Identifier id : declared) {
			offices.get(id).ifPresent(order::add);
		}

		order.sort(LEAST_SENIOR_FIRST);

		return List.copyOf(order);
	}
}
