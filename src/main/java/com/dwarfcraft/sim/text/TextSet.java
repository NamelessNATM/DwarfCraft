package com.dwarfcraft.sim.text;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One authored set of lines, loaded from a single {@code .txt} file and named by the token that
 * file's path yields — {@code dwarfcraft:book_art} for {@code dwarfcraft/text/book_art.txt}.
 *
 * <p>A line is opaque here. Whatever {@code [TOKEN]} slots it contains are the caller's business;
 * this class knows only that a set has lines and that picking one is uniform. That is what keeps
 * the loader reusable by any system needing authored phrasing rather than a book feature (§2.2).
 *
 * <p>Immutable. A reload builds new sets rather than mutating these.
 *
 * <p>A class rather than a record because the key index below is state a record cannot hold, and
 * building it per lookup would put a scan of the whole file behind every stored title being read.
 */
public final class TextSet {
	private final Identifier name;
	private final List<String> lines;

	/**
	 * Built once, at parse. Every stored title and every stored noun binding is a key that has to
	 * come back as a line before it can be shown, and a set is read far more often than it is
	 * loaded — a scan per lookup would make displaying a shelf of books O(books × lines).
	 */
	private final Map<Integer, String> byKey;

	public TextSet(Identifier name, List<String> lines) {
		this.name = Objects.requireNonNull(name, "name");
		this.lines = List.copyOf(lines);

		if (this.lines.isEmpty()) {
			// A form that should have no text matches no set at all (§2.2). A set that exists and
			// offers nothing is a file someone broke, and swallowing it here would surface as a
			// silently untitled world rather than as the bad file it is.
			throw new IllegalArgumentException("text set " + name + " has no lines");
		}

		this.byKey = index(name, this.lines);
	}

	/**
	 * How a stored pick refers to a line: derived from the line's text, never from where it sits in
	 * the file.
	 *
	 * <p><b>A position would be silently wrong.</b> Inserting one line at the top of a shipped set
	 * shifts every line below it, and every stored title pointing into that set would come back as
	 * its neighbour — a save-corrupting edit that looks like an editorial one, produces no error and
	 * is invisible until somebody rereads a book. Keying by text costs an int either way and makes
	 * an insert, a reorder and a deletion of some other line all no-ops for what is already written.
	 *
	 * <p>{@link String#hashCode()} is specified by the {@code String} contract rather than left to
	 * the JVM, so it is the same number in every build that will ever open the save.
	 *
	 * <p>Editing a line's <em>text</em> does re-point what refers to it, and must: the line the
	 * author wrote is gone. The caller decides what that means — a title re-rolls within its set
	 * (§2.2), and a noun binding widens.
	 */
	public static int keyOf(String line) {
		return line.hashCode();
	}

	/** The key of the line at {@code index}, for a caller that picked one. */
	public int keyAt(int index) {
		return keyOf(lines.get(index));
	}

	/** The line {@code key} refers to, or empty if no line of this set says that any more. */
	public Optional<String> byKey(int key) {
		return Optional.ofNullable(byKey.get(key));
	}

	/**
	 * The key index, and the load-time check that it can exist at all.
	 *
	 * <p>Two different lines sharing a key would make one of them unaddressable and hand whatever
	 * refers to it the other one's text. Vanishingly unlikely and undebuggable if it ever happened,
	 * so it is rejected here, at load, where the author can still reword a line.
	 *
	 * <p>The same line twice is not a collision — it is one line offered twice, and either copy
	 * satisfies a reference to it.
	 */
	private static Map<Integer, String> index(Identifier name, List<String> lines) {
		Map<Integer, String> byKey = new HashMap<>();

		for (String line : lines) {
			String clash = byKey.putIfAbsent(keyOf(line), line);

			if (clash != null && !clash.equals(line)) {
				throw new IllegalArgumentException("text set " + name + " has two lines that a "
						+ "stored pick cannot tell apart: '" + clash + "' and '" + line
						+ "'. Reword one of them.");
			}
		}

		return Map.copyOf(byKey);
	}

	/** A uniformly random line. Uniform by design (§2.2) — no weighting, no recency bias. */
	public String pick(RandomSource random) {
		Objects.requireNonNull(random, "random");
		return lines.get(random.nextInt(lines.size()));
	}

	public String line(int index) {
		return lines.get(index);
	}

	public Identifier name() {
		return name;
	}

	public List<String> lines() {
		return lines;
	}

	public int size() {
		return lines.size();
	}

	@Override
	public String toString() {
		return "TextSet[" + name + ", " + lines.size() + " lines]";
	}

	/**
	 * Parses one file. Blank lines and {@code #} comments are skipped; every other line is an entry,
	 * trimmed, in file order.
	 *
	 * <p>Order is preserved so that a seeded pick reproduces: the same seed over the same file picks
	 * the same line, on every machine and every load. It is deliberately <em>not</em> what a stored
	 * pick refers to a line by — see {@link #keyOf} — so reordering or inserting into a shipped file
	 * changes what future picks land on and leaves everything already written alone.
	 */
	public static TextSet parse(Identifier name, BufferedReader reader) throws IOException {
		List<String> lines = new ArrayList<>();

		for (String raw = reader.readLine(); raw != null; raw = reader.readLine()) {
			String line = raw.strip();

			if (!line.isEmpty() && !line.startsWith("#")) {
				lines.add(line);
			}
		}

		return new TextSet(name, lines);
	}
}
