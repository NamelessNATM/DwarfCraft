package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.work.SiteShelf;
import com.dwarfcraft.sim.work.Volumes;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * The one door into the artifact ledger, and the only place a {@link Proxied} exists (§2.4).
 *
 * <p>It is named for the clock it belongs to rather than for what it does, because which clock is
 * the whole content of the rule: <b>worldgen composition mints a proxy, live composition does
 * not.</b> A book written during play has an item and a content record, and nobody holding an
 * opinion about where it is — and that is DF's own asymmetry adopted deliberately, not an
 * unfinished half of the feature (§2.7).
 *
 * <p>Static and stateless. There is nothing to configure here and nothing to hold: minting a proxy
 * is a pure function of a work and an id, which is what lets a re-run of the same pass produce the
 * same proxy and makes the install idempotent for the same reason every other commit is (§S3.5).
 */
public final class WorldgenProxyMint {
	/**
	 * Why the naming happened (§1.0.1) — <b>a work being composed</b>, which is Artifacts §9.1's first
	 * founding trigger and the key a founding counts this mint's objects under.
	 *
	 * <p><b>It selects no register, and that is §8.1 rather than an omission.</b> A manuscript is
	 * known by its work, so its name is the work's own title and comes from the book registers; the
	 * occasion that does draw an object name is copying, because what a copy is called is a fact about
	 * the volume rather than about the text. So there is no {@code object_name/composition.txt} to
	 * ship, and a pack shipping one would be naming a manuscript twice.
	 */
	public static final Identifier OCCASION = DwarfCraft.id("composition");

	private WorldgenProxyMint() {
	}

	/**
	 * The proxy for a work the generation pass composed: the volume that carries its title page, and
	 * the title the world will know it by.
	 *
	 * <p>The first volume rather than all of them, and rather than a choice: an artifact is one
	 * locatable object (see {@link ArtifactRecord}), and for all but a very long work the first
	 * volume is the whole book.
	 *
	 * <p>Allocating the id is the caller's, minting is this class's. That is the same split as
	 * everywhere else in the region pipeline — an id costs nothing and promises nothing until a
	 * record carrying it is installed (§S3.4).
	 *
	 * <p>It starts where it was written when that place keeps books, and in its author's hands when
	 * it does not (§2.4). The mint is not privileged in saying so — it is only the first writer of a
	 * slot every later transition overwrites. Which site is read off the work rather than passed in,
	 * so the one thing that knows where a book was composed stays the one thing that says it, and a
	 * re-run of the pass stamps the same location for the same reason it mints the same id.
	 */
	public static Proxied forWorldgen(WrittenContent work, ArtifactId id, SiteShelf shelf) {
		Objects.requireNonNull(work, "work");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(shelf, "shelf");

		// The first volume, named directly rather than bound out of a whole work: the proxy is for
		// the object a player finds, and which volume that is does not depend on how long the work
		// narrates to this load. Minting must not need a narrator (§2.3).
		WorkCarrier first = WorkCarrier.of(work.id(), WorkCarrier.Excerpt.FIRST_VOLUME);
		return Proxied.of(OCCASION, ArtifactRecord.unclaimed(id, Named.text(first), work.title(),
				creation(work), origin(work, shelf)));
	}

	/**
	 * The act that named it: whose hand, which place, which year — <b>the founding's half of §7.4's
	 * asymmetry</b>, and it is filled here because this is the clock that knows.
	 *
	 * <p>All three are read off the work rather than passed in, for the reason the location is: the
	 * one thing that knows when a book was written is the record of the book. That also keeps the
	 * mint a pure function of a work, so a re-run of a pass stamps the same event and the re-commit
	 * lands in the ledger's no-op instead of installing a second history (§S3.5).
	 *
	 * <p><b>The author is optional on the content record and is not written as absent here to spare
	 * the caller a branch.</b> A pass that named one gets a creation event that names one; one that
	 * did not gets a place and a year, which is what an anonymous manuscript actually is. What must
	 * never happen is the founding declining to attribute a work it could attribute, because the live
	 * path does not attribute anything (Artifacts §7.4).
	 */
	private static Creation creation(WrittenContent work) {
		return work.author()
				.map(author -> Creation.byFigure(author, work.composedAt(), work.composedYear()))
				.orElseGet(() -> Creation.atSite(work.composedAt(), work.composedYear()));
	}

	/**
	 * Where a new work starts: §2.4's site-then-person, with the site question asked as whether the
	 * place keeps a library at all.
	 *
	 * <p><b>Composing already put a copy on that shelf</b> (§2.1), so the place has to hold more than
	 * this one book to be holding anything — a site whose whole literature is the manuscript just
	 * finished has nothing to shelve it in, and the author walks away with it. That is the design's
	 * "no eligible building", asked of what a place has actually kept rather than of a structure a
	 * global record has no business naming (§S6.2).
	 *
	 * <p><b>Asked in the year the work was written, not in the year the proxy is minted.</b> A pass
	 * mints at its freeze, and by then every settlement that ever wrote anything holds a literature —
	 * so a flat count makes the branch above unreachable and stamps every book in the world onto a
	 * shelf. The year is the work's own, which is why the mint stays a pure function of a work
	 * (§2.4).
	 *
	 * <p><b>The carried case is ordinary.</b> It is every first work of every quiet place, and it is
	 * what puts books on people rather than on shelves — which is what makes them travel, and die
	 * where their holder does.
	 *
	 * <p>Lost is the remaining case and not a failure: a work nowhere kept, by nobody the record
	 * names, is a work with no site to shelve it and no hands to leave it in. Worldgen composition
	 * always names an author, so nothing reaches it today; inventing a place for an anonymous
	 * manuscript would be the alternative, and that is a history the world never had.
	 *
	 * <p><b>Kept rather than scattered</b> (Artifacts §5.2), and the branch above is the argument for
	 * it: the site case is reached only when the place already holds a literature, which is what a
	 * building to keep it in means here. <b>This mint raises the flag for nothing</b>, and the writer
	 * that raises it is the one that has something lying on a floor to describe.
	 */
	private static Whereabouts origin(WrittenContent work, SiteShelf shelf) {
		if (shelf.volumes(work.composedAt(), work.composedYear()) > 1) {
			return Whereabouts.kept(work.composedAt());
		}

		return work.author().<Whereabouts>map(Whereabouts::carriedBy).orElseGet(Whereabouts::nowhere);
	}
}
