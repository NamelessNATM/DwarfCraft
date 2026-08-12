package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Composition during play (§2.7): somebody wrote something while the world was running, and the
 * ledger recorded it exactly as it records anything else.
 *
 * <p><b>One data path, no distinction.</b> This is the live clock's half of {@link Library#compose},
 * and it takes the same arguments in the same order, builds the same {@link WrittenContent} through
 * the same {@link Titles} and {@link Judge} seams, and enters it through the same
 * {@link ContentLedger#register}. What comes out is a record with a true author, a composition year
 * and a site of composition, and from that point it is the same object as any other work — no
 * flag, no source field, nothing that would let a reader, a byline, a shelf or a loot draw ask which
 * clock wrote it. That indistinguishability is the whole of §2.7 and is the reason this class holds
 * no state of its own to be different with.
 *
 * <p>The two clocks differ in exactly two places, and both are elsewhere:
 *
 * <ul>
 * <li><b>Where the id comes from.</b> A region derives ids from its own ordinal space; a live
 * composition has no region, so it names its work by the world through
 * {@link ContentLedger#nextLiveWorkId}. Both produce a plain {@link WorkId}.
 * <li><b>Where the record goes.</b> A region's work is scratch until the commit stage installs it
 * (§S7.4); this one is in the world's ledger when this call returns, because there is no pass to
 * commit and the world is already loaded. The same difference {@link ScribeCopy} has from
 * {@link Library#copy}.
 * </ul>
 *
 * <h2>What writing does not do</h2>
 *
 * <p><b>It mints no locatable proxy.</b> Worldgen composition mints one and live composition does
 * not (§2.4), so a work composed here has an author and a year and nobody holding an opinion about
 * where it is: asking after it resolves as an artifact question and silently has no answer. That is
 * enforced by the compiler and not by care — the token the artifact ledger demands cannot be built
 * outside the package that defines it, and this file cannot name that package at all
 * ({@code ProxyMintCallSiteTest}), so there is nothing here to leave out or to add back.
 *
 * <p><b>It puts no book in anyone's hands and no book in the world.</b> Nothing here binds volumes,
 * projects an item or writes a copy event. A work composed during play exists as a record and
 * nothing else until <em>a scribe copies it</em> ({@link ScribeCopy}), which is what makes
 * propagation earned and bounds it by how many scribes the world has rather than by how much a
 * player is willing to type (§2.7).
 *
 * <p><b>It applies no cap.</b> The three-works-per-author limit is the generation clock's, and it
 * lives in the {@code scribe} list's membership rule so that a fourth work is never composed rather
 * than composed and dropped (§2.4). §2.7 is explicit that the live clock has no equivalent: writing
 * is unbounded and propagation is capped, so a cap here would be the wrong half of that sentence.
 * There is no constant below and there must not be one.
 *
 * <p>Cheap to build: it wraps a resident ledger and two seams. Callers make one per use rather than
 * holding it across ticks. Server thread only, like every other ledger operation.
 */
public final class LiveComposition {
	private final ContentLedger content;
	private final long worldSeed;
	private final Titles titles;
	private final Judge judge;

	public LiveComposition(ContentLedger content, long worldSeed, Titles titles, Judge judge) {
		this.content = Objects.requireNonNull(content, "content");
		this.worldSeed = worldSeed;
		this.titles = Objects.requireNonNull(titles, "titles");
		this.judge = Objects.requireNonNull(judge, "judge");
	}

	/**
	 * {@code author} composes something at {@code site} in {@code year}, and the world's ledger holds
	 * it from here on.
	 *
	 * <p><b>The author is named by the caller</b>, exactly as {@link Library#compose} requires, and
	 * for a player-written work that name is the player's own historical figure (§1.4) rather than a
	 * proxy for one. Nothing here knows what kind of author it was handed, which is what keeps a
	 * player's book from being a second kind of book.
	 *
	 * <p>{@code practice} is how many works this author has composed before — what the judgement
	 * rolls against (§2.6). Read by the caller for the same reason the generation clock reads it in
	 * its stage rather than in its library: it is a tally somebody else already keeps, and a second
	 * place that counted it could disagree with it.
	 *
	 * <p>Returns the record rather than its id, because composition settles the content and the
	 * physical object together (§2.4) and the page count is what binds the one into the other. What a
	 * caller does <em>not</em> get is a book: turning this into volumes is
	 * {@link ScribeCopy}'s, later, if a scribe ever picks it up.
	 */
	public WrittenContent compose(FigureId author, int practice, SiteId site, int year,
			RandomSource random) {
		Objects.requireNonNull(author, "author");
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(random, "random");

		if (practice < 0) {
			throw new IllegalArgumentException(author.display() + " composed a work having written "
					+ practice + " before; a tally of works is not a signed quantity");
		}

		WorkId id = content.nextLiveWorkId(worldSeed);

		// The same placeholder form the generation clock stamps, named in one place rather than
		// restated here (§2.9, form classification): a work whose form differed by clock would be a
		// player's book distinguishable by the one field title selection reads.
		WrittenContent work = new WrittenContent(id, titles.title(year, random), Optional.of(author),
				RegionLibrary.MANUSCRIPT, List.of(), site, year, judge.judge(practice, year, random));

		content.register(work);
		return work;
	}
}
