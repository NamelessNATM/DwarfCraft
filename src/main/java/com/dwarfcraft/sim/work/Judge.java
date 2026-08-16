package com.dwarfcraft.sim.work;

import net.minecraft.util.RandomSource;

/**
 * What decides how a work came out (§S9.1, §2.6). A seam beside {@link Titles} and
 * {@link RegionLibrary.Authors}, for the same reason those are seams: the stage owns the decision
 * that somebody wrote something, and the implementation owns what was written.
 *
 * <p><b>Quality is a roll, and the author is a modifier on it.</b> That is DF's shape — a book
 * "makes a roll against the author's skill roll when they wrote it" — and it is the shape worth
 * adopting, because the alternative collapses under §2.6. Quality is one of the signals a player is
 * asked to weigh off a title page; if it were derived from something fixed about the author, an
 * author's works would all carry near-identical numbers and the signal would silently be
 * <em>whose</em> book this is rather than <em>how good</em> it is. Rolling per work is what makes it
 * a fact about the work.
 *
 * <p><b>Length is not judged here, and never was really judgeable.</b> How long a work runs is how
 * much its author had to say, which {@link Pages} measures off the narration (§2.3). This used to
 * roll a page count beside the quality, and that number decided how many physical volumes a
 * composition bound into — a roll deciding how many books ended up in the world, against a text
 * that did not exist yet. Now that the text does, the measurement replaces the judgement.
 */
@FunctionalInterface
public interface Judge {
	/**
	 * What one previous work is worth on the quality scale. Small, so that it shifts the roll rather
	 * than replacing it: this was sized when three works were the most anyone could write, and now
	 * that nothing caps authorship a prolific author's later works do drift toward the top of the
	 * scale. That is a tuning question for the quality curve (§2.6) and not a reason to bound
	 * production here — the modifier is read after a work is composed, and refusing to compose is
	 * the eligibility gate's job (§2.4).
	 */
	int PRACTICE_SHIFT = 8;

	/**
	 * How a work composed by {@code practice}-experienced hands in {@code year} came out.
	 *
	 * <p>{@code practice} is how many works this author has already composed — the {@code
	 * composed_work} tally, read here as a quality input and nowhere as a bound (§2.4). Zero for a
	 * first work and for one whose author was never recorded.
	 *
	 * <p>{@code random} is the composition's own stream, so the roll is reproducible: the same world
	 * regenerating the same region in the same year judges the same work the same way.
	 */
	Judgement judge(int practice, int year, RandomSource random);

	/**
	 * The shipped judge: a roll, shifted by how much the author has written before.
	 *
	 * <p><b>Practice stands in for skill, and is not a placeholder for it.</b> There is no skill
	 * system in this build to roll against, and inventing one here would be inventing a system
	 * rather than composing a work. What exists is a real, simulated, in-world measure of how much
	 * writing this person has done — the {@code composed_work} tally — and a scribe's third book
	 * being better than their first is the same claim a skill roll makes, from the one input the
	 * simulation already produces.
	 *
	 * <p>When Wordsmith and Writer land (DF splits artistry from clarity, and weights them by the
	 * work's form) the modifier is swapped and nothing stored changes meaning: the record holds the
	 * <em>outcome</em> of a roll either way, so the better modifier arrives without a migration.
	 *
	 * <p>The spread is deliberately wide. A narrow band around a mean would make every book roughly
	 * average, and a signal a player is meant to weigh has to be capable of being clearly good and
	 * clearly bad.
	 */
	static Judge rolled() {
		return (practice, year, random) -> {
			// The roll itself: uniform across the whole scale, so an unpractised hand can still
			// produce something remarkable and a practised one can still have a bad year. Fame is
			// copy count (§2.1) and is not this number; a work is not copied for being well made.
			int roll = random.nextInt(Judgement.MAX_QUALITY + 1);

			// What practice is worth, applied as a shift on the roll rather than as a floor under
			// it: a floor would make a practised author incapable of writing something poor, which
			// is a stronger claim than "they are usually better at it".
			int shift = practice * PRACTICE_SHIFT;

			int quality = Math.clamp((long) roll + shift, Judgement.MIN_QUALITY, Judgement.MAX_QUALITY);

			return new Judgement(quality);
		};
	}
}
