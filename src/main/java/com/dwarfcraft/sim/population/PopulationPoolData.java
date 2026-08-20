package com.dwarfcraft.sim.population;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The statistical layer (§S3.1): one headcount per site, tagged with one race, with no identity and
 * no per-person storage.
 *
 * <p>A pool is a site's population as an integer, not as people. Nobody in here has a name, a
 * lineage or a tick cost; they exist only as a number that a mint can draw one person out of
 * (§S3.4). The whole world's pools are a few ints per site, which is why they are resident rather
 * than region-scoped: minting a figure must debit its origin site without loading that site's
 * region, and a debit that could trigger a region load would put a disk read on the mint path.
 *
 * <h2>One record per site, and it is unrepresentable to have two (§59.5)</h2>
 *
 * <p>DF writes <b>exactly one {@code entity_population} and one {@code world_site_inhabitant} per
 * founded site — never one per race and never one per caste</b>, which is provable from its
 * allocation census rather than argued from its design. The two records are one object here because
 * DF moves them in lockstep: the founder cohort decrements {@code inhabitant.count} and
 * {@code entity_population.counts[0]} on the same iteration, and a second counter that can only ever
 * hold the same number is a second thing to keep in step.
 *
 * <p>So a pool carries <b>one</b> race tag and <b>one</b> current count, and {@link #establish} is
 * the only door that writes them. The cardinality guard is therefore a property of the type: a
 * caller cannot found a site holding two races by looping, because there is no loop to write.
 *
 * <h2>The pair is (current, base), and only current moves</h2>
 *
 * <p>DF stores {@code infrastructure_pop_level} and {@code base_infrastructure_pop_level} as a
 * single 8-byte store on every creation arm — <b>always equal at birth, never set independently</b>
 * — so {@link #establish} takes one number and writes both. The base is write-once: it is what the
 * settlement was founded to hold, permanently true of it, and the number a birth quota and a founder
 * cohort are both sized against ({@link Settlements}).
 *
 * <p><b>Divergence, stated: our base is also the bound (§S3.6).</b> DF's growth is market promotion
 * writing {@code current = base + 100 × infrastructure[TOWN]}, which lets current exceed base and
 * makes base a term rather than a ceiling. We do not have markets, so the two readings are
 * indistinguishable today, and holding a separate capacity would ship a third number equal to the
 * other two on every founding. When promotion lands it raises the <em>base</em> and current follows,
 * which reaches the same states DF reaches and keeps "bounded means bounded" true meanwhile.
 * <b>Promotion is then the one writer allowed to move a base</b>, and until it exists nothing moves
 * one at all.
 *
 * <p>Taking people out is the asymmetric half: {@link #debit} of more than are there is a defect in
 * the caller's accounting and throws, because silently flooring at zero would break the conservation
 * §S3.4 depends on. {@link #credit} returns how many were actually admitted rather than asserting it
 * took them all — a settlement back at its founding level turning migrants away is a normal outcome
 * of the sim, not a caller error.
 *
 * <p>Race is an {@link Identifier} rather than an enum for the same reason profession is: a
 * datapack adds one without a code change, and nothing here reads what the race <em>is</em>.
 */
public class PopulationPoolData extends SavedData {
	public static final int DATA_VERSION = 2;

	/**
	 * The largest population a site may be founded at. Not a design statement about settlement size
	 * — it exists so that no sequence of legal credits can overflow an int, which would turn a
	 * headcount bug into a negative population.
	 */
	public static final int MAX_POPULATION = 1_000_000;

	private static final Codec<List<SitePool>> POOLS_CODEC =
			SitePool.CODEC.listOf().validate(PopulationPoolData::validate);

	/**
	 * Frozen (§S6.5). v1 stored a capacity and a <em>list</em> of per-race headcounts, which is the
	 * shape §59.5 says a site never has; every world that wrote one founded its sites through
	 * {@code RegionSites}, which has always written exactly one race. So the migration reads that one
	 * race back out, maps the capacity onto the base, and refuses a file holding two — a save that
	 * genuinely carried a two-race settlement would be a world this build cannot represent, and
	 * quietly dropping one of them would delete a village's worth of people.
	 *
	 * <p>A drained pool is the one legal case with no race in the bytes at all: v1 dropped a race
	 * entry when its count reached zero, so a settlement whose every resident had been named leaves
	 * only its capacity behind. It migrates raceless, which is the true statement about it — see
	 * {@link SitePool#race}.
	 */
	private static final Codec<List<SitePool>> POOLS_V1_CODEC =
			RecordCodecBuilder.<SitePoolV1>create(instance -> instance.group(
					SimIdCodecs.SITE.fieldOf("site").forGetter(SitePoolV1::site),
					Codec.INT.fieldOf("capacity").forGetter(SitePoolV1::capacity),
					HeadcountV1.CODEC.listOf().optionalFieldOf("races", List.of())
							.forGetter(SitePoolV1::races))
					.apply(instance, SitePoolV1::new))
			.listOf()
			.comapFlatMap(PopulationPoolData::migrateV1, PopulationPoolData::unmigratable);

	private static final MapCodec<PopulationPoolData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			POOLS_V1_CODEC.optionalFieldOf("sites", List.of()).forGetter(PopulationPoolData::pools))
			.apply(instance, PopulationPoolData::new));

	private static final MapCodec<PopulationPoolData> V2 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			POOLS_CODEC.optionalFieldOf("sites", List.of()).forGetter(PopulationPoolData::pools))
			.apply(instance, PopulationPoolData::new));

	public static final SaveFormat<PopulationPoolData> FORMAT =
			SaveFormat.writing(DATA_VERSION, V2).alsoReading(1, V1).build();

	public static final Codec<PopulationPoolData> CODEC = FORMAT.codec();

	/** Iteration order is never observed; {@link #pools()} sorts so encoding is stable. */
	private final Map<SiteId, Pool> sites = new HashMap<>();

	public PopulationPoolData() {
	}

	private PopulationPoolData(List<SitePool> pools) {
		for (SitePool pool : pools) {
			sites.put(pool.site(), new Pool(pool.race().orElse(null), pool.base(), pool.current()));
		}
	}

	/**
	 * Founds {@code site} holding {@code population} people of {@code race}, and nobody else, ever.
	 *
	 * <p>One call and one number: the current headcount and the base are written together because DF
	 * writes them together, and a door that let a caller set them apart would be a door that can
	 * found a settlement already below its own floor. A site is <b>born full</b> — the people are
	 * already there when history starts, and everything the world records afterwards is a life drawn
	 * out of that headcount.
	 *
	 * <p>Establishing a site twice throws rather than resetting it: a site is established once by the
	 * generation pass that creates it, so a second call is either a duplicate commit or a lost id,
	 * and both would silently discard a population.
	 */
	public void establish(SiteId site, Identifier race, int population) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(race, "race");
		checkPopulation(population);

		if (sites.putIfAbsent(site, new Pool(race, population, population)) != null) {
			throw new IllegalStateException("site " + site.display() + " is already established");
		}

		setDirty();
	}

	public boolean isEstablished(SiteId site) {
		return sites.containsKey(Objects.requireNonNull(site, "site"));
	}

	/**
	 * Adds up to {@code amount} people of {@code race} to {@code site} and returns how many were
	 * admitted, which is less than {@code amount} exactly when the settlement was already back at the
	 * level it was founded to hold.
	 *
	 * <p>The race must be the site's own. A settlement whose residents were all drawn out of it holds
	 * nobody and therefore no race, and the first arrival tags it again — that is the only way a
	 * pool's race is ever written outside {@link #establish}, and it writes the tag the pool would
	 * have had if anyone were left.
	 */
	public int credit(SiteId site, Identifier race, int amount) {
		Objects.requireNonNull(race, "race");
		checkAmount(amount);

		Pool pool = require(site);

		if (pool.race != null && !pool.race.equals(race)) {
			throw new IllegalArgumentException("site " + site.display() + " is a settlement of "
					+ pool.race + " and cannot admit " + race + "; a site's population is one "
					+ "headcount with one race tag (§59.5), so a second people arriving is a "
					+ "migration this world does not model yet, not a second entry in a list");
		}

		int admitted = Math.min(amount, pool.base - pool.current);

		if (admitted == 0) {
			return 0;
		}

		pool.race = race;
		pool.current += admitted;
		setDirty();
		return admitted;
	}

	/**
	 * Removes {@code amount} people of {@code race} from {@code site}: the debit half of a mint
	 * (§S3.4), and equally the path for a statistical death or departure.
	 *
	 * <p>Throws if the site does not hold that many, or holds a different people. There is no partial
	 * debit and no floor at zero — a caller that thought it had people it did not has an accounting
	 * bug, and the point of this class is that such a bug surfaces at the debit rather than as a
	 * headcount that drifts.
	 *
	 * <p><b>The race tag survives the last resident.</b> A settlement drained to nobody is still a
	 * settlement of whoever lived there, and dropping the tag at zero would make the site
	 * un-creditable by the migration that refills it.
	 */
	public void debit(SiteId site, Identifier race, int amount) {
		Objects.requireNonNull(race, "race");
		checkAmount(amount);

		Pool pool = require(site);
		int held = pool.race != null && pool.race.equals(race) ? pool.current : 0;

		if (held < amount) {
			throw new IllegalArgumentException("site " + site.display() + " holds " + held + " of "
					+ race + ", cannot debit " + amount);
		}

		if (amount == 0) {
			return;
		}

		pool.current -= amount;
		setDirty();
	}

	/** Who lives at {@code site}. Absent for a site nobody established, and for a drained v1 pool. */
	public Optional<Identifier> race(SiteId site) {
		Pool pool = sites.get(Objects.requireNonNull(site, "site"));
		return pool == null ? Optional.empty() : Optional.ofNullable(pool.race);
	}

	/** How many anonymous people live at {@code site} now. Zero for a site nobody established. */
	public int population(SiteId site) {
		Pool pool = sites.get(Objects.requireNonNull(site, "site"));
		return pool == null ? 0 : pool.current;
	}

	/**
	 * How many {@code site} was founded to hold — the write-once half of the pair. Zero for a site
	 * nobody established, which is also the population of one.
	 */
	public int base(SiteId site) {
		Pool pool = sites.get(Objects.requireNonNull(site, "site"));
		return pool == null ? 0 : pool.base;
	}

	/**
	 * How many people have been drawn out of {@code site} and given names since it was founded — and
	 * therefore also how many it can admit before {@link #credit} starts turning them away. One
	 * number and one name: the room a settlement has is exactly the people it has lost.
	 */
	public int withdrawn(SiteId site) {
		Pool pool = sites.get(Objects.requireNonNull(site, "site"));
		return pool == null ? 0 : pool.base - pool.current;
	}

	/** Every established site. */
	public int siteCount() {
		return sites.size();
	}

	/** Every pool, ordered by site so an unchanged world always encodes to identical bytes. */
	public List<SitePool> pools() {
		List<SitePool> encoded = new ArrayList<>(sites.size());

		for (Map.Entry<SiteId, Pool> entry : sites.entrySet()) {
			Pool pool = entry.getValue();
			encoded.add(new SitePool(entry.getKey(), Optional.ofNullable(pool.race), pool.base,
					pool.current));
		}

		encoded.sort(Comparator.comparing(pool -> pool.site().uuid()));
		return encoded;
	}

	private Pool require(SiteId site) {
		Pool pool = sites.get(Objects.requireNonNull(site, "site"));

		if (pool == null) {
			throw new IllegalArgumentException("site " + site.display() + " has no population pool; "
					+ "establish it before crediting or debiting it");
		}

		return pool;
	}

	private static void checkPopulation(int population) {
		if (population < 0 || population > MAX_POPULATION) {
			throw new IllegalArgumentException("population " + population + " is outside 0.."
					+ MAX_POPULATION);
		}
	}

	private static void checkAmount(int amount) {
		if (amount < 0) {
			throw new IllegalArgumentException("amount must not be negative, got " + amount);
		}
	}

	/**
	 * Everything a hand-edited or half-written save could get wrong, refused at load rather than
	 * carried into the sim. A pool over its base or holding a negative headcount would let later
	 * debits run the world's population below zero, and which of two pools for one site wins would
	 * depend on file order.
	 */
	private static DataResult<List<SitePool>> validate(List<SitePool> pools) {
		Set<SiteId> seenSites = new HashSet<>(pools.size());

		for (SitePool pool : pools) {
			if (!seenSites.add(pool.site())) {
				return DataResult.error(() -> "duplicate population pool for site " + pool.site().display());
			}

			if (pool.base() < 0 || pool.base() > MAX_POPULATION) {
				return DataResult.error(() -> "site " + pool.site().display() + " was founded to hold "
						+ pool.base() + ", outside 0.." + MAX_POPULATION);
			}

			if (pool.current() < 0) {
				return DataResult.error(() -> "site " + pool.site().display() + " holds "
						+ pool.current() + " people");
			}

			if (pool.current() > pool.base()) {
				return DataResult.error(() -> "site " + pool.site().display() + " holds "
						+ pool.current() + " people in a settlement founded to hold " + pool.base()
						+ "; nothing in this build grows a base (§S3.6)");
			}

			if (pool.race().isEmpty() && pool.current() > 0) {
				return DataResult.error(() -> "site " + pool.site().display() + " holds "
						+ pool.current() + " people of no race; a headcount is a scalar with a race "
						+ "tag (§59.5) and only a settlement drained to nobody has no tag");
			}
		}

		return DataResult.success(pools);
	}

	/** v1's list of per-race headcounts, read back as the one record §59.5 says a site has. */
	private static DataResult<List<SitePool>> migrateV1(List<SitePoolV1> pools) {
		List<SitePool> migrated = new ArrayList<>(pools.size());

		for (SitePoolV1 pool : pools) {
			if (pool.races().size() > 1) {
				return DataResult.error(() -> "site " + pool.site().display() + " was saved holding "
						+ pool.races().size() + " races. A site's population is one headcount with "
						+ "one race tag (§59.5) and no pass in any build wrote a second, so this "
						+ "file cannot be migrated without deleting one of them");
			}

			Optional<HeadcountV1> only = pool.races().stream().findFirst();
			migrated.add(new SitePool(pool.site(), only.map(HeadcountV1::race), pool.capacity(),
					only.map(HeadcountV1::count).orElse(0)));
		}

		return validate(migrated);
	}

	/**
	 * The writer half a {@code comapFlatMap} demands and §S6.5 forbids using: exactly one codec
	 * writes, and it is v2. Reached only by someone encoding through the frozen reader.
	 */
	private static List<SitePoolV1> unmigratable(List<SitePool> pools) {
		throw new UnsupportedOperationException("v1 is a reader; this build writes v"
				+ DATA_VERSION + " (§S6.5)");
	}

	/**
	 * One site's stored pool: who lives there, how many it was founded to hold, and how many are
	 * left.
	 *
	 * @param race absent only for a settlement whose every resident had already been drawn out of it
	 *        when a v1 world was last saved — v1 dropped a race entry at zero, so those bytes carry
	 *        no tag to recover. Nothing this build establishes is raceless.
	 */
	public record SitePool(SiteId site, Optional<Identifier> race, int base, int current) {
		static final Codec<SitePool> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.SITE.fieldOf("site").forGetter(SitePool::site),
				Identifier.CODEC.optionalFieldOf("race").forGetter(SitePool::race),
				Codec.INT.fieldOf("base").forGetter(SitePool::base),
				Codec.INT.fieldOf("current").forGetter(SitePool::current))
				.apply(instance, SitePool::new));

		public SitePool {
			Objects.requireNonNull(site, "site");
			Objects.requireNonNull(race, "race");
		}
	}

	/** v1's stored pool. Frozen, and never adapted to track a refactor of {@link SitePool}. */
	private record SitePoolV1(SiteId site, int capacity, List<HeadcountV1> races) {
	}

	/** v1's per-race headcount. Frozen. */
	private record HeadcountV1(Identifier race, int count) {
		static final Codec<HeadcountV1> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("race").forGetter(HeadcountV1::race),
				Codec.INT.fieldOf("count").forGetter(HeadcountV1::count))
				.apply(instance, HeadcountV1::new));
	}

	/** The live form: one race tag, the base it was founded at, and the count that moves. */
	private static final class Pool {
		private Identifier race;
		private final int base;
		private int current;

		private Pool(Identifier race, int base, int current) {
			this.race = race;
			this.base = base;
			this.current = current;
		}
	}
}
