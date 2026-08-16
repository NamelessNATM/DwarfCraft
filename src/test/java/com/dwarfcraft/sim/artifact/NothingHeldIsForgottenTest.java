package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.fail;

import com.dwarfcraft.sim.harness.SourceScan;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * AR14: <b>the held branches of Artifacts, each failing with the thing that closes it.</b>
 *
 * <p>Every test here is red on purpose. §9.1 and §12 say four parts of this system are deliberately
 * absent rather than unbuilt — heirloom claims, holy relic minting, the combat and intrigue
 * producers, and naming-by-deed with its prompt — and none of them is stubbed, given a field, or
 * closed with a substitute condition. <b>That decision is invisible.</b> A branch held on purpose
 * and a branch forgotten look identical to anyone reading the tree six weeks later, and the design
 * document is not consulted by a build.
 *
 * <p>So each marker states its own unblocking condition in the failure the build prints, per this
 * project's rule that a version may be cut red provided every failure names what closes it. The
 * markers are together in one file rather than filed beside the tests they will become, because
 * there is no test to sit beside: what closes each of these is a system that does not exist, and
 * <b>the one place to ask what this system is waiting for</b> is worth more here than proximity.
 *
 * <h2>Each marker checks the block is still real before reporting it</h2>
 *
 * <p>A marker that only printed a sentence would go on printing it for a year after the branch
 * landed, and the sentence would be wrong in exactly the direction that costs the most: it would
 * read as *this is still held* while a producer sat in the tree unexercised. So every test below
 * scans for what the closing work would have to add, and <b>fails differently when it finds it</b>
 * — naming the test to write instead. A landed branch is still a red build, which is correct: the
 * marker has debt of its own, and the commit that closes the branch is the one that pays it.
 *
 * <p>The scans look for call sites and declarations rather than for names in prose, on
 * {@link SourceScan}, which strips comments and string literals first. Documenting why there is no
 * heirloom writer must not read as one.
 */
class NothingHeldIsForgottenTest {
	/** Filing an heirloom claim, and minting the family that could hold one (§4.1's table). */
	private static final Pattern HEIRLOOM = Pattern.compile(
			"ClaimKind\\.heirloom\\s*\\(|ClaimantId\\.family\\s*\\(");

	/** Filing a holy relic claim. Its declaration in {@code ClaimKind} carries no {@code .} prefix. */
	private static final Pattern HOLY_RELIC = Pattern.compile("ClaimKind\\.holyRelic\\s*\\(");

	/** A mint's occasion constant — what a trigger must declare to mint at all (§9.1). */
	private static final Pattern OCCASION = Pattern.compile("Identifier\\s+OCCASION\\b");

	/** The live naming door. Worldgen goes through {@link WorldgenProxyMint} and not through this. */
	private static final Pattern LIVE_MINT = Pattern.compile("ArtifactMint\\.name\\s*\\(");

	/**
	 * The two occasions the founding mints under, plus the operator door AR2b built to walk the live
	 * mint by hand. A fourth file declaring one is a producer arriving.
	 */
	private static final Set<String> MINTS_TODAY =
			Set.of("WorldgenProxyMint.java", "CopyMint.java", "DebugCommand.java");

	/** Everything that reaches the live mint today: one admin subcommand, deliberately. */
	private static final Set<String> LIVE_CALLERS = Set.of("DebugCommand.java");

	/**
	 * <b>Held on the races rework</b> (§4.4). A claim is an heirloom when the claimant's kind has
	 * families — breeds in pairs and can learn — and a personal treasure otherwise, and that test is
	 * race and caste. Until races land every claim filed is a {@code Treasure}.
	 *
	 * <p>Nothing mechanical is lost meanwhile: both types drive theft plots and the only difference
	 * is which registry holds the claim. What is at risk is the closing move — <b>this does not close
	 * with a blanket "all figures have families" flag</b>, which is precisely the answer the rework
	 * exists to give, and which would be the cheapest thing to do to a red test.
	 *
	 * <p>{@link ClaimKind.Heirloom} and {@link ClaimantId#family} both exist and are unreached:
	 * expressible and unproduced is the state §9.1 asks for. A writer of either is the branch
	 * landing.
	 */
	@Test
	void heirloomClaimsAreHeldOnTheRacesRework() {
		Set<String> writers = SourceScan.filesMatching(HEIRLOOM);

		if (!writers.isEmpty()) {
			fail("AR14: " + writers + " files heirloom claims, so §4.4 has landed and this marker is "
					+ "the stale half. Replace it with a test that a claimant whose kind has families "
					+ "claims as an heirloom and one whose kind does not claims as a treasure, with the "
					+ "test evaluated from race and caste at claim time and never stored");
		}

		fail("AR14: every claim this build files is a Treasure — nothing constructs ClaimKind."
				+ "heirloom() or a family claimant, so §4.1's heirloom row is expressible and "
				+ "unproduced. Closes with the races rework deciding what a family is; do not close it "
				+ "with a flag saying every figure has one");
	}

	/**
	 * <b>Held on site realisation</b> (§9.2). The sanctification condition is physical — a threshold
	 * of religious infrastructure standing at a site, devoted to the claiming entity, counted in the
	 * yearly sweep — and nothing is on the ground yet to count.
	 *
	 * <p><b>A substitute condition was considered and rejected</b>, which is the part of this worth
	 * failing over. Every proxy available today — the civ has deities, the site has a temple in its
	 * abstract layer — drops the thing that makes the mechanic worth having, which is that a relic
	 * appears where worship physically accumulated rather than where a civilization is nominally
	 * religious. A cheap green here would be a mechanic quietly worth less.
	 *
	 * <p>It costs nothing downstream in the meantime: holy relics generate no motivation at all
	 * (§4.2), so no goal, plot or army is waiting on this.
	 */
	@Test
	void holyRelicMintingIsHeldOnSiteRealisation() {
		Set<String> writers = SourceScan.filesMatching(HOLY_RELIC);

		if (!writers.isEmpty()) {
			fail("AR14: " + writers + " files holy relic claims, so §9.2 has landed and this marker is "
					+ "the stale half. Replace it with a test that a site whose religious infrastructure "
					+ "crosses the threshold mints a relic claimed by the entity that worship was "
					+ "devoted to, and that a site below it mints nothing");
		}

		fail("AR14: nothing sanctifies — no claim of ClaimKind.holyRelic() is ever filed, because the "
				+ "condition counts religious buildings standing at a site and no site is realised. "
				+ "Closes with site realisation putting worship on the ground; a proxy condition (the "
				+ "civ has deities, the abstract layer says temple) was rejected rather than deferred");
	}

	/**
	 * <b>Two founding triggers have no generating event</b> (§9.1): two named figures fighting, and a
	 * plot resolving in an object changing hands. Neither is stubbed.
	 *
	 * <p>The evidence is the occasion constant rather than a name from the design document, for the
	 * reason {@code FoundingTriggersTest} counts by occasion: <b>a producer has to declare one to
	 * mint at all</b>, so a combat trigger cannot land quietly. That test asserts the breakdown of a
	 * real founding holds exactly the two live occasions; this one asserts the same thing about the
	 * build rather than about one region's three centuries, so a producer wired but never fired by
	 * that fixture is still caught.
	 *
	 * <p>Both closers are events, not naming: §1.1 means the missing half is *something happened*,
	 * and the naming half — a register, a mint, an occasion — has been built since AR3. That
	 * distinction is what AR13 found deity generation on the wrong side of, and it is the mistake
	 * this marker exists to keep from being made twice.
	 */
	@Test
	void combatAndIntrigueHaveNoGeneratingEvent() {
		Set<String> arrived = new TreeSet<>(SourceScan.filesMatching(OCCASION));
		arrived.removeAll(MINTS_TODAY);

		if (!arrived.isEmpty()) {
			fail("AR14: " + arrived + " declares a mint occasion this build is not supposed to have. "
					+ "If that is the combat or intrigue producer, replace this marker with a test that "
					+ "the founding's breakdown counts its acts separately — and move §9.1's row and "
					+ "§12's line with it, since FoundingTriggersTest pins the occasion key set");
		}

		fail("AR14: no founding trigger mints for combat or for intrigue — the only occasions in the "
				+ "build are composition, copying and AR2b's operator door. Combat closes with two "
				+ "named figures fighting as a dated event in the annual pass; intrigue closes with a "
				+ "plot resolving in an object changing hands. Both are the event, not the naming: the "
				+ "mint, the register and the occasion lookup already exist");
	}

	/**
	 * <b>Held on live figures and on player-figure binding</b> (§9.3), which are two blocks and not
	 * one.
	 *
	 * <p>A weapon earning its own name is a two-stage ladder on one accumulation — familiarity, then
	 * fame — and it needs live creatures holding live items with per-item counters accruing (§10).
	 * Nothing walks anywhere yet, and <b>neither consumer can be backfilled</b> for a figure
	 * simulated abstractly: a founding figure who fought for two centuries has familiarity with
	 * nothing, and that is correct rather than a gap to fill in.
	 *
	 * <p>The prompt is the other half and its design is settled — the game notices the feat and asks
	 * what you call the blade that did it, so <b>the deed is the game's judgement and the name is the
	 * player's</b>. It is deliberately neither a menu usable on any item at any time nor a weapon
	 * that names itself. Blocked on a player being bound to a figure at all.
	 *
	 * <p>Held with no fields and no stubs: no per-item kill counter, no familiarity vector, no
	 * attachment bit. So the evidence is the live mint's caller set — the only thing in the tree that
	 * a naming path would have to reach.
	 */
	@Test
	void namingByDeedIsHeldOnLiveFiguresAndPlayerBinding() {
		Set<String> callers = new TreeSet<>(SourceScan.filesMatching(LIVE_MINT));
		callers.removeAll(LIVE_CALLERS);

		if (!callers.isEmpty()) {
			fail("AR14: " + callers + " names an object in play, so a live naming path has landed. "
					+ "Replace this marker with the test that path deserves — a feat the game judged "
					+ "offering the prompt and the player's name landing on the record, or an item whose "
					+ "familiarity and fame crossed both stages earning one — and take §9.3 and §12's "
					+ "row with it");
		}

		fail("AR14: nothing in play names an object except the operator subcommand AR2b built to walk "
				+ "the mint by hand. Naming-by-deed closes with live figures holding live items and "
				+ "per-item counters accruing on them (§10); the prompt closes with player-figure "
				+ "binding, and its design is settled — the deed is the game's judgement, the name is "
				+ "the player's. Neither has a field or a stub, and neither should get one first");
	}
}
