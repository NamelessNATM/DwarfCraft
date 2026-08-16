package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.work.Authorship;
import com.dwarfcraft.sim.work.Originals;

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
	 * Every object carrying {@code work} — the question "where is this book findable", asked once, in
	 * the one place that can answer it. Ordered by id, and empty for a work nothing locates.
	 *
	 * <p><b>A list because copying makes objects, not printings</b> (Artifacts §8.1). Worldgen
	 * composition mints the manuscript and every copy of it mints another, so a work that a monastery
	 * wanted for three centuries is findable in as many places as it was copied into. Nothing here
	 * ranks them and nothing marks one the original: they are separate objects that happen to carry
	 * the same text, which is the whole of what a copy is.
	 *
	 * <p>Absence stays the ordinary answer for a book written during play — live composition mints
	 * nothing (§2.4) — and it is silence rather than a failure.
	 */
	public List<ArtifactRecord> objectsOf(WorkId work) {
		return data.findObjects(work);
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
	 * The proxied originals shelved at {@code site}, ordered by id — what a realisation of that place
	 * has to put somewhere (§2.4).
	 *
	 * <p><b>The slot is the question.</b> Where a locatable object is is what {@link ArtifactRecord#where}
	 * says, and a placement pass that instead re-derived the site from
	 * {@link com.dwarfcraft.sim.work.WrittenContent#composedAt} would be reading authorship metadata as
	 * a location index: provenance lives in the event log and never in the slot. The two agreed while
	 * the mint was the slot's only writer, so the difference was invisible until it could disagree —
	 * and the first thing that makes them disagree is the ordinary case of an author walking off with
	 * the manuscript his village had nowhere to keep. That book is not in the ruin to be found, and
	 * this no longer lays it out there.
	 *
	 * <p>Only {@link Whereabouts.AtSite}. A carried book is on a person and travels with them, and a
	 * lost one is in no place the world can name — neither is on a shelf here, and answering with them
	 * would put an object a realisation cannot honestly place into the room anyway.
	 *
	 * <p><b>Nothing destroyed.</b> The record of a burned book goes on existing and goes on naming the
	 * site the book was at when it burned (§7.2), which is exactly what makes it a thing that
	 * <em>was</em> — and a realisation that read this list literally would put the object back in the
	 * room, undestroyed, every time somebody walked in. What is at a site is what is at a site; what
	 * happened there is the event log's answer and a book's.
	 *
	 * <p><b>Both placements, kept and scattered.</b> A crown lying where its bearer fell is at this
	 * site as much as one on its altar is, and the difference between them is <em>how</em> a
	 * realisation puts it down rather than whether this is the place that has to (Artifacts §5.2). A
	 * filter here would silently drop every dropped object out of the world at the moment somebody
	 * walked in to look for it.
	 *
	 * <p><b>Existence is persisted here; placement is not.</b> The ledger says this object exists,
	 * which work it carries and which <em>place</em> holds it; which room, chest or shelf within that
	 * place is settled when the region is realised and derived again the next time (§S6.2). That is
	 * why this answers with records rather than positions: a position stored here would be region
	 * state living in a global ledger, and it would have to be kept true through every drop and
	 * re-derivation of the region it named.
	 *
	 * <p>A scan of the whole ledger, and that is affordable for exactly the reason the proxy set
	 * exists: worldgen composition mints these and live composition does not, so the population is a
	 * small bounded set rather than one record per book. It is asked once when a place is realised,
	 * never per tick.
	 */
	public List<ArtifactRecord> originalsAt(SiteId site) {
		Objects.requireNonNull(site, "site");

		List<ArtifactRecord> originals = new ArrayList<>();

		for (ArtifactRecord record : data.entries()) {
			if (!record.isDestroyed() && record.where() instanceof Whereabouts.AtSite shelved
					&& shelved.site().equals(site)) {
				originals.add(record);
			}
		}

		return List.copyOf(originals);
	}

	/**
	 * This ledger as the question a shelf asks it: where each work's first copy lies (§2.4).
	 *
	 * <p>Both halves read {@link ArtifactRecord#where} and nothing else, so a shelf folded over this
	 * cannot arrive at a place the slot does not name. That is the point of handing the seam out from
	 * here rather than letting {@link com.dwarfcraft.sim.work.SiteLibrary} hold a ledger: there is one
	 * reader of the slot, and a second answer to what is at a site has nowhere to come from.
	 *
	 * <p>A view rather than a copy — it reads through to the ledger, so a proxy moved after this was
	 * taken moves on this too.
	 */
	public Originals originals() {
		return new Originals() {
			@Override
			public List<WorkId> at(SiteId site) {
				List<WorkId> works = new ArrayList<>();

				for (ArtifactRecord original : originalsAt(site)) {
					// A shelf holds texts. Anything else named and lying at this site is a thing in
					// the room, and a room's contents are the realisation's question, not a library's.
					original.proxies().ifPresent(works::add);
				}

				return List.copyOf(works);
			}

			@Override
			public boolean isLocatable(WorkId work) {
				return !objectsOf(work).isEmpty();
			}
		};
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

		List<Claim<?>> said = new ArrayList<>();

		// Every object carrying it, because every copy is one (§8.1). A book copied into three
		// libraries is three things to have heard about, and answering from one of them would report
		// the world as silent about the two a rumour actually named.
		for (ArtifactRecord object : objectsOf(work)) {
			said.addAll(beliefs.claimsAbout(object.id()));
		}

		return List.copyOf(said);
	}

	/**
	 * Where {@code knower} thinks {@code artifact} is — <b>§6.2's composition, as a method</b>.
	 *
	 * <p>The census under whatever that knower has heard, assembled per ask and never stored; see
	 * {@link LastSeen} for the walk. Nothing recorded under the id is an empty answer rather than a
	 * failure, on this class's ordinary resolve contract: a belief about an object the world has no
	 * record of is a belief with nothing beneath it.
	 *
	 * <p>Unlike {@link #whereabouts}, which hands back everything anyone has said with no indication
	 * of which is right, this picks one — because it is being asked on behalf of somebody, and what
	 * a knower would answer is exactly one thing or nothing. Neither is the truth: where the object
	 * actually is is {@link ArtifactRecord#where}, and no belief here reads it.
	 */
	public Optional<LastSeen> lastSeen(ArtifactId artifact, HolderId knower, ClaimLedger beliefs) {
		Objects.requireNonNull(artifact, "artifact");
		Objects.requireNonNull(knower, "knower");
		Objects.requireNonNull(beliefs, "beliefs");

		return data.find(artifact).flatMap(record -> LastSeen.composed(record, knower, beliefs));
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

		if (objectsOf(work).isEmpty()) {
			throw new IllegalArgumentException("work " + work.display() + " has no locatable proxy, "
					+ "so nobody argues about who wrote it; contested authorship is bounded to "
					+ "proxied works (§2.6)");
		}

		return beliefs.hear(new Claim<>(Authorship.of(work), author, asOf, holder));
	}

	/**
	 * Everywhere {@code id} has been since it was minted, oldest first — <b>provenance, as the query
	 * §2.4 says it is</b>.
	 *
	 * <p>Empty for an object nothing has ever moved, which is most of them and is not an absence of
	 * information: a book still on the shelf it was written on has a history, and the history is that
	 * nothing happened to it. The mint is not in the log either — where a thing started is
	 * {@link Displacement#from} on its first move, and for an object that never moved it is the slot.
	 */
	public List<Displacement> historyOf(ArtifactId id) {
		return data.movesOf(id);
	}

	/**
	 * Moves an object and stamps the move (§2.4), and answers whether anything changed.
	 *
	 * <p><b>The slot is rewritten first and the row appended second, and the order is load-bearing.</b>
	 * {@link Displacement} carries where the object ended up, so a row stamped before the rewrite
	 * would be recording an intention rather than an outcome — and any later writer that failed
	 * between the two would leave a log claiming a move the world never made.
	 *
	 * <p><b>Re-installing a move already made is a no-op</b>, which is what makes a region committed
	 * twice install one history rather than two (§S4.5). It is recognised two ways, and it needs
	 * both. The destination answers it for an object whose whole history is this row: the second
	 * install arrives with an origin the object has already left, so a comparison against
	 * {@link Displacement#from} alone would read the re-commit as a contradiction. <b>The log answers
	 * it for an object that moved more than once</b> — a book bequeathed and then buried is at the
	 * end of its trail, so replaying the head of that trail matches neither its origin nor its
	 * destination, and the destination test alone reads the replay as a conflicting writer. Asked of
	 * the log rather than of the slot, because what the question actually is is <em>has this already
	 * been recorded</em>, and the slot only ever knew the answer for trails of length one.
	 *
	 * <p><b>An identical row is therefore recorded once, and one real case is lost to that.</b> An
	 * object moved from A to B twice in the same year — which needs a move back in between — writes
	 * its second crossing into a log that already holds an indistinguishable row. That is the cost of
	 * making a re-commit safe, it is smaller than the alternative, and it is stated rather than left
	 * for somebody to find: the log's rows carry no identity of their own, so nothing here can tell a
	 * replay from a repetition.
	 *
	 * <p>Anything else is refused. An object that is neither where the move says it was nor where the
	 * move would put it has been moved by somebody else in between, and applying this on top would
	 * silently overwrite whatever that was — the ledger has no way to know which of the two is the
	 * later truth, so it says so instead of choosing.
	 *
	 * @throws IllegalArgumentException if nothing is recorded under the id the move names
	 * @throws IllegalStateException if the object is somewhere neither end of the move names
	 */
	public boolean displace(Displacement move) {
		Objects.requireNonNull(move, "move");

		ArtifactRecord record = data.find(move.artifact()).orElseThrow(
				() -> new IllegalArgumentException("nothing is recorded under "
						+ move.artifact().display() + ", so there is no object for " + move
						+ " to move; a displacement is a transition of a slot that exists"));

		if (record.where().equals(move.to()) || data.movesOf(move.artifact()).contains(move)) {
			return false;
		}

		// After the replay tests, so a region committed twice is still a no-op rather than a throw.
		if (record.isDestroyed()) {
			throw new IllegalStateException("artifact " + move.artifact().display() + " was destroyed "
					+ "as " + record.destroyed().orElseThrow() + " and " + move + " moves it; the slot "
					+ "of an object that no longer exists is where it was when it went (§7.2)");
		}

		if (!record.where().equals(move.from())) {
			throw new IllegalStateException("artifact " + move.artifact().display() + " is " + record
					+ ", but " + move + " expects it to be " + move.from() + "; something else moved "
					+ "it in between and this ledger cannot say which of the two happened later");
		}

		// Rewrite, then stamp. Both halves are here so that no caller can do one of them.
		data.put(record.movedTo(move.to()));
		data.append(move);
		return true;
	}

	/**
	 * Every form {@code id} has taken, oldest first (Artifacts §8.2).
	 *
	 * <p>Empty for the great majority of objects, and that is not an absence of information: a crown
	 * nobody ever reforged has a history, and the history is that it has always been a crown. The form
	 * it started as is {@link Transformation#from} on its first row, and for an object that never
	 * changed it is {@link ArtifactRecord#item} — the same shape the displacement trail has, for the
	 * same reason.
	 */
	public List<Transformation> formsOf(ArtifactId id) {
		return data.formsOf(id);
	}

	/**
	 * <b>Transforms an object and stamps the change</b> (Artifacts §8.2), and answers whether anything
	 * changed here.
	 *
	 * <p><b>The name and the record survive.</b> Nothing is minted, nothing is destroyed and no id is
	 * allocated: one slot on one record is rewritten, and this row is the account of the rewrite. A
	 * player who names a weapon, upgrades it and loses the name has found a bug rather than learned a
	 * rule, and this method is where that sentence is true.
	 *
	 * <p><b>The slot is rewritten first and the row appended second</b>, for the reason
	 * {@link #displace} does it that way round: the row records an outcome, and a writer that failed
	 * between the two halves would otherwise leave a log claiming a transformation the world never
	 * made. Both halves are here so that no caller can do one of them.
	 *
	 * <p><b>Re-applying a transformation already made is a no-op</b>, recognised the two ways a
	 * replayed move is: the current form answers it for an object whose whole history is this row, and
	 * the log answers it for one that has been reforged more than once. Neither test alone is enough,
	 * and the cost is the same one the move log pays — two identical rows in one year are recorded
	 * once, because a row carries no identity of its own.
	 *
	 * <p><b>A destroyed object refuses, after the replay tests.</b> Nothing reforges a thing that no
	 * longer exists, and the ordering keeps a re-commit a no-op rather than a throw — the same
	 * arrangement {@link #displace} has, and for the same reason (§S4.5).
	 *
	 * @throws IllegalArgumentException if nothing is recorded under the id the row names
	 * @throws IllegalStateException if the object was destroyed, or is currently some form neither
	 *     end of the row names — something else reforged it in between, and this ledger cannot say
	 *     which of the two happened later
	 */
	public boolean transform(Transformation change) {
		Objects.requireNonNull(change, "change");

		ArtifactRecord record = data.find(change.artifact()).orElseThrow(
				() -> new IllegalArgumentException("nothing is recorded under "
						+ change.artifact().display() + ", so there is no object for " + change
						+ " to reform; a transformation is a transition of a slot that exists"));

		if (record.item().equals(change.to()) || data.formsOf(change.artifact()).contains(change)) {
			return false;
		}

		// After the replay tests, so a region committed twice is still a no-op rather than a throw.
		if (record.isDestroyed()) {
			throw new IllegalStateException("artifact " + change.artifact().display() + " was destroyed "
					+ "as " + record.destroyed().orElseThrow() + " and " + change + " reforges it; what "
					+ "survives a destroyed object is the account of what it was (§7.2)");
		}

		if (!record.item().equals(change.from())) {
			throw new IllegalStateException("artifact " + change.artifact().display() + " is " + record
					+ ", but " + change + " expects it to be " + change.from() + "; something else "
					+ "reformed it in between and this ledger cannot say which of the two happened later");
		}

		// Rewrite, then stamp. Both halves are here so that no caller can do one of them.
		data.put(record.became(change.to()));
		data.append(change);
		return true;
	}

	/**
	 * <b>The destroy path: the item is gone and the record is not</b> (Artifacts §7.1, §7.2).
	 *
	 * <p>An artifact wears and burns like any other item — there is no durability immunity anywhere in
	 * this mod, and no fire immunity — because the protection §7.1 asks for is bought here instead. The
	 * entry stays, with a dated event on it, and the object becomes a thing that <em>was</em>: still
	 * named, still made by somebody, still last at the place it was last at, still wanted by whoever
	 * wanted it. <b>Nothing is removed from this ledger, by this method or by any other</b>, which is
	 * the invariant §7.5 says must be declared at the destroy path rather than inherited from a caller
	 * that happens never to delete: the wear path will have more entry points than it has today, and a
	 * guard that holds by coincidence breaks silently the first time one of them skips the timer.
	 *
	 * <p><b>The world learns it is gone as an ordinary rumour</b> (§7.3). There is no separate
	 * <em>tell everyone</em> channel and this writes to no shared prior: what it files is a withdrawal
	 * into the pool of whoever was there — the site that held the object, or the figure who was
	 * carrying it — and it travels from there like any other news, or does not. That is the whole
	 * mechanism by which anybody ever stops believing the thing is where the census left it (§6.1), and
	 * it is why the withdrawal is dated to the year the object went rather than to any learning-time.
	 *
	 * <p><b>Subject-wide, not one aspect.</b> A knower who has learned an object was destroyed has not
	 * merely stopped knowing where it is; there is nothing left about it that a sighting could refresh.
	 * An aspect minted later would otherwise still be answered by a knower who had already stopped
	 * answering.
	 *
	 * <p><b>An object nowhere the world can name files nothing</b>, and that is not a gap. A local pool
	 * is a place the news starts from, and a thing that was in no place and no hands when it went was
	 * seen by nobody: filing that withdrawal somewhere anyway would be the broadcast §7.3 refuses,
	 * picked at random.
	 *
	 * <p><b>Destroying the same object the same way twice is a no-op</b>, for the reason a replayed
	 * displacement is: a founding pass run over one region twice must install one history. Destroying
	 * it a <em>different</em> way throws — {@link ArtifactRecord#destroy} refuses the second write, and
	 * two dated accounts of one ending is a caller that has lost track of what it already filed.
	 *
	 * @param event why it is gone. §7.4's asymmetry is in the factories on {@link Destruction}: the
	 *     founding names the hand and the place, and a live path has no argument through which it
	 *     could name either
	 * @return the record as it now stands — destroyed, and still here
	 * @throws IllegalArgumentException if nothing is recorded under {@code artifact}
	 * @throws IllegalStateException if the object has already been destroyed some other way
	 */
	public ArtifactRecord destroy(ArtifactId artifact, Destruction event, ClaimLedger pools) {
		Objects.requireNonNull(artifact, "artifact");
		Objects.requireNonNull(event, "event");
		Objects.requireNonNull(pools, "pools");

		ArtifactRecord record = data.find(artifact).orElseThrow(
				() -> new IllegalArgumentException("nothing is recorded under " + artifact.display()
						+ ", so there is no object for " + event + " to end; what survives a destroyed "
						+ "item is its record, and this one was never minted"));

		if (record.destroyed().equals(Optional.of(event))) {
			return record;
		}

		// The record is rewritten and never dropped. Everything else on it stays true of a thing that
		// no longer exists, which is what makes the entry worth keeping at all.
		ArtifactRecord ended = record.destroy(event);
		data.put(ended);

		localPool(record.where())
				.ifPresent(there -> pools.retractEverything(there, artifact, event.year()));

		return ended;
	}

	/**
	 * Whose pool the news of a destruction starts in: the place that held the object, or the person
	 * who was carrying it (§7.3).
	 *
	 * <p>Read off the slot rather than off the event, so this cannot file into a pool the object was
	 * not in. A founding act names the place it happened, and where the <em>object</em> was is what the
	 * slot says — for a crown on a man who died in the sacked hold, those are two different knowers
	 * and the carrier is the one who was there.
	 */
	private static Optional<HolderId> localPool(Whereabouts where) {
		return switch (where) {
			case Whereabouts.AtSite at -> Optional.of(HolderId.of(at.site()));
			case Whereabouts.Carried carried -> Optional.of(HolderId.of(carried.holder()));
			case Whereabouts.Nowhere ignored -> Optional.empty();
		};
	}

	/**
	 * A civilization claims {@code artifact} — <b>one of the two doors a claim comes through</b>
	 * (Artifacts §4).
	 *
	 * <p>Two doors rather than one taking a claimant, because the claimant's kind is what decides
	 * which claims are even sayable: a civilization holds regalia and relics, a figure holds a
	 * personal treasure, and {@link ArtifactClaim} refuses the crossings. A single door taking a
	 * {@link ClaimantId} would let a caller assemble either mistake and find out at runtime.
	 *
	 * <p><b>Re-claiming un-renounces.</b> A claimant who files again on an object they gave up gets
	 * the claim they had back, keeping the year they first filed it — see {@link
	 * ArtifactClaim#reclaimed}. Filing an identical claim twice changes nothing and writes nothing,
	 * which is what makes a founding pass run twice install one history rather than two (§S4.5).
	 *
	 * @param kind why they want it, read once when a motivation is created and then discarded
	 *     (Artifacts §4.2). Every claim the world files today is a {@link ClaimKind#treasure()}
	 *     (Artifacts §4.4); the parameter is here because the type belongs to the claim rather than
	 *     to the door, and a door that hardcoded one would have to be reopened to file the next
	 * @return the claim as it stands afterwards
	 * @throws IllegalArgumentException if nothing is recorded under {@code artifact}, or if a
	 *     civilization cannot hold a claim of that kind
	 */
	public ArtifactClaim claim(CivId civilization, ArtifactId artifact, ClaimKind kind, int year) {
		return file(ClaimantId.of(civilization), artifact, kind, year);
	}

	/** A figure claims {@code artifact}, personally. The other door — see {@link #claim(CivId, ArtifactId, ClaimKind, int)}. */
	public ArtifactClaim claim(FigureId figure, ArtifactId artifact, ClaimKind kind, int year) {
		return file(ClaimantId.of(figure), artifact, kind, year);
	}

	/**
	 * A civilization gives up its claim on {@code artifact} in {@code year}, and answers whether it
	 * held one to give up.
	 *
	 * <p>The claim is dated rather than deleted: the claimant keeps the whole span, and only the
	 * mirror on the record — which is who wants the thing <em>now</em> — loses the id (Artifacts
	 * §3.2). Renouncing what was never claimed, or what was already given up, is {@code false} and no
	 * write at all.
	 */
	public boolean renounce(CivId civilization, ArtifactId artifact, int year) {
		return drop(ClaimantId.of(civilization), artifact, year);
	}

	/** A figure gives up their claim. The other side of the other door. */
	public boolean renounce(FigureId figure, ArtifactId artifact, int year) {
		return drop(ClaimantId.of(figure), artifact, year);
	}

	/** Everything {@code civilization} has ever claimed, given-up claims included. */
	public List<ArtifactClaim> claimsBy(CivId civilization) {
		return data.claimsBy(ClaimantId.of(civilization));
	}

	/** Everything {@code figure} has ever claimed, given-up claims included. */
	public List<ArtifactClaim> claimsBy(FigureId figure) {
		return data.claimsBy(ClaimantId.of(figure));
	}

	/**
	 * Who wants {@code artifact} and why — <b>the outward walk, as a method</b> (Artifacts §3.2).
	 *
	 * <p>It reads the record's mirrored ids and resolves each one against the claimant side, which is
	 * the only way this question is answered anywhere: the type is on the claimant, and a reader that
	 * kept its own object-to-claim index here would be building the second copy the mirror exists to
	 * avoid.
	 *
	 * <p><b>An id that resolves to no claim is dropped, not repaired</b> (Artifacts §3.3). A record
	 * naming a claimant nothing can be read off is an ordinary state — the claimant may be dead,
	 * culled, or in a region that is not loaded — and every reader of a claim is expected to tolerate
	 * it rather than treat it as a broken record.
	 */
	public List<ArtifactClaim> claimsOn(ArtifactId artifact) {
		Objects.requireNonNull(artifact, "artifact");

		Optional<ArtifactRecord> record = data.find(artifact);

		if (record.isEmpty()) {
			return List.of();
		}

		List<ArtifactClaim> claims = new ArrayList<>();

		for (ClaimantId claimant : ClaimantId.of(record.get().claims())) {
			data.claimOf(claimant, artifact).ifPresent(claims::add);
		}

		return List.copyOf(claims);
	}

	/**
	 * The claim behind both doors.
	 *
	 * <p><b>The claimant's row is written first and the mirror second</b>, and the order is the one
	 * {@link #displace} argues for from the other end. The claim is the fact and the mirror is the
	 * index onto it, so a writer interrupted between the two leaves an object nobody appears to want
	 * — a truthful silence, which is what the record already says about an object with no claims.
	 * The other order leaves a record naming a claimant with nothing to read off them, and that is
	 * indistinguishable from the ordinary unloaded claimant §3.2 asks readers to tolerate.
	 */
	private ArtifactClaim file(ClaimantId claimant, ArtifactId artifact, ClaimKind kind, int year) {
		Objects.requireNonNull(artifact, "artifact");
		Objects.requireNonNull(kind, "kind");

		ArtifactRecord record = data.find(artifact).orElseThrow(
				() -> new IllegalArgumentException("nothing is recorded under " + artifact.display()
						+ ", so there is no object for " + claimant + " to claim; a claim names an "
						+ "object the world has minted"));

		Optional<ArtifactClaim> held = data.claimOf(claimant, artifact);
		ArtifactClaim claim = held
				.map(existing -> existing.reclaimed(kind))
				.orElseGet(() -> ArtifactClaim.filed(claimant, artifact, kind, year));

		if (held.isPresent() && held.get().equals(claim)) {
			return claim;
		}

		data.put(claim);
		mirror(record, claimant.addedTo(record.claims()));
		return claim;
	}

	/** Renouncing, behind both doors. */
	private boolean drop(ClaimantId claimant, ArtifactId artifact, int year) {
		Objects.requireNonNull(artifact, "artifact");

		Optional<ArtifactClaim> held = data.claimOf(claimant, artifact);

		if (held.isEmpty() || !held.get().isHeld()) {
			return false;
		}

		data.put(held.get().renounced(year));
		data.find(artifact).ifPresent(record -> mirror(record, claimant.removedFrom(record.claims())));
		return true;
	}

	/** Rewrites the record's claimant block, and only when the set actually changed. */
	private void mirror(ArtifactRecord record, Claimants claimants) {
		if (!record.claims().equals(claimants)) {
			data.put(record.claimedBy(claimants));
		}
	}

	/**
	 * Every record the world holds, ordered by id — for the one pass that has to walk all of them.
	 *
	 * <p>Package-private, and a scan of the whole table, which is affordable for the reason
	 * {@link #originalsAt} is: the proxy set is small and bounded by design. It is not public
	 * because a caller that wanted every record would almost always be building an index this
	 * ledger already holds, and the one legitimate reader — {@link CensusPass} — is a founding's
	 * last act rather than anything a tick does.
	 */
	List<ArtifactRecord> entries() {
		return data.entries();
	}

	/**
	 * Writes down where the world thinks {@code record} is (Artifacts §6.1) — <b>the census's one
	 * write, and the only one there will ever be for that object</b>.
	 *
	 * <p>Package-private and unreachable from outside this package, which is what keeps §6.1's
	 * "never updated again" a property of the code rather than a rule: the only caller is the pass
	 * that runs when the founding ends, and {@link ArtifactRecord#censused} refuses a second write
	 * even to it.
	 *
	 * <p>No displacement is stamped and none should be. The object did not move — the world merely
	 * wrote down what it believed, and a row in the provenance log saying so would be an event that
	 * never happened.
	 */
	void stamp(ArtifactRecord record, Census snapshot) {
		Objects.requireNonNull(record, "record");
		data.put(record.censused(snapshot));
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
		installRecord(proxied.record());
	}

	/**
	 * Enters a record, whatever minted it — <b>the one write of this table</b> (Artifacts §1).
	 *
	 * <p>Package-private, which is what makes minting rights membership of this package rather than
	 * a convention: {@link #register} reaches it for the worldgen proxy, {@link ArtifactMint} reaches
	 * it for everything the world names, and nothing outside can reach it at all.
	 *
	 * <p>The refusals are the mint's guarantee that a flagged item always has a record behind it. It
	 * throws before writing anything, so a caller that flags an item afterwards never flags one whose
	 * record was rejected.
	 */
	void installRecord(ArtifactRecord record) {
		Objects.requireNonNull(record, "record");

		Optional<ArtifactRecord> existing = data.find(record.id());

		if (existing.isPresent()) {
			if (!existing.get().equals(record)) {
				throw new IllegalArgumentException("artifact " + record.id().display()
						+ " is already recorded as " + existing.get() + " and cannot be re-registered "
						+ "as " + record + "; every belief about that object is filed under the id");
			}

			return;
		}

		// No refusal for a work that already has an object. That check was here while a work had one
		// object and a second record naming it meant two ids had been allocated for one book; a copy
		// is now its own artifact carrying the same text (Artifacts §8.1), so a chronicle in three
		// libraries is three records here and is meant to be. The id check above is what still
		// catches the double allocation — a re-run of a pass derives the same ids and lands in the
		// no-op, and two records under one id is the state that stays impossible.
		data.put(record);
	}
}
