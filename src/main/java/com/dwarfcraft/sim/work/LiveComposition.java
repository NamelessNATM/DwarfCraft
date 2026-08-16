package com.dwarfcraft.sim.work;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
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
 * <p><b>It applies no per-author cap, and neither does the generation clock any more.</b> The
 * three-works limit was a misreading of DF's carried-artifact count and is deleted (§2.4); what
 * bounds generation is who is eligible to write at all, and §2.7 is explicit that the live clock has
 * no equivalent — writing is unbounded here and propagation is capped, so a cap on composing would
 * be the wrong half of that sentence. There is no constant below and there must not be one.
 *
 * <p>Cheap to build: it wraps a resident ledger and two seams. Callers make one per use rather than
 * holding it across ticks. Server thread only, like every other ledger operation.
 */
public final class LiveComposition {
	private final ContentLedger content;
	private final long worldSeed;
	private final Titles titles;
	private final Judge judge;
	private final Forms forms;
	private final References references;
	private final Agendas agendas;

	/**
	 * Composition during play in a running world (§2.7) — the production wiring, and the live half of
	 * §2.2's pipeline.
	 *
	 * <p>What this supplies is everything a <em>world</em> knows and a caller should not have to
	 * assemble: the resident content ledger, the seed live work ids are derived from, the loaded
	 * forms and text sets a title is generated through, and the judgement roll. What it does not
	 * supply is the three seams that resolve a <em>figure</em> — what they know, what they may write
	 * about, what they hold — because those are answered by a different ledger per caller and a
	 * factory guessing one would be the composer reading a store its caller is not writing to.
	 *
	 * <p>Server thread only, and cheap enough to build per composition: the tables are the loaders'
	 * own snapshots and nothing here copies one.
	 */
	public static LiveComposition inWorld(ServerLevel level, Forms forms, References references,
			Agendas agendas) {
		Objects.requireNonNull(level, "level");

		// The loaded tables, read at the moment of writing rather than held: a reload between two
		// books is a pack edit, and the second book is supposed to be titled out of the new file.
		Titles titles = Titles.generated(DwarfCraft.contentFormLoader().forms(),
				DwarfCraft.textSetLoader().sets(), Titles.Subjects.none());

		return new LiveComposition(ContentLedgerStorage.ledger(level.getServer()), level.getSeed(),
				titles, Judge.rolled(), forms, references, agendas);
	}

	/** Composition during play, about nothing: a caller with no event log to choose a subject from. */
	public LiveComposition(ContentLedger content, long worldSeed, Titles titles, Judge judge,
			Forms forms) {
		this(content, worldSeed, titles, judge, forms, References.none(), Agendas.none());
	}

	/** The same, arguing nothing: a caller with no value registry to draw an agenda from (§2.4). */
	public LiveComposition(ContentLedger content, long worldSeed, Titles titles, Judge judge,
			Forms forms, References references) {
		this(content, worldSeed, titles, judge, forms, references, Agendas.none());
	}

	public LiveComposition(ContentLedger content, long worldSeed, Titles titles, Judge judge,
			Forms forms, References references, Agendas agendas) {
		this.content = Objects.requireNonNull(content, "content");
		this.worldSeed = worldSeed;
		this.titles = Objects.requireNonNull(titles, "titles");
		this.judge = Objects.requireNonNull(judge, "judge");
		this.forms = Objects.requireNonNull(forms, "forms");
		this.references = Objects.requireNonNull(references, "references");
		this.agendas = Objects.requireNonNull(agendas, "agendas");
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
	 *
	 * <p><b>Empty is the one refusal, and it is the generation clock's refusal unchanged</b>
	 * ({@link Forms}): an author the world holds no knowledge record for composes nothing, here as
	 * there. It applies to a player's own figure exactly as it applies to a scribe, which is the
	 * §2.7 property this class exists to keep — a rule that exempted the live clock would be a
	 * player's book distinguishable by the fact that it was allowed to exist.
	 *
	 * @return the new work, or empty if its author has no knowledge record
	 */
	public Optional<WrittenContent> compose(FigureId author, int practice, SiteId site, int year,
			RandomSource random) {
		Objects.requireNonNull(author, "author");
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(random, "random");

		if (practice < 0) {
			throw new IllegalArgumentException(author.display() + " composed a work having written "
					+ practice + " before; a tally of works is not a signed quantity");
		}

		// Chosen from the author by the same rule the generation clock uses, and drawn before the id
		// for the same reason: a refusal here is a work that never was, and a live work id consumed
		// by one would be a hole in the world's own ordinal space (§2.4).
		Optional<Identifier> form = forms.form(author, random);

		if (form.isEmpty()) {
			return Optional.empty();
		}

		WorkId id = content.nextLiveWorkId(worldSeed);

		// The same order as the generation clock's, through the same seam: subject, then title
		// (§2.2). One data path and no distinction — a live work chooses what it is about by the rule
		// every other work does.
		List<ContentReference> about = references.about(author, form.get(), random);

		// Appended after the title is drawn, in that order, by the same seam the generation clock
		// uses (§2.4). One data path and no distinction: a player's work argues by the same rule.
		WrittenContent work = new WrittenContent(id, titles.title(form.get(), about, year, random),
				Optional.of(author), form.get(), agendas.arguing(about, author, form.get(), random),
				site, year, judge.judge(practice, year, random));

		content.register(work);
		return Optional.of(work);
	}
}
