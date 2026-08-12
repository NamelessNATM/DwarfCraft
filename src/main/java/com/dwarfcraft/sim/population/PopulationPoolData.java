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
import java.util.Set;

/**
 * The statistical layer (§S3.1): bounded headcounts per site and race, with no identity and no
 * per-person storage.
 *
 * <p>A pool is a site's population as an integer, not as people. Nobody in here has a name, a
 * lineage or a tick cost; they exist only as a number that a mint can draw one person out of
 * (§S3.4). The whole world's pools are a few ints per site, which is why they are resident rather
 * than region-scoped: minting a figure must debit its origin site without loading that site's
 * region, and a debit that could trigger a region load would put a disk read on the mint path.
 *
 * <p><b>Bounded means bounded (§S3.6).</b> A site is established with a capacity and can never hold
 * more than that. {@link #credit} therefore returns how many were actually admitted rather than
 * asserting it took them all — a full settlement turning migrants away is a normal outcome of the
 * sim, not a caller error. Taking people out is the opposite: {@link #debit} of more than are there
 * is a defect in the caller's accounting and throws, because silently flooring at zero would break
 * the conservation §S3.4 depends on.
 *
 * <p>Race is an {@link Identifier} rather than an enum for the same reason profession is: a
 * datapack adds one without a code change, and nothing here reads what the race <em>is</em>.
 */
public class PopulationPoolData extends SavedData {
	public static final int DATA_VERSION = 1;

	/**
	 * The largest capacity a site may be given. Not a design statement about settlement size — it
	 * exists so that no sequence of legal credits can overflow an int, which would turn a headcount
	 * bug into a negative population.
	 */
	public static final int MAX_CAPACITY = 1_000_000;

	private static final Codec<List<SitePool>> POOLS_CODEC =
			SitePool.CODEC.listOf().validate(PopulationPoolData::validate);

	private static final MapCodec<PopulationPoolData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			POOLS_CODEC.optionalFieldOf("sites", List.of()).forGetter(PopulationPoolData::pools))
			.apply(instance, PopulationPoolData::new));

	public static final SaveFormat<PopulationPoolData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<PopulationPoolData> CODEC = FORMAT.codec();

	/** Iteration order is never observed; {@link #pools()} sorts so encoding is stable. */
	private final Map<SiteId, Pool> sites = new HashMap<>();

	public PopulationPoolData() {
	}

	private PopulationPoolData(List<SitePool> pools) {
		for (SitePool pool : pools) {
			Pool loaded = new Pool(pool.capacity());

			for (Headcount headcount : pool.races()) {
				loaded.counts.put(headcount.race(), headcount.count());
				loaded.occupancy += headcount.count();
			}

			sites.put(pool.site(), loaded);
		}
	}

	/**
	 * Registers {@code site} as able to hold {@code capacity} people, empty.
	 *
	 * <p>Establishing a site twice throws rather than resetting it: a site is established once by
	 * the generation pass that creates it, so a second call is either a duplicate commit or a lost
	 * id, and both would silently discard a population.
	 */
	public void establish(SiteId site, int capacity) {
		Objects.requireNonNull(site, "site");
		checkCapacity(capacity);

		if (sites.putIfAbsent(site, new Pool(capacity)) != null) {
			throw new IllegalStateException("site " + site.display() + " is already established");
		}

		setDirty();
	}

	public boolean isEstablished(SiteId site) {
		return sites.containsKey(Objects.requireNonNull(site, "site"));
	}

	/**
	 * Re-bounds an established site — a settlement that built houses, or lost them.
	 *
	 * <p>Shrinking below the current occupancy is refused. The people would have to go somewhere,
	 * and deciding where is a History question; dropping them here would lose headcount that §S3.4
	 * promises is conserved.
	 */
	public void setCapacity(SiteId site, int capacity) {
		checkCapacity(capacity);
		Pool pool = require(site);

		if (capacity < pool.occupancy) {
			throw new IllegalArgumentException("site " + site.display() + " holds " + pool.occupancy
					+ " and cannot be re-bounded to " + capacity + "; move them out first");
		}

		if (pool.capacity != capacity) {
			pool.capacity = capacity;
			setDirty();
		}
	}

	/**
	 * Adds up to {@code amount} people of {@code race} to {@code site} and returns how many were
	 * admitted, which is less than {@code amount} exactly when the site ran out of room.
	 */
	public int credit(SiteId site, Identifier race, int amount) {
		Objects.requireNonNull(race, "race");
		checkAmount(amount);

		Pool pool = require(site);
		int admitted = Math.min(amount, pool.capacity - pool.occupancy);

		if (admitted == 0) {
			return 0;
		}

		pool.counts.merge(race, admitted, Integer::sum);
		pool.occupancy += admitted;
		setDirty();
		return admitted;
	}

	/**
	 * Removes {@code amount} people of {@code race} from {@code site}: the debit half of a mint
	 * (§S3.4), and equally the path for a statistical death or departure.
	 *
	 * <p>Throws if the site does not hold that many. There is no partial debit and no floor at zero
	 * — a caller that thought it had people it did not has an accounting bug, and the point of this
	 * class is that such a bug surfaces at the debit rather than as a headcount that drifts.
	 */
	public void debit(SiteId site, Identifier race, int amount) {
		Objects.requireNonNull(race, "race");
		checkAmount(amount);

		Pool pool = require(site);
		int held = pool.counts.getOrDefault(race, 0);

		if (held < amount) {
			throw new IllegalArgumentException("site " + site.display() + " holds " + held + " of "
					+ race + ", cannot debit " + amount);
		}

		if (amount == 0) {
			return;
		}

		if (held == amount) {
			// Drop the entry rather than storing a zero: an absent race and a race with nobody left
			// are the same fact, and keeping zeros would grow the save with every extinct race.
			pool.counts.remove(race);
		} else {
			pool.counts.put(race, held - amount);
		}

		pool.occupancy -= amount;
		setDirty();
	}

	/** How many of {@code race} live at {@code site}. Zero for a site nobody established. */
	public int count(SiteId site, Identifier race) {
		Objects.requireNonNull(race, "race");
		Pool pool = sites.get(Objects.requireNonNull(site, "site"));
		return pool == null ? 0 : pool.counts.getOrDefault(race, 0);
	}

	/** Everyone at {@code site}, all races. Zero for a site nobody established. */
	public int occupancy(SiteId site) {
		Pool pool = sites.get(Objects.requireNonNull(site, "site"));
		return pool == null ? 0 : pool.occupancy;
	}

	/** The bound on {@code site}. Zero for a site nobody established, which is also its capacity. */
	public int capacity(SiteId site) {
		Pool pool = sites.get(Objects.requireNonNull(site, "site"));
		return pool == null ? 0 : pool.capacity;
	}

	/** How many more people {@code site} can admit before {@link #credit} starts turning them away. */
	public int headroom(SiteId site) {
		Pool pool = sites.get(Objects.requireNonNull(site, "site"));
		return pool == null ? 0 : pool.capacity - pool.occupancy;
	}

	/** The races present at {@code site}, sorted. Races with nobody left are not present. */
	public List<Identifier> races(SiteId site) {
		Pool pool = sites.get(Objects.requireNonNull(site, "site"));

		if (pool == null) {
			return List.of();
		}

		List<Identifier> races = new ArrayList<>(pool.counts.keySet());
		races.sort(null);
		return List.copyOf(races);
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
			List<Headcount> races = new ArrayList<>(pool.counts.size());

			for (Map.Entry<Identifier, Integer> count : pool.counts.entrySet()) {
				races.add(new Headcount(count.getKey(), count.getValue()));
			}

			races.sort(Comparator.comparing(Headcount::race));
			encoded.add(new SitePool(entry.getKey(), pool.capacity, races));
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

	private static void checkCapacity(int capacity) {
		if (capacity < 0 || capacity > MAX_CAPACITY) {
			throw new IllegalArgumentException("capacity " + capacity + " is outside 0.." + MAX_CAPACITY);
		}
	}

	private static void checkAmount(int amount) {
		if (amount < 0) {
			throw new IllegalArgumentException("amount must not be negative, got " + amount);
		}
	}

	/**
	 * Everything a hand-edited or half-written save could get wrong, refused at load rather than
	 * carried into the sim. A pool that is over capacity or holds a negative headcount would let
	 * later debits run the world's population below zero, and which of two pools for one site wins
	 * would depend on file order.
	 */
	private static DataResult<List<SitePool>> validate(List<SitePool> pools) {
		Set<SiteId> seenSites = new HashSet<>(pools.size());

		for (SitePool pool : pools) {
			if (!seenSites.add(pool.site())) {
				return DataResult.error(() -> "duplicate population pool for site " + pool.site().display());
			}

			if (pool.capacity() < 0 || pool.capacity() > MAX_CAPACITY) {
				return DataResult.error(() -> "site " + pool.site().display() + " has capacity "
						+ pool.capacity() + ", outside 0.." + MAX_CAPACITY);
			}

			Set<Identifier> seenRaces = new HashSet<>(pool.races().size());
			long occupancy = 0;

			for (Headcount headcount : pool.races()) {
				if (!seenRaces.add(headcount.race())) {
					return DataResult.error(() -> "site " + pool.site().display()
							+ " counts " + headcount.race() + " twice");
				}

				if (headcount.count() <= 0) {
					return DataResult.error(() -> "site " + pool.site().display() + " holds "
							+ headcount.count() + " of " + headcount.race()
							+ "; a race with nobody left is written as no entry at all");
				}

				occupancy += headcount.count();
			}

			if (occupancy > pool.capacity()) {
				long held = occupancy;
				return DataResult.error(() -> "site " + pool.site().display() + " holds " + held
						+ " people in a pool bounded at " + pool.capacity());
			}
		}

		return DataResult.success(pools);
	}

	/** One site's stored pool. Occupancy is the sum of {@code races} and is never written (derived). */
	public record SitePool(SiteId site, int capacity, List<Headcount> races) {
		static final Codec<SitePool> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.SITE.fieldOf("site").forGetter(SitePool::site),
				Codec.INT.fieldOf("capacity").forGetter(SitePool::capacity),
				Headcount.CODEC.listOf().optionalFieldOf("races", List.of()).forGetter(SitePool::races))
				.apply(instance, SitePool::new));

		public SitePool {
			Objects.requireNonNull(site, "site");
			races = List.copyOf(races);
		}
	}

	/** How many of one race a site holds. */
	public record Headcount(Identifier race, int count) {
		static final Codec<Headcount> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("race").forGetter(Headcount::race),
				Codec.INT.fieldOf("count").forGetter(Headcount::count))
				.apply(instance, Headcount::new));

		public Headcount {
			Objects.requireNonNull(race, "race");
		}
	}

	/** The live form: a mutable count map plus the running sum the bound is checked against. */
	private static final class Pool {
		private final Map<Identifier, Integer> counts = new HashMap<>();
		private int capacity;
		private int occupancy;

		private Pool(int capacity) {
			this.capacity = capacity;
		}
	}
}
