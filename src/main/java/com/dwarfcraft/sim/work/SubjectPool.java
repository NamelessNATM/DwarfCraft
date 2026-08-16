package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.event.Event;
import com.dwarfcraft.sim.event.EventLog;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * What one author has to write about: a bounded set of related event ids, kept rather than
 * recomputed (§2.4).
 *
 * <p>The narrative engine's shape in DF is a linear scan of the whole event log per work. The scan
 * is not what this replaces — the <em>repetition</em> is. A pool is filled by resuming a cursor over
 * the log, so an author who has already looked at the first ten thousand events looks at the ones
 * that happened since and at nothing else, and the subject is drawn from what the pool holds.
 *
 * <h2>The behaviour is the design</h2>
 *
 * <ul>
 * <li><b>A figure with few related events writes about the same few things.</b> That is what a
 * provincial scholar should do, and it is why the pool is per author rather than per region.
 * <li><b>A travelled figure has a full pool and writes widely</b> — the payoff for going anywhere,
 * and the reason the pool must not be re-derived per work: re-deriving it would give the same answer
 * to the traveller and the recluse whenever the log happened to hold one enormous event.
 * <li><b>Nothing is retired.</b> A used subject is not removed and not flagged. The next work draws
 * from the same pool, and drawing the same event twice is the ordinary case with a small pool —
 * §2.4's editions are exactly that, so a dedupe here would delete a feature.
 * <li><b>Composing feeds the pool.</b> A composition is itself an event related to its author, so
 * once the ledger produces those, an author's back catalogue becomes eligible subject matter through
 * the ordinary path rather than through anything arranged for it.
 * </ul>
 *
 * <h2>Full is not closed</h2>
 *
 * <p>Under {@link #CAPACITY} the pool appends, in the log's order. At capacity a new event lands on
 * one slot — {@link #slotFor}, derived from its id and nothing else — and takes it only by scoring
 * higher than what is there. So the pool keeps churning as history gets bigger, without ever
 * scanning itself: no pass over the entries to find the weakest, and no growth. What it costs is
 * that a major event can be refused by a slot holding something more major while lesser entries sit
 * elsewhere, which is a bounded cache behaving like one.
 *
 * <p><b>Importance is stored beside the id</b> because the comparison has to be answerable without
 * the log. Resolving thirty-two ids back to events to rank them would be the scan this exists to
 * avoid, once per event appended.
 *
 * <p>Immutable, like {@link com.dwarfcraft.sim.knowledge.KnowledgePool}: {@link #advance} returns a
 * new pool and {@link SubjectPoolData} holds the current one per figure.
 */
public record SubjectPool(List<Related> held, long cursor) {
	/**
	 * How many events one author keeps in hand.
	 *
	 * <p>Tuning rather than a rule — but changing it downward is a save migration and not an edit:
	 * pools already on disk hold up to the old capacity, and {@link #CODEC} refuses to load one that
	 * is over the current one rather than silently dropping whichever entries a truncation happened
	 * to reach.
	 */
	public static final int CAPACITY = 32;

	/** An author who has looked at nothing yet. Every figure starts here, and most stay. */
	public static final SubjectPool EMPTY = new SubjectPool(List.of(), 0L);

	public static final Codec<SubjectPool> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Related.CODEC.listOf().validate(SubjectPool::withinCapacity)
					.optionalFieldOf("held", List.of()).forGetter(SubjectPool::held),
			Codec.LONG.validate(SubjectPool::notNegative)
					.optionalFieldOf("cursor", 0L).forGetter(SubjectPool::cursor))
			.apply(instance, SubjectPool::new));

	public SubjectPool {
		held = List.copyOf(Objects.requireNonNull(held, "held"));

		if (held.size() > CAPACITY) {
			throw new IllegalArgumentException("subject pool holds " + held.size() + " events, over "
					+ "the cap of " + CAPACITY);
		}

		if (cursor < 0) {
			throw new IllegalArgumentException("subject pool cursor is " + cursor
					+ "; a cursor counts events already read and never runs backwards");
		}
	}

	/**
	 * This pool, brought up to date with {@code log} — every event since the cursor that
	 * {@code related} accepts, offered to the pool in the log's own order.
	 *
	 * <p><b>{@code log} is the whole log, not the part since last time.</b> The cursor is an index
	 * into it, so a caller that helpfully passed only the tail would hand over a log shorter than the
	 * cursor and get back a pool that read nothing. Slicing is this method's job and not the
	 * caller's — {@link EventLog} is the seam the ledger implements, and it answers with everything.
	 *
	 * <p>Returns {@code this} when the cursor is already at the end, which is how {@link
	 * SubjectPoolData} tells a save it need not write from one it must.
	 *
	 * <p><b>The cursor only ever goes forward.</b> It advances past events the filter rejected as
	 * readily as past the ones it took: the question it answers is <em>what has this author looked
	 * at</em>, and re-offering a rejected event would cost a rescan to reach the same answer. A log
	 * shorter than the cursor is not rewound to — the log is append-only, so a short one is a log
	 * that was rebuilt, and rescanning it would offer events this pool has already seen and append
	 * them a second time.
	 *
	 * @param related §2.4's affiliation gate, which is the caller's: this store knows what an author
	 *     has looked at and nothing about who they are
	 */
	public SubjectPool advance(EventLog log, Predicate<Event> related) {
		Objects.requireNonNull(log, "log");
		Objects.requireNonNull(related, "related");

		List<Event> events = log.events();

		if (cursor >= events.size()) {
			return this;
		}

		List<Related> next = new ArrayList<>(held);

		for (int index = (int) cursor; index < events.size(); index++) {
			Event event = events.get(index);

			if (related.test(event)) {
				take(next, event);
			}
		}

		return new SubjectPool(next, events.size());
	}

	/**
	 * This pool with {@code event} offered to it, and the cursor left where it is.
	 *
	 * <p>For a caller holding one event rather than a log — a composition being recorded as it
	 * happens. Whoever uses it owns the cursor: an event taken this way is not one the pool has read
	 * off the log, and {@link #advance} will offer it again if it is still ahead of the cursor.
	 */
	public SubjectPool with(Event event) {
		Objects.requireNonNull(event, "event");

		List<Related> next = new ArrayList<>(held);
		take(next, event);

		return new SubjectPool(next, cursor);
	}

	/** Every event this author could write about, in the order the pool happens to hold them. */
	public List<EventId> subjects() {
		return held.stream().map(Related::event).toList();
	}

	/** Which entry {@code event} would displace once the pool is full. Stable across loads. */
	public static int slotFor(EventId event) {
		UUID uuid = Objects.requireNonNull(event, "event").uuid();

		// Mixed rather than taken raw, because ids are derived from a region and a small ordinal and
		// the low bits of neighbouring events differ by one. Frozen: the slot an event lands on
		// decides which entry it can ever displace, so changing this changes what a pool fills with.
		long mixed = mix(uuid.getMostSignificantBits() ^ Long.rotateLeft(uuid.getLeastSignificantBits(), 32));

		return (int) Long.remainderUnsigned(mixed, CAPACITY);
	}

	public int size() {
		return held.size();
	}

	public boolean isEmpty() {
		return held.isEmpty();
	}

	public boolean isFull() {
		return held.size() == CAPACITY;
	}

	@Override
	public String toString() {
		return "SubjectPool[" + held.size() + "/" + CAPACITY + " events, read to " + cursor + "]";
	}

	/**
	 * Append while there is room, and after that displace the one entry the event's id points at,
	 * and only by outscoring it.
	 */
	private static void take(List<Related> pool, Event event) {
		Related related = new Related(event.id(), event.importance());

		if (pool.size() < CAPACITY) {
			pool.add(related);
			return;
		}

		int slot = slotFor(event.id());

		// Strictly greater, so the sitting entry wins a tie. Something has to break it, and keeping
		// what is already there is the only rule that does not depend on the order two equally
		// important events happened to be logged in.
		if (related.importance() > pool.get(slot).importance()) {
			pool.set(slot, related);
		}
	}

	/** splitmix64's finalizer. Frozen with {@link #slotFor}, and for the same reason. */
	private static long mix(long value) {
		long mixed = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
		mixed = (mixed ^ (mixed >>> 27)) * 0x94D049BB133111EBL;
		return mixed ^ (mixed >>> 31);
	}

	private static DataResult<List<Related>> withinCapacity(List<Related> held) {
		return held.size() <= CAPACITY
				? DataResult.success(held)
				: DataResult.error(() -> "subject pool on disk holds " + held.size() + " events and "
						+ "this build caps them at " + CAPACITY + "; lowering the cap drops entries "
						+ "and so is a dataVersion, not an edit (§S6.5)");
	}

	private static DataResult<Long> notNegative(long cursor) {
		return cursor >= 0
				? DataResult.success(cursor)
				: DataResult.error(() -> "subject pool cursor on disk is " + cursor);
	}

	/**
	 * One event an author could write about, and what it scored when the pool took it.
	 *
	 * <p>The score is a copy of {@link Event#importance()} at the moment it was read, not a second
	 * opinion about it: composition never computes importance (§S6.2). An event whose importance the
	 * ledger later revises keeps its old score in pools that already hold it, which is the cache
	 * being a cache — the alternative is re-resolving every entry to rank one insertion.
	 */
	public record Related(EventId event, int importance) {
		public static final Codec<Related> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.EVENT.fieldOf("event").forGetter(Related::event),
				Codec.INT.fieldOf("importance").forGetter(Related::importance))
				.apply(instance, Related::new));

		public Related {
			Objects.requireNonNull(event, "event");
		}
	}
}
