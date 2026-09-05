package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.site.SiteData;

import java.util.List;
import java.util.Objects;

/**
 * {@code CivFounding.commit} minus the three stores that need a server: the settlement record, the
 * territory claim and the actor roster.
 *
 * <p><b>Shared rather than transcribed into each test, because the part that is easy to get wrong is
 * the order.</b> A founding's headcount has to be seeded before anybody is drawn out of it and its
 * figures minted before anything names them, and a test that wrote the loop itself would be free to
 * get that right by luck or wrong by omission — and would then be testing a commit the production
 * path does not perform. Three tests were already carrying a copy of this loop, each with its own
 * comment saying which stores it had left out.
 *
 * <p><b>The settlement record is here now, and it is the one of the three a succession needs.</b>
 * Tier 3 of the residue cascade draws a site out of the places the entity holds, and what says an
 * entity holds one is the link book {@link SiteData} keeps (§59.9) — so a mirror without it would
 * hand every polity an empty holdings and make the tier unreachable in exactly the tests written to
 * reach it. The territory claim and the actor roster still need a server and are still left out.
 *
 * <p><b>It is a mirror and not the thing itself</b>, which is a real limitation and is why the
 * production commit still has its own guard: nothing here would notice if
 * {@link CivFounding#commit} stopped establishing pools. What this buys is that a test about
 * succession or dissolution does not have to know the founding transaction by heart.
 *
 * <p>In {@link CivFounder}'s package because {@code Founding.mintings()} is package-private and
 * stays that way: the fourth mint door is a capability {@link CivFounded} deliberately does not hand
 * out, and a helper that needed it made public would have widened production code to suit a test.
 */
public final class FoundingCommit {
	private final FigureLedger ledger;
	private final Chronicle chronicle;
	private final PopulationPoolData pools;
	private final SiteData sites = new SiteData();

	private FoundingCommit(FigureLedger ledger, Chronicle chronicle, PopulationPoolData pools) {
		this.ledger = ledger;
		this.chronicle = chronicle;
		this.pools = pools;
	}

	/**
	 * The same, over a whole placement — and the overload that writes the settlements down, because
	 * the sites and the links that say who holds them come off the roster rather than off any one
	 * founding (§59.9).
	 */
	public static FoundingCommit of(CivFounding.Roster roster) {
		Objects.requireNonNull(roster, "roster");

		FoundingCommit commit = of(roster.founded());
		commit.sites.record(roster.sites(), roster.links().all());
		return commit;
	}

	/** A fresh ledger, chronicle and set of pools, with {@code founded} committed into them. */
	public static FoundingCommit of(List<CivFounder.Founding> founded) {
		Objects.requireNonNull(founded, "founded");

		PopulationPoolData pools = new PopulationPoolData();
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
				new PooledRegionStorage(pools));
		FoundingCommit commit =
				new FoundingCommit(ledger, Chronicle.inMemory(WorldHistory.EMPTY), pools);

		for (CivFounder.Founding founding : founded) {
			commit.write(founding);
		}

		return commit;
	}

	/** One founding, in the order the production commit writes it (§59.5, §59.6, §59.7). */
	private void write(CivFounder.Founding founding) {
		if (!pools.isEstablished(founding.site().id())) {
			pools.establish(founding.site().id(), founding.civilization().race(),
					founding.population());
		}

		founding.mintings().forEach(ledger::mint);

		for (FigureEntityLink bond : founding.bonds()) {
			chronicle.record(bond);
		}

		chronicle.record(founding.civilization());
		chronicle.record(founding.reign());
		chronicle.record(founding.office());
	}

	public FigureLedger ledger() {
		return ledger;
	}

	public Chronicle chronicle() {
		return chronicle;
	}

	/** The settlements the founding seeded, after every name has been withdrawn from them. */
	public PopulationPoolData pools() {
		return pools;
	}

	/**
	 * The settlement record and its links — empty unless this commit was built from a whole roster,
	 * because a list of foundings does not carry the link book they were stamped into.
	 */
	public SiteData sites() {
		return sites;
	}
}
