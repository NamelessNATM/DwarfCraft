package com.dwarfcraft.sim.marriage;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.orientation.Attraction;
import com.dwarfcraft.sim.orientation.Orientation;
import com.dwarfcraft.sim.orientation.Orientations;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.sex.Sex;
import com.dwarfcraft.sim.sex.Sexes;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * One site's single people, bucketed by sex and by which sexes they would marry (§3.1a, §C7).
 *
 * <p>DF's candidate pools are six fields of a site's own populace: two sexes crossed with the three
 * non-empty answers to "which sexes would this figure marry". {@link Bucket} is those six. The
 * first draw reads the union of all of them and the second reads the union of the ones the first
 * figure's bucket can pair with — so the one roll a site gets every three years is never spent on a
 * pair orientation makes impossible.
 *
 * <p><b>This is a scheduler making better use of its draw, not a rule.</b> The rule is
 * {@link MarriageGate}'s and stays there: the gate still derives both sexes and both orientations
 * and still refuses on them, and it is asked about every pair this class offers. Nothing here is
 * the only place orientation is enforced — the finalisation re-validates a year later against the
 * gate alone (§3.1), with no pools in sight, so a bucketing bug shows up as a scheduled marriage
 * that never happens rather than as a marriage nobody could have made.
 *
 * <p><b>Why it was worth doing.</b> §C3b argued the opposite — that since nothing bucketed, the
 * gate should carry orientation alone — and the census (§C6) is what reversed it. Half of all pairs
 * a blind draw offers are same-sex, and under the shipped odds virtually none of those can marry,
 * so two thirds of a site's rolls were being spent on pairs that could never pass. No rule, no
 * distribution and no outcome changes; only the waste goes.
 *
 * <p><b>A figure who would marry neither sex is in no bucket at all</b>, exactly as in DF, and is
 * therefore never drawn. They stay on the {@code single} list — they are single, and §7.2 counts
 * them as population — but they are not a candidate, which is what "bucketed by which sexes they
 * would marry" means.
 *
 * <p><b>Built per rolled site-year and thrown away.</b> Sex and orientation are derived (§C1,
 * §C1b), so bucketing costs a few digests per candidate; doing it after the year's roll rather than
 * while grouping means only the third of site-years that actually propose ever pay for it.
 */
public final class CandidatePools {
	private final Map<Bucket, List<Suitor>> buckets = new EnumMap<>(Bucket.class);

	private int size;

	private CandidatePools() {
	}

	/**
	 * The residents of one site, sorted into the six.
	 *
	 * @throws IllegalStateException if any of them is of a people {@code races} has no entry for.
	 *     The same refusal {@link MarriageGate} makes and for the same reason: this reads that
	 *     people's two distributions, and guessing either would invent a sex or an orientation for
	 *     a race a pack removed
	 */
	public static CandidatePools of(List<Suitor> locals, Races races, int year) {
		Objects.requireNonNull(locals, "locals");
		Objects.requireNonNull(races, "races");

		CandidatePools pools = new CandidatePools();

		for (Suitor local : locals) {
			Race race = raceOf(local.life(), races, year);
			Sex sex = Sexes.derive(local.life().figure(), race.sex());
			Orientation orientation = Orientations.derive(local.life().figure(), race.orientation());

			Bucket.of(sex, orientation).ifPresent(bucket -> pools.add(bucket, local));
		}

		return pools;
	}

	/** How many of the site's singles are marriage-capable at all: the first draw's pool. */
	public int size() {
		return size;
	}

	/** The members of one bucket, in the order the site's pool listed them. */
	public List<Suitor> in(Bucket bucket) {
		return List.copyOf(buckets.getOrDefault(Objects.requireNonNull(bucket, "bucket"), List.of()));
	}

	/**
	 * One pair the site could offer, or empty if it has none to offer.
	 *
	 * <p>Two draws at most and no re-rolls, which is the same contract the blind draw had (§3.1):
	 * a site that draws somebody with nobody to match them is a site that made no match this year,
	 * not a site that gets another go. Empty for three distinct reasons — fewer than two candidates,
	 * or a first draw whose compatible union is empty — and the caller does not need to tell them
	 * apart, because all three are the same outcome.
	 */
	public Optional<Match> draw(RandomSource random) {
		Objects.requireNonNull(random, "random");

		if (size < 2) {
			return Optional.empty();
		}

		Picked one = at(random.nextInt(size));
		List<Suitor> partners = union(one.bucket()::marries, one.suitor());

		if (partners.isEmpty()) {
			return Optional.empty();
		}

		return Optional.of(new Match(one.suitor(), partners.get(random.nextInt(partners.size()))));
	}

	private void add(Bucket bucket, Suitor local) {
		buckets.computeIfAbsent(bucket, key -> new ArrayList<>()).add(local);
		size++;
	}

	/** The {@code index}-th candidate across all six, in bucket order then in pool order. */
	private Picked at(int index) {
		int remaining = index;

		for (Bucket bucket : Bucket.values()) {
			List<Suitor> members = buckets.getOrDefault(bucket, List.of());

			if (remaining < members.size()) {
				return new Picked(bucket, members.get(remaining));
			}

			remaining -= members.size();
		}

		throw new IllegalStateException("drew candidate " + index + " past the end of a pool of "
				+ size + "; the buckets and the running total disagree");
	}

	/** The union of the buckets {@code wanted} accepts, with {@code drawn} taken out of it. */
	private List<Suitor> union(Predicate<Bucket> wanted, Suitor drawn) {
		List<Suitor> pool = new ArrayList<>();

		for (Map.Entry<Bucket, List<Suitor>> field : buckets.entrySet()) {
			if (!wanted.test(field.getKey())) {
				continue;
			}

			for (Suitor member : field.getValue()) {
				// Identity, not equality: these are the same objects the pool was built from, and
				// what has to be excluded is the person already drawn rather than anyone like them.
				if (member != drawn) {
					pool.add(member);
				}
			}
		}

		return pool;
	}

	private static Race raceOf(FigureBook.Life life, Races races, int year) {
		return races.get(life.race()).orElseThrow(() -> new IllegalStateException("figure "
				+ life.figure().display() + " is on the single list as race " + life.race()
				+ ", which this scope has no entry for in year " + year + "; the candidate pools "
				+ "read that people's sex and orientation distributions (§3.1a)"));
	}

	/** The two the scheduler offers the gate, in the order they were drawn. */
	public record Match(Suitor one, Suitor other) {
		public Match {
			Objects.requireNonNull(one, "one");
			Objects.requireNonNull(other, "other");

			if (one.life().figure().equals(other.life().figure())) {
				throw new IllegalArgumentException("figure " + one.life().figure().display()
						+ " was drawn as both halves of a match; the second draw read a pool the "
						+ "first was still in");
			}
		}
	}

	private record Picked(Bucket bucket, Suitor suitor) {
	}

	/**
	 * DF's six candidate pools: a sex, crossed with which sexes that figure would marry.
	 *
	 * <p>Three interest cases and not four — a figure who would marry neither sex belongs to no
	 * bucket, which is why {@link #of(Sex, Orientation)} answers with an {@link Optional}.
	 *
	 * <p><b>{@link #marries(Bucket)} is symmetric</b>, and it has to be: interest is not assumed
	 * mutual (§C2), so a bucket accepts another only when both would marry on the axis their sexes
	 * put them on. That makes the second draw's union the exact set of people the first figure and
	 * they would both say yes to, which is what leaves the gate's orientation check with nothing to
	 * refuse.
	 */
	public enum Bucket {
		MALE_SAME_SEX(Sex.MALE, true, false),
		MALE_OTHER_SEX(Sex.MALE, false, true),
		MALE_EITHER(Sex.MALE, true, true),
		FEMALE_SAME_SEX(Sex.FEMALE, true, false),
		FEMALE_OTHER_SEX(Sex.FEMALE, false, true),
		FEMALE_EITHER(Sex.FEMALE, true, true);

		private final Sex sex;
		private final boolean marriesSameSex;
		private final boolean marriesOtherSex;

		Bucket(Sex sex, boolean marriesSameSex, boolean marriesOtherSex) {
			this.sex = sex;
			this.marriesSameSex = marriesSameSex;
			this.marriesOtherSex = marriesOtherSex;
		}

		/** Which of the six a figure of this sex and this orientation is in, if any. */
		public static Optional<Bucket> of(Sex sex, Orientation orientation) {
			Objects.requireNonNull(sex, "sex");
			Objects.requireNonNull(orientation, "orientation");

			boolean same = orientation.marries(Attraction.SAME_SEX);
			boolean other = orientation.marries(Attraction.OTHER_SEX);

			for (Bucket bucket : values()) {
				if (bucket.sex == sex && bucket.marriesSameSex == same
						&& bucket.marriesOtherSex == other) {
					return Optional.of(bucket);
				}
			}

			return Optional.empty();
		}

		public Sex sex() {
			return sex;
		}

		/** Whether a figure of this bucket and one of {@code other} would both marry the other. */
		public boolean marries(Bucket other) {
			Objects.requireNonNull(other, "other");

			return sex == other.sex ? marriesSameSex && other.marriesSameSex
					: marriesOtherSex && other.marriesOtherSex;
		}
	}
}
