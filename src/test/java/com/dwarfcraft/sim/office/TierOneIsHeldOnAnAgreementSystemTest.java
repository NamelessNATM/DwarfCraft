package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.fail;

import com.dwarfcraft.sim.harness.SourceScan;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * V7.1: <b>tier 1 of the residue cascade, failing with the thing that closes it.</b>
 *
 * <p>Red on purpose, and the same refusal holy relic minting is
 * ({@code NothingHeldIsForgottenTest}, whose form this follows). §7.1 and §9 say tier 1 is
 * deliberately absent rather than unbuilt: <b>no arm, no stub, no field and no proxy condition.</b>
 * That decision is invisible in a tree that simply does not contain it, and the design document is
 * not consulted by a build — so the unblocking condition is stated in a failure the build prints.
 *
 * <h2>What is held, and why there is no substitute</h2>
 *
 * <p>Tier 1 is not a roster scan. The appointer is located and the candidates come out of
 * <em>that officeholder's own revealed agreements</em>, filtered to promises of office that they
 * personally made (§1.4). The mechanic is <b>honour a promise you made</b>, and every proxy this
 * tree could offer today — the most senior living officeholder, a kinsman of the appointer, anybody
 * on their entity's roster — drops exactly the thing that makes it a tier of its own and leaves a
 * differently-seeded tier 2. A cheap green here would be a mechanic quietly worth nothing.
 *
 * <h2>Why an absent tier is dangerous rather than merely missing</h2>
 *
 * <p><b>The cascade's entry gate is an {@code else}</b> (§1.4, §7.1): if the office declares an
 * appointer, tier 1 runs and tier 2 is never reached. So an office declaring one in a world with no
 * agreements is a seat filled by nobody, silently, every year for as long as the world runs — and a
 * fall-through to tier 2 would be worse than the silence rather than better, because it would seat a
 * roster draw under a rule that says the office was owed to somebody. Neither outcome is one this
 * build can produce, and the two guards are why:
 *
 * <ul>
 *   <li>{@code NoOfficeDeclaresAnAppointerTest} — V0.1's scans, written before the office templates
 *       they guard: no shipped template declares the token, and nothing in {@code src/main/java}
 *       knows what one is;
 *   <li>this marker, which is the other half — the scans say the token is nowhere, and this says
 *       <em>why that has to stay true and what would change it</em>.
 * </ul>
 *
 * <h2>The block is checked before it is reported, through the loader rather than by scanning</h2>
 *
 * <p>A marker that only printed a sentence would go on printing it for a year after the tier landed,
 * reading as <em>still held</em> while an arm sat in the tree unexercised. The evidence here is
 * behavioural: a datapack declaring the token is put through the load the server runs, and it has to
 * be refused. <b>That refusal is the entry gate</b> — {@link Office} carries no component an
 * appointer could live in, so the loader is the only door the token has and the only place the
 * failure can be made loud (§7.1). A build where that pack loads is a build where the field exists,
 * which is a build where somebody has started the arm.
 */
class TierOneIsHeldOnAnAgreementSystemTest {
	/** The token, as a raws line copied from DF would spell it. */
	private static final String TOKEN = "appointer";

	/**
	 * An office declaring nothing but the token and the two required numbers. Deliberately a whole
	 * valid file otherwise: a pack refused for the wrong reason would let this marker report a block
	 * that had already been lifted.
	 */
	private static final String CASTELLAN =
			"{\"precedence\": 30, \"population_threshold\": 0, \"" + TOKEN + "\": \"dwarfcraft:monarch\"}";

	@Test
	void tierOneIsHeldOnAnAgreementSystem(@TempDir Path pack) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/office/castellan.json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, CASTELLAN);

		String refusal = refusalOf(pack);

		if (refusal == null) {
			fail("V7.1: an office declaring an appointer now loads, so the field exists and tier 1 of "
					+ "the residue cascade has landed — this marker is the stale half. Replace it with "
					+ "the tests that tier deserves: the entry gate takes tier 1 and does not reach "
					+ "tier 2, the pool is the appointer's own promises of office and not their "
					+ "roster, a promise made by somebody else admits nobody, the cap is 10, and one "
					+ "candidate spends no draw (§1.4, §10.1). Take §7.1's held row and §9's table row "
					+ "with it");
		}

		if (!refusal.contains("agreement")) {
			fail("V7.1: the loader refuses an office declaring an appointer, but the refusal does not "
					+ "name what closes the tier, so a pack author is told the field is wrong rather "
					+ "than that the tier behind it is not in this build. The message was: " + refusal);
		}

		Set<String> arm = SourceScan.filesMatching(Pattern.compile(TOKEN, Pattern.CASE_INSENSITIVE));

		if (!arm.isEmpty()) {
			fail("V7.1: " + arm + " knows what an appointer is, so half of tier 1 is in the tree while "
					+ "the loader still refuses the token — which is the worst of the two states, "
					+ "because the arm cannot be reached and cannot be exercised. Either finish the "
					+ "tier and replace this marker, or take the field back out");
		}

		fail("V7.1: tier 1 of the residue cascade is not built — no arm, no stub, no field. It draws "
				+ "candidates out of the appointer's own revealed promises of office, which is the "
				+ "mechanic 'the seat goes to somebody who was owed it', and this world has no "
				+ "agreements, no intrigue perspectives and no promises to read. Closes with an "
				+ "agreement or promise system; every proxy available today (the senior officeholder, "
				+ "a kinsman, the roster) drops the promise and is a reseeded tier 2, so it was "
				+ "rejected rather than deferred. Meanwhile the entry gate's else is not load-bearing "
				+ "here and must stay that way: no shipped template declares the token "
				+ "(NoOfficeDeclaresAnAppointerTest), and one that did would fail the load rather "
				+ "than fall through to a roster draw nobody promised");
	}

	/** The message the load was refused with, or {@code null} if the pack loaded. */
	private static String refusalOf(Path pack) {
		try {
			ShippedOffices.load(List.of(pack));
			return null;
		} catch (RuntimeException refused) {
			return String.valueOf(refused.getMessage());
		}
	}
}
