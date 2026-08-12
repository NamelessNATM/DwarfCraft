package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.work.Authorship;
import com.dwarfcraft.sim.work.ContentLedger;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The global registry of locatable objects, and the only way in is the one door (§2.4).
 *
 * <p><b>The resolve contract (§S2.3).</b> Every read here returns a record or a well-formed
 * absence. None of them fails, none of them throws, and none of them triggers a region load — the
 * ledger is always resident and holds no region storage at all.
 *
 * <p><b>Absence is the common case and the designed one.</b> Most works have no proxy: worldgen
 * composition mints one and live composition does not, so a book written during play answers
 * "nowhere" to every question about where it is, permanently. That is silence rather than a
 * failure, and callers must not treat it as one.
 *
 * <p>Cheap to build: it wraps the already-loaded records. Callers make one per use rather than
 * holding it across ticks. Server thread only.
 */
public final class ArtifactLedger {
	private final ArtifactLedgerData data;

	public ArtifactLedger(ArtifactLedgerData data) {
		this.data = Objects.requireNonNull(data, "data");
	}

	/** What is recorded about {@code id}, or nothing at all. */
	public Optional<ArtifactRecord> resolve(ArtifactId id) {
		return data.find(id);
	}

	/**
	 * The locatable proxy for {@code work}, if it has one — the question "is this book findable at
	 * all", asked once, in the one place that can answer it.
	 */
	public Optional<ArtifactRecord> proxyFor(WorkId work) {
		return data.findProxy(work);
	}

	/** Whether anything is recorded under {@code id}. Also never loads a region. */
	public boolean isRecorded(ArtifactId id) {
		return data.contains(id);
	}

	/** How many locatable objects exist. The size of the belief layer's bounded set. */
	public int size() {
		return data.size();
	}

	/**
	 * The proxied originals of works composed at {@code site}, ordered by id — what a realisation of
	 * that place has to put somewhere (§2.4).
	 *
	 * <p><b>Existence is persisted here; placement is not.</b> The ledger says this object exists and
	 * which work it carries, and where it sits is settled when the place is realised and derived
	 * again the next time (§S6.2). That is why this answers with records rather than positions: a
	 * position stored here would be region state living in a global ledger, and it would have to be
	 * kept true through every drop and re-derivation of the region it named.
	 *
	 * <p>The composing site is read off the work rather than kept on the artifact. An artifact is a
	 * locatable object and where it <em>was made</em> is not where it is, so the field would be a
	 * second, weaker answer to a question the content record already settles permanently — and it
	 * would be the one that disagreed after §2.6's misattribution.
	 *
	 * <p>A scan of the whole ledger, and that is affordable for exactly the reason the proxy set
	 * exists: worldgen composition mints these and live composition does not, so the population is a
	 * small bounded set rather than one record per book. It is asked once when a place is realised,
	 * never per tick.
	 */
	public List<ArtifactRecord> originalsFrom(SiteId site, ContentLedger content) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(content, "content");

		List<ArtifactRecord> originals = new ArrayList<>();

		for (ArtifactRecord record : data.entries()) {
			if (content.resolve(record.proxies())
					.filter(work -> work.composedAt().equals(site))
					.isPresent()) {
				originals.add(record);
			}
		}

		return List.copyOf(originals);
	}

	/**
	 * Everything anyone believes about where {@code work} is — §2.4's sentence, as a method.
	 *
	 * <p>Asking after a book resolves as an artifact question: the proxy is looked up, and whatever
	 * is believed about <em>it</em> is what comes back. A work with no proxy has nothing to be asked
	 * about and the answer is an empty list, which is the distinct refusal §S1 asks for rather than
	 * a guess or a bare prior. There is no fallback path here on purpose — a lookup that answered
	 * from the content record when the proxy was missing would make every book locatable and delete
	 * the bound this class exists to keep.
	 *
	 * <p>Several claims, with no indication of which is right. Two holders disagreeing about where a
	 * famous book lies is the ordinary state of the world (§S12.2), and picking a winner here would
	 * be this ledger claiming a truth it does not hold.
	 */
	public List<Claim<?>> whereabouts(WorkId work, ClaimLedger beliefs) {
		Objects.requireNonNull(work, "work");
		Objects.requireNonNull(beliefs, "beliefs");

		return proxyFor(work)
				.map(proxy -> beliefs.claimsAbout(proxy.id()))
				.orElseGet(List::of);
	}

	/**
	 * Files what {@code holder} says about who wrote {@code work} — <b>the one door contested
	 * authorship comes through, and the place §2.6's bound is kept</b>.
	 *
	 * <p>Misattribution is bounded to works with a locatable proxy. Only famous books have contested
	 * authorship; nobody argues about who wrote a village ledger, and a world where every work could
	 * carry per-holder attribution would have the expensive belief layer attached to one record per
	 * book instead of to the small set this ledger holds (§2.4). So the bound is a refusal here
	 * rather than a convention: an unproxied work cannot be the subject of one of these at all.
	 *
	 * <p>It lives on this class for the reason {@link #whereabouts} does — the proxy is what is being
	 * checked, and this is the only thing that knows. The claim itself is about the <em>work</em>,
	 * not about the artifact: where a famous book lies is a question about the object, and who wrote
	 * the text is a question about the text, and the two would have to be told apart again by every
	 * reader if they shared a subject.
	 *
	 * <p>Nothing about the content record changes, now or ever. The composer stays on it and
	 * {@link com.dwarfcraft.sim.work.Authorship#recorded} goes on answering with them, which is what
	 * makes a better-informed scholar able to correct the world rather than merely disagree with it.
	 *
	 * @return what the holder holds about the work's author afterwards, which is the claim just made
	 *     unless they already held something more recent — {@link ClaimLedger#hear}'s own contract
	 * @throws IllegalArgumentException if {@code work} has no locatable proxy
	 */
	public Optional<Claim<FigureId>> attribute(WorkId work, FigureId author, HolderId holder,
			int asOf, ClaimLedger beliefs) {
		Objects.requireNonNull(work, "work");
		Objects.requireNonNull(author, "author");
		Objects.requireNonNull(holder, "holder");
		Objects.requireNonNull(beliefs, "beliefs");

		if (proxyFor(work).isEmpty()) {
			throw new IllegalArgumentException("work " + work.display() + " has no locatable proxy, "
					+ "so nobody argues about who wrote it; contested authorship is bounded to "
					+ "proxied works (§2.6)");
		}

		return beliefs.hear(new Claim<>(Authorship.of(work), author, asOf, holder));
	}

	/**
	 * Enters a proxy minted by worldgen composition (§2.4).
	 *
	 * <p>The argument is the point: {@link Proxied} cannot be built outside its own package, so this
	 * method is unreachable from a live composition path however the code around it grows.
	 *
	 * <p>Registering the identical record twice is a no-op, so a retried generation pass installs
	 * what it installed before. Registering a <em>different</em> record under an id the ledger holds
	 * throws, for the reason the content ledger throws: the id is what claims about this object are
	 * filed under, and overwriting would silently reassign everything anyone believes.
	 */
	public void register(Proxied proxied) {
		Objects.requireNonNull(proxied, "proxied");

		ArtifactRecord record = proxied.record();
		Optional<ArtifactRecord> existing = data.find(record.id());

		if (existing.isPresent()) {
			if (!existing.get().equals(record)) {
				throw new IllegalArgumentException("artifact " + record.id().display()
						+ " is already recorded as " + existing.get() + " and cannot be re-registered "
						+ "as " + record + "; every belief about that object is filed under the id");
			}

			return;
		}

		Optional<ArtifactRecord> proxy = data.findProxy(record.proxies());

		if (proxy.isPresent()) {
			// Two proxies for one work is two places for one book to be, and every later ask would
			// answer from whichever the index happened to hold. A second pass over the same region
			// derives the same id and lands in the no-op above; arriving here means two different
			// ids were allocated for one work.
			throw new IllegalArgumentException("work " + record.proxies().display()
					+ " is already proxied by " + proxy.get().id().display()
					+ " and cannot also be proxied by " + record.id().display());
		}

		data.put(record);
	}
}
