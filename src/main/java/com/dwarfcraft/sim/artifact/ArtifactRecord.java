package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;
import java.util.Optional;

/**
 * One locatable object: the record that makes a thing findable at all (§2.4).
 *
 * <p>§2.4 splits the world's named things in two. A <b>knowledge object</b> is a membership set —
 * you know it or you do not — and a text is one of those: {@link com.dwarfcraft.sim.work.WrittenContent}
 * holds no location, true or believed, and deliberately never will. A <b>locatable object</b> gets
 * the expensive half: a global prior plus per-knower deltas, which is per-holder storage in the
 * claim ledger and a query that composes at ask time.
 *
 * <p>A famous book bridges the two by having one of these minted for it — a <b>locatable proxy</b>.
 * Asking where a book is then resolves as an artifact question against {@link #id}, and for any
 * book with no proxy there is nothing to ask and the answer is silence rather than a guess (§S1).
 * That is what keeps the belief layer attached to a small, bounded set instead of to every ledger
 * entry any pass ever wrote.
 *
 * <h2>The item is a carrier, not a stack</h2>
 *
 * <p>{@link WorkCarrier} <em>is</em> the item's whole simulation state — which works, which pages —
 * and {@link com.dwarfcraft.sim.work.BookProjection} regenerates the physical object from it on
 * demand. Storing an {@code ItemStackTemplate} here would persist a projection instead of the
 * thing projected: it would bake one language's cover into the save, and it would drag the item
 * registry into a store that has to be readable without a world (§2.4 persists existence, and
 * derives placement).
 *
 * <p><b>One carrier, because an artifact is one object.</b> A work long enough to bind into several
 * volumes is proxied by the volume carrying its title page, not by the set: the belief layer
 * answers where a thing lies, and three volumes in three ruins are three answers to a question that
 * has room for one.
 *
 * <h2>The title is a snapshot</h2>
 *
 * <p>Copied off the work at mint and never re-read from it. The proxy is a different object from
 * the text — this is the name the world knows the artifact by, and §2.6's misattribution is exactly
 * a case where the ledger's account of a work and what the world calls the famous thing diverge.
 * Empty is ordinary: a form drawing from no text set ships untitled by design (§2.2), and an
 * untitled book that becomes famous is an untitled artifact.
 *
 * <p>Which work this proxies is read off the carrier rather than stored beside it. Two fields
 * naming one work is two answers to it, and they would disagree the first time one was written
 * without the other.
 *
 * <h2>The location is a slot</h2>
 *
 * <p>{@link #where} is one mutable slot holding the object's <em>current</em> location, and the
 * record is replaced rather than edited because a record is what it is. The mint is simply its
 * first writer and holds no privilege over the later ones: acquisition, death and everything that
 * comes after each overwrite it whole and stamp their own dated event. That is the shape §2.4 asks
 * for, and it is correct today with one writer and correct later with ten.
 *
 * <h2>The creation event is written once, by whichever mint named the thing</h2>
 *
 * <p>{@link #creation} is §3.1's "who made it, where, and when", and it is one event rather than
 * three fields for the reason {@link Creation} gives. <b>Exactly one, by construction:</b> it is a
 * slot and not a log, every factory below that anything may call demands one, and no transition
 * replaces it — {@link #movedTo}, {@link #claimedBy} and {@link #censused} all carry it across
 * untouched, because what happened to an object later is not a second account of how it began.
 *
 * <p><b>Absent means the file predates the event, and nothing else.</b> The only writers of an empty
 * one are the frozen readers below: a save written before AR4 has no creation to read, and the site
 * a work was composed at cannot be reached from a codec (see {@link #V1_CODEC}). Inventing one from
 * the slot would date every old object to wherever it happens to lie now, which is a history the
 * world never had.
 *
 * <h2>The claims and the census are blocks, and the only pointer is the item</h2>
 *
 * <p>{@link #claims} is three lists of bare ids and {@link #census} is a frozen snapshot of what the
 * world believes — the record's whole account of who wants this thing and where anyone thinks it is
 * (Artifacts §3.1). Neither holds a pointer: {@link #item} is the one reference out of this record,
 * and there is no field here for a civilization, a religion, a site or a figure, so the property is
 * a thing the type cannot express rather than a thing readers are asked not to do.
 *
 * <p><b>Truth and belief are separate fields on purpose, and nothing keeps them in step.</b>
 * {@link #where} is rewritten by every move; {@link #census} is written once and never again. A
 * writer that refreshed the snapshot when the object moved would delete the entire distance between
 * the world and what is known of it, which is the system (Artifacts §6.1), so {@link #movedTo}
 * carries the census across untouched and there is no other way to set one twice.
 *
 * <h2>The record outlives the object</h2>
 *
 * <p>{@link #destroyed} is the other end of {@link #creation} and is the whole of Artifacts §7.2:
 * <b>this record is what an artifact has instead of immunity.</b> The item wears and burns like any
 * other item, and when it goes the entry stays — with a dated event saying so — so the object becomes
 * a thing that <em>was</em> rather than a hole in the world's history. Every other field is left
 * exactly as it stood: the title still names it, the creation event still says who made it, the slot
 * still says where it was when it went, and the claims still say who wanted it, because none of those
 * stopped being true.
 *
 * <p><b>It is a slot and not a log, for {@link Creation}'s reason read from the other end</b>: an
 * object is destroyed once, and a log would admit two accounts of the one moment. {@link #destroy}
 * refuses a second write, so a record that says how a thing ended says it once.
 */
public record ArtifactRecord(ArtifactId id, Named item, Optional<TitleTuple> title,
		Optional<Creation> creation, Whereabouts where, Claimants claims, Optional<Census> census,
		Optional<Destruction> destroyed) {
	public static final Codec<ArtifactRecord> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("id").forGetter(ArtifactRecord::id),
			Named.CODEC.fieldOf("item").forGetter(ArtifactRecord::item),
			TitleTuple.CODEC.optionalFieldOf("title").forGetter(ArtifactRecord::title),
			// Optional in the file and mandatory at every mint: what is missing here is a save
			// written before creation events existed, never an object nobody wrote a mint for.
			Creation.CODEC.optionalFieldOf("creation").forGetter(ArtifactRecord::creation),
			Whereabouts.CODEC.fieldOf("where").forGetter(ArtifactRecord::where),
			// Both default away: an unclaimed object never censused is the state everything is
			// minted in, and writing two empty blocks per entry would grow every save for it.
			Claimants.CODEC.optionalFieldOf("claims", Claimants.none()).forGetter(ArtifactRecord::claims),
			Census.CODEC.optionalFieldOf("census").forGetter(ArtifactRecord::census),
			// Absent is the ordinary state of every object that still exists, which is nearly all of
			// them: writing an empty block per entry would grow every save to say nothing happened.
			Destruction.CODEC.optionalFieldOf("destroyed").forGetter(ArtifactRecord::destroyed))
			.apply(instance, ArtifactRecord::new));

	/**
	 * The shape saves up to v1 wrote, frozen forever: no location slot, because there was none.
	 *
	 * <p>Everything it reads becomes {@link Whereabouts#nowhere()}. The site a work was composed at
	 * is on its content record and could in principle be looked up, but a codec cannot reach the
	 * content ledger, and shelving every old proxy back at its birthplace would be inventing a
	 * history the world never had — a scholar may have carried it away and died with it. Lost is
	 * the honest reading of a file that never said.
	 *
	 * <p>{@code fieldOf} rather than {@code optionalFieldOf}: this codec never encodes, so its
	 * getters never run, and it must refuse a v2 payload rather than quietly parse one.
	 */
	static final Codec<ArtifactRecord> V1_CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("id").forGetter(ArtifactRecord::id),
			WorkCarrier.CODEC.fieldOf("item").forGetter(ArtifactRecord::text),
			TitleTuple.CODEC.optionalFieldOf("title").forGetter(ArtifactRecord::title))
			.apply(instance, ArtifactRecord::lost));

	/**
	 * The shape saves up to v3 wrote, frozen forever: a slot, and no account of who wanted the
	 * object or of where anyone thought it was.
	 *
	 * <p>Everything it reads comes back unclaimed and uncensused, which is the honest reading rather
	 * than a gap. A v3 world had no claims to lose — nothing in it could file one — and its census
	 * was never taken, so the snapshot is missing in the same way it is missing for an object minted
	 * mid-founding: the world has not written down where this is yet.
	 *
	 * <p>{@code fieldOf} for {@code where} rather than {@code optionalFieldOf}: this codec never
	 * encodes, so its getters never run, and it must refuse a payload from a version it does not
	 * describe rather than quietly parse one.
	 */
	static final Codec<ArtifactRecord> V3_CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("id").forGetter(ArtifactRecord::id),
			WorkCarrier.CODEC.fieldOf("item").forGetter(ArtifactRecord::text),
			TitleTuple.CODEC.optionalFieldOf("title").forGetter(ArtifactRecord::title),
			Whereabouts.V7_CODEC.fieldOf("where").forGetter(ArtifactRecord::where))
			.apply(instance, ArtifactRecord::uncreated));

	/**
	 * The shape saves up to v4 wrote, frozen forever: the named object as a bare
	 * {@link WorkCarrier}, from when the only thing the world could name was a book.
	 *
	 * <p>Everything it reads becomes a {@link Named.Text}, which is not a guess — a v4 world had one
	 * mint and that mint proxied works, so every entry in such a file <em>is</em> a text. The only
	 * change is that the case is now written down rather than assumed by the reader.
	 *
	 * <p>{@code fieldOf} for the blocks that have defaults in {@link #CODEC}, for the reason the two
	 * frozen readers above use it: this codec never encodes, and it must refuse a v5 payload — whose
	 * {@code item} is a tagged block rather than a carrier — rather than quietly parse one.
	 */
	static final Codec<ArtifactRecord> V4_CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("id").forGetter(ArtifactRecord::id),
			WorkCarrier.CODEC.fieldOf("item").forGetter(ArtifactRecord::text),
			TitleTuple.CODEC.optionalFieldOf("title").forGetter(ArtifactRecord::title),
			Whereabouts.V7_CODEC.fieldOf("where").forGetter(ArtifactRecord::where),
			Claimants.CODEC.optionalFieldOf("claims", Claimants.none()).forGetter(ArtifactRecord::claims),
			Census.CODEC.optionalFieldOf("census").forGetter(ArtifactRecord::census))
			.apply(instance, ArtifactRecord::ofText));

	/**
	 * The shape saves up to v5 wrote, frozen forever: an object with no account of how it came to be,
	 * from before a mint stamped one (Artifacts §3.1).
	 *
	 * <p>Everything it reads comes back uncreated, and that is the honest reading of a file that never
	 * said. What a proxy's creation event <em>would</em> have held is on the work's content record —
	 * its author, its site, its year — and a codec cannot reach the content ledger any more than
	 * {@link #V1_CODEC} could reach it for a location. Backfilling from the slot instead would date
	 * every old object to wherever it now lies and credit nobody, which is worse than saying nothing:
	 * a wrong event reads exactly like a right one.
	 *
	 * <p>{@code fieldOf} for the blocks that have defaults in {@link #CODEC}, for the reason every
	 * frozen reader above uses it: this codec never encodes, and it must refuse a v6 payload rather
	 * than quietly parse one.
	 */
	static final Codec<ArtifactRecord> V5_CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("id").forGetter(ArtifactRecord::id),
			Named.CODEC.fieldOf("item").forGetter(ArtifactRecord::item),
			TitleTuple.CODEC.optionalFieldOf("title").forGetter(ArtifactRecord::title),
			Whereabouts.V7_CODEC.fieldOf("where").forGetter(ArtifactRecord::where),
			Claimants.CODEC.optionalFieldOf("claims", Claimants.none()).forGetter(ArtifactRecord::claims),
			Census.CODEC.optionalFieldOf("census").forGetter(ArtifactRecord::census))
			.apply(instance, ArtifactRecord::uncreated));

	/**
	 * The shape saves up to v7 wrote, frozen forever: the whole of today's entry, except that an
	 * object at a site did not say whether the site was keeping it (Artifacts §5.2).
	 *
	 * <p>Only the slot differs, so this is {@link #CODEC} with {@link Whereabouts#V7_CODEC} in place
	 * of the current one — and unlike every frozen reader above it, this one is also the encoder the
	 * migration test needs, since the difference is a missing field on a nested state rather than a
	 * different set of fields here.
	 *
	 * <p>What an entry read through this is <em>worth</em> is decided one level up, in
	 * {@link ArtifactLedgerData}: the displacement log is what says which of these objects was
	 * dropped rather than shelved, and an entry on its own cannot know.
	 */
	static final Codec<ArtifactRecord> V7_CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("id").forGetter(ArtifactRecord::id),
			Named.CODEC.fieldOf("item").forGetter(ArtifactRecord::item),
			TitleTuple.CODEC.optionalFieldOf("title").forGetter(ArtifactRecord::title),
			Creation.CODEC.optionalFieldOf("creation").forGetter(ArtifactRecord::creation),
			Whereabouts.V7_CODEC.fieldOf("where").forGetter(ArtifactRecord::where),
			Claimants.CODEC.optionalFieldOf("claims", Claimants.none()).forGetter(ArtifactRecord::claims),
			Census.CODEC.optionalFieldOf("census").forGetter(ArtifactRecord::census))
			.apply(instance, ArtifactRecord::alive));

	/**
	 * The shape saves up to v8 wrote, frozen forever: an object that could not say it had ended, from
	 * before the record outlived the item (Artifacts §7.2).
	 *
	 * <p>Everything it reads comes back undestroyed, which is what those files hold rather than a gap:
	 * a v8 world had no destruction path, so nothing in one has ended. There is nothing to reconstruct
	 * and nowhere to reconstruct it from — an item that burned in a v8 world left no trace anywhere,
	 * which is precisely the loss this version exists to stop.
	 *
	 * <p><b>It encodes as well as decodes</b>, like {@link #V7_CODEC} and unlike the readers above it:
	 * the difference from {@link #CODEC} is one added optional field rather than a different set of
	 * them, so the migration test needs this to write the old shape. For the same reason it cannot
	 * refuse a v9 payload — a file carrying {@code destroyed} parses here and silently drops it — so
	 * what pins the version boundary is the encoder asserting the field is absent, not a decode error.
	 */
	static final Codec<ArtifactRecord> V8_CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("id").forGetter(ArtifactRecord::id),
			Named.CODEC.fieldOf("item").forGetter(ArtifactRecord::item),
			TitleTuple.CODEC.optionalFieldOf("title").forGetter(ArtifactRecord::title),
			Creation.CODEC.optionalFieldOf("creation").forGetter(ArtifactRecord::creation),
			Whereabouts.CODEC.fieldOf("where").forGetter(ArtifactRecord::where),
			Claimants.CODEC.optionalFieldOf("claims", Claimants.none()).forGetter(ArtifactRecord::claims),
			Census.CODEC.optionalFieldOf("census").forGetter(ArtifactRecord::census))
			.apply(instance, ArtifactRecord::alive));

	public ArtifactRecord {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(item, "item");
		Objects.requireNonNull(title, "title");
		Objects.requireNonNull(creation, "creation");
		Objects.requireNonNull(where, "where");
		Objects.requireNonNull(claims, "claims");
		Objects.requireNonNull(census, "census");
		Objects.requireNonNull(destroyed, "destroyed");
	}

	/**
	 * A newly named object: made by somebody somewhere in some year, wanted by nobody, and not yet
	 * written down by the world.
	 *
	 * <p><b>The creation event is not optional here</b>, which is what makes AR4's "exactly one per
	 * record" a fact about the type rather than a habit of its callers: this is the only factory a
	 * mint can reach, and it cannot be called without one.
	 *
	 * <p>Claims and beliefs are things that happen to an object after it exists, and both arrive
	 * through their own writers. Minting one already claimed would make the mint the place claims
	 * come from, which is the shape Artifacts §3.2 refuses — the claimant is what files a claim.
	 */
	static ArtifactRecord unclaimed(ArtifactId id, Named item, Optional<TitleTuple> title,
			Creation creation, Whereabouts where) {
		return new ArtifactRecord(id, item, title,
				Optional.of(Objects.requireNonNull(creation, "creation")), where, Claimants.none(),
				Optional.empty(), Optional.empty());
	}

	/**
	 * The same, for a text. Kept because both mints and every frozen codec below name a carrier, and
	 * because wrapping at each of them is the kind of repetition one of them eventually omits.
	 */
	static ArtifactRecord unclaimed(ArtifactId id, WorkCarrier carrier, Optional<TitleTuple> title,
			Creation creation, Whereabouts where) {
		return unclaimed(id, Named.text(carrier), title, creation, where);
	}

	/**
	 * A v4 entry: the same record, with the case its file left implicit made explicit.
	 *
	 * <p>Not a factory anything else may use. Claims and a census arrive through their own writers,
	 * and this is the one place a record is built already carrying them — which is legitimate here
	 * only because the file being read is the writer that put them there.
	 */
	private static ArtifactRecord ofText(ArtifactId id, WorkCarrier carrier, Optional<TitleTuple> title,
			Whereabouts where, Claimants claims, Optional<Census> census) {
		return uncreated(id, Named.text(carrier), title, where, claims, census);
	}

	/**
	 * An entry from a file written before creation events existed.
	 *
	 * <p><b>Not a factory anything but a frozen reader may use</b>, and the reason it is private is
	 * the whole of the exactly-one property: an object with no account of how it began is a thing
	 * only an old save can contain, never a thing a mint can produce.
	 */
	private static ArtifactRecord uncreated(ArtifactId id, Named item, Optional<TitleTuple> title,
			Whereabouts where, Claimants claims, Optional<Census> census) {
		return alive(id, item, title, Optional.empty(), where, claims, census);
	}

	/**
	 * An entry from a file written before a record could outlive its object.
	 *
	 * <p><b>Not a factory anything but a frozen reader may use</b>, for {@link #uncreated}'s reason
	 * read the other way round: an object that still exists is what every writer produces, and this
	 * exists only so a reader of an older shape has somewhere to put the field its file never had.
	 */
	private static ArtifactRecord alive(ArtifactId id, Named item, Optional<TitleTuple> title,
			Optional<Creation> creation, Whereabouts where, Claimants claims, Optional<Census> census) {
		return new ArtifactRecord(id, item, title, creation, where, claims, census, Optional.empty());
	}

	/** The same, for the readers of the versions whose objects could only be texts. */
	private static ArtifactRecord uncreated(ArtifactId id, WorkCarrier carrier,
			Optional<TitleTuple> title, Whereabouts where) {
		return uncreated(id, Named.text(carrier), title, where, Claimants.none(), Optional.empty());
	}

	/**
	 * The carrier this names, for the frozen readers above and for nothing else.
	 *
	 * <p>They never encode, so this never runs — but a codec has to be given a getter, and one that
	 * throws on a thing is more honest than one that invents an empty carrier for a crown. A v4 file
	 * cannot contain a crown; if this ever throws, something is encoding through a reader.
	 */
	private WorkCarrier text() {
		return item.carried().orElseThrow(() -> new IllegalStateException(id.display() + " names "
				+ item + ", which no frozen reader can write; those versions could only name texts"));
	}

	/** A proxy read out of a save that recorded no location. */
	private static ArtifactRecord lost(ArtifactId id, WorkCarrier item, Optional<TitleTuple> title) {
		return uncreated(id, item, title, Whereabouts.nowhere());
	}

	/**
	 * The same object, somewhere else. The whole slot is replaced rather than merged: a transition
	 * that could carry part of the old location forward is how a book ends up at a site and on a
	 * person at once.
	 *
	 * <p>The census rides across unchanged, and that is the whole point of it being a separate
	 * field: moving a thing is exactly the event nobody was there to write down.
	 */
	public ArtifactRecord movedTo(Whereabouts destination) {
		return new ArtifactRecord(id, item, title, creation,
				Objects.requireNonNull(destination, "destination"), claims, census, destroyed);
	}

	/**
	 * The same object, in another form of itself (Artifacts §8.2).
	 *
	 * <p><b>Everything else rides across, and that is the whole of §8.2.</b> The id, the name, the
	 * maker, where it is, who wants it and what the world last wrote down about it are all still true
	 * of a diamond sword that is now a netherite one — it is the same object, and the only thing the
	 * upgrade changed is what it is made of. A path that minted a new record here and copied the name
	 * onto it would be §8.3's declined mechanic arriving through the other door.
	 *
	 * <p><b>No refusal, unlike {@link #censused} and {@link #destroy}.</b> Those two are written once
	 * because the events they hold happen once; a thing can be reforged repeatedly, so the only
	 * transition this can be wrong about is one that disagrees with what the object currently is —
	 * and that is checked one level up, where the row saying so is written beside it
	 * ({@link ArtifactLedger#transform}).
	 */
	public ArtifactRecord became(Named form) {
		return new ArtifactRecord(id, Objects.requireNonNull(form, "form"), title, creation, where,
				claims, census, destroyed);
	}

	/**
	 * The same object, wanted by a different set of people. Whole-block replacement for the reason
	 * the slot is: a claim is filed and dropped on the claimant's side, and this record only ever
	 * mirrors back the set that results (Artifacts §3.2).
	 */
	public ArtifactRecord claimedBy(Claimants claimants) {
		return new ArtifactRecord(id, item, title, creation, where,
				Objects.requireNonNull(claimants, "claimants"), census, destroyed);
	}

	/**
	 * The same object, with the world's one written-down opinion about where it is.
	 *
	 * <p><b>Once, and then never again</b> (Artifacts §6.1). The snapshot is the floor every knower's
	 * belief is composed over, so a second write would move the floor under everyone at once and
	 * silently make a belief nobody holds the oldest thing in the world. There is no un-censusing and
	 * no re-censusing: the founding ends once.
	 *
	 * @throws IllegalStateException if this object has already been written down
	 */
	public ArtifactRecord censused(Census snapshot) {
		Objects.requireNonNull(snapshot, "snapshot");

		if (census.isPresent()) {
			throw new IllegalStateException("artifact " + id.display() + " was already censused as "
					+ census.get() + " and cannot be re-censused as " + snapshot + "; the census is "
					+ "written once at the end of the founding and never updated (Artifacts §6.1)");
		}

		return new ArtifactRecord(id, item, title, creation, where, claims, Optional.of(snapshot),
				destroyed);
	}

	/**
	 * The same object, ended: the item is gone and this is what is left of it (Artifacts §7.2).
	 *
	 * <p><b>Every other field rides across untouched, and that is the point of the whole system.</b>
	 * The name, the maker, the last place it was and everyone who wanted it all go on being true of a
	 * thing that no longer exists — which is why destruction is a field written here rather than a
	 * removal from the ledger, and why the record is the protection this mod has instead of an
	 * indestructible sword.
	 *
	 * <p><b>Once, and then never again.</b> A second account of how one object ended is two accounts
	 * of one moment, and the reader would take whichever was written last. This refuses instead — so
	 * a caller that has lost track of whether it already filed one finds out here rather than
	 * overwriting a dated event with a fresher-looking one.
	 *
	 * @throws IllegalStateException if this object has already been destroyed
	 */
	public ArtifactRecord destroy(Destruction event) {
		Objects.requireNonNull(event, "event");

		if (destroyed.isPresent()) {
			throw new IllegalStateException("artifact " + id.display() + " was already destroyed as "
					+ destroyed.get() + " and cannot be destroyed again as " + event + "; an object "
					+ "ends once, and the record of it is what survives (Artifacts §7.2)");
		}

		return new ArtifactRecord(id, item, title, creation, where, claims, census,
				Optional.of(event));
	}

	/** Whether the object this describes still exists. A record answers either way (§7.2). */
	public boolean isDestroyed() {
		return destroyed.isPresent();
	}

	/**
	 * The work this proxies. A reference like every other (§S2.1): it may resolve to a record or to
	 * nothing at all, and the artifact is locatable either way.
	 */
	public Optional<WorkId> proxies() {
		return item.work();
	}

	/** Whether the world knows this object by a name. */
	public boolean isTitled() {
		return title.isPresent();
	}

	@Override
	public String toString() {
		return "ArtifactRecord[" + id.display() + " naming " + item
				+ creation.map(made -> ", " + made).orElse(", creation unrecorded") + ", " + where
				+ ", " + claims + census.map(snapshot -> ", " + snapshot).orElse("")
				+ destroyed.map(end -> ", " + end).orElse("") + "]";
	}
}
