package com.dwarfcraft.sim.narrate;

import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.TokenSource;
import com.dwarfcraft.sim.text.TokenSubstituter;
import com.dwarfcraft.sim.text.WordTables;
import com.dwarfcraft.sim.title.Binding;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The shipped {@link EventNarrator}: authored banks in, sentences out (§2.3).
 *
 * <p>Four steps, and no branch on what kind of event it is — type and register are lookups, the way
 * a title's form is. Adding an event type is adding a file.
 *
 * <ol>
 *   <li>The bank for this event type in this register, widening to the type's own ({@link ProseBanks}).
 *   <li>The lines of it this knower can actually fill.
 *   <li>A seeded draw of as many distinct lines as this narrator speaks.
 *   <li>Substitution, through the same loop that fills a title ({@link TokenSubstituter}).
 * </ol>
 *
 * <h2>Held per observer, like a title renderer</h2>
 *
 * <p>A narrator carries the {@link NameRenderer} of whoever is being narrated to, so the same
 * account through two narrators is the same event read in two tongues. Nothing here is stored:
 * prose is made at display and thrown away, so rewriting a bank re-narrates every book in every
 * existing save, which is the point of shipping the banks as data.
 *
 * <h2>A line is dropped when it reaches for a slot the teller cannot fill</h2>
 *
 * <p>Not filled with a placeholder, and not filled with the truth anyway. §2.3's narrator is not
 * omniscient, and the honest rendering of "this author could not name the commander" is a sentence
 * that does not mention one — which is what an author actually writes. It costs the banks nothing
 * but depth: a bank wanting to stay tellable by the unlearned ships lines that name less. A slot
 * can be unfillable two ways and they are one case here — the account never bound it, or the pool
 * withholds it.
 *
 * <p>An event whose bank has no speakable line at all narrates to nothing, exactly as an event with
 * no bank does. Silence is the correct answer to "say this without saying any of it".
 */
public final class BankedNarrator implements EventNarrator {
	/** One sentence per event, which is what a chronicle entry or a rumour is. */
	private static final int ONE = 1;

	private final NameRenderer names;
	private final WordTables words;
	private final TextSets sets;
	private final ProseBanks banks;
	private final int sentences;

	/**
	 * @param sentences how many lines of the bank one account is told in. A knob on the narrator
	 *     rather than a parameter of {@link #narrate}, because it is a property of the consumer —
	 *     a page tells an event at length and a rumour tells it in one breath — and not of the
	 *     event or of the knower
	 */
	public BankedNarrator(NameRenderer names, WordTables words, TextSets sets, int sentences) {
		this.names = Objects.requireNonNull(names, "names");
		this.words = Objects.requireNonNull(words, "words");
		this.sets = Objects.requireNonNull(sets, "sets");
		this.banks = ProseBanks.forEvents(sets);
		this.sentences = sentences;

		if (sentences < ONE) {
			throw new IllegalArgumentException("a narrator that speaks " + sentences + " sentences "
					+ "is a narrator nobody should have asked; callers that want silence do not call");
		}
	}

	/** A narrator that tells an event in a single sentence. */
	public BankedNarrator(NameRenderer names, WordTables words, TextSets sets) {
		this(names, words, sets, ONE);
	}

	@Override
	public List<Component> narrate(EventAccount account, KnowledgePool knower, int year,
			Identifier register) {
		Objects.requireNonNull(account, "account");
		Objects.requireNonNull(knower, "knower");
		Objects.requireNonNull(register, "register");

		int elapsed = year - account.year();

		if (elapsed < 0) {
			throw new IllegalArgumentException("narrating " + account + " in year " + year
					+ ": the account is of a year that has not happened yet (§A2 — the year is a "
					+ "parameter, and a region catching up passes its own)");
		}

		Optional<TextSet> bank = banks.bank(account.type(), register);

		if (bank.isEmpty()) {
			return List.of();
		}

		Map<String, Binding> speakable = account.speakableBy(knower);
		List<String> candidates = fillableLines(bank.get(), account.fillableBy(knower));

		if (candidates.isEmpty()) {
			return List.of();
		}

		RandomSource random = RandomSource.create(seed(account, register, year, speakable.keySet()));
		TokenSource tokens = new EventTokens(speakable, account.year(), elapsed, names, words, sets);
		List<Component> told = new ArrayList<>(Math.min(sentences, candidates.size()));

		for (String line : draw(candidates, random)) {
			told.add(Component.literal(TokenSubstituter.substitute(line, tokens, random)));
		}

		return List.copyOf(told);
	}

	/**
	 * The lines of {@code bank} this teller can fill every slot of — see
	 * {@link EventAccount#fillableBy}, which is where the rule and its cost are stated.
	 */
	private static List<String> fillableLines(TextSet bank, Set<String> fillable) {
		List<String> lines = new ArrayList<>(bank.size());

		for (String line : bank.lines()) {
			if (fillable.containsAll(TokenSubstituter.tokensIn(line))) {
				lines.add(line);
			}
		}

		return lines;
	}

	/**
	 * As many distinct lines as this narrator speaks, or the whole bank if it is smaller.
	 *
	 * <p>Distinct because the failure mode §2.3 names is repetition, and the cheapest form of it is
	 * one account saying the same sentence twice. A shallow bank narrating fewer sentences than
	 * asked is the right degradation: it is the authoring that is thin, and repeating a line would
	 * hide that behind prose that reads broken.
	 */
	private List<String> draw(List<String> candidates, RandomSource random) {
		int wanted = Math.min(sentences, candidates.size());

		if (wanted == candidates.size()) {
			// Still drawn rather than taken in file order: order in the file is authoring order and
			// carries no meaning, and the whole-bank case must not be the one that reads sorted.
			List<String> all = new ArrayList<>(candidates);
			shuffle(all, random);
			return all;
		}

		List<String> pool = new ArrayList<>(candidates);
		List<String> drawn = new ArrayList<>(wanted);

		for (int i = 0; i < wanted; i++) {
			drawn.add(pool.remove(random.nextInt(pool.size())));
		}

		return drawn;
	}

	/** Fisher-Yates over the sim's own stream. {@code Collections.shuffle} takes a {@code Random}. */
	private static void shuffle(List<String> lines, RandomSource random) {
		for (int i = lines.size() - 1; i > 0; i--) {
			Collections.swap(lines, i, random.nextInt(i + 1));
		}
	}

	/**
	 * The stream one telling is drawn from.
	 *
	 * <p>Derived rather than passed in, because {@link EventNarrator} has no seed in its signature
	 * and should not: the same knower asked twice about the same event in the same year must say
	 * the same thing, or a book would reword itself every time it was opened.
	 *
	 * <p>The speakable tokens are mixed in so that two knowers holding different knowledge of one
	 * event do not merely say less than each other — they say something else. That is one of §2.3's
	 * three defences against two accounts of one battle reading identically; the other two are the
	 * register (the caller's) and bank depth (the authors').
	 *
	 * <p>Hashed through {@link String#hashCode()}, which the {@code String} contract fixes, rather
	 * than through {@code Identifier}'s, which is the JVM's business. Nothing here is persisted, so
	 * this only has to be stable across machines running the same build — but a bank that read
	 * differently on a client and a server would be a legibility bug nobody could reproduce.
	 */
	private static long seed(EventAccount account, Identifier register, int year,
			Iterable<String> speakable) {
		long seed = account.id().uuid().getMostSignificantBits() * 31
				+ account.id().uuid().getLeastSignificantBits();

		seed = seed * 31 + register.toString().hashCode();
		seed = seed * 31 + year;

		for (String token : speakable) {
			seed = seed * 31 + token.hashCode();
		}

		return seed;
	}
}
