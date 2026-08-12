package com.dwarfcraft.sim.random;

import net.minecraft.util.RandomSource;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * A named position in the simulation's random stream tree.
 *
 * <p>A scope's stream is derived from its <em>provenance path</em> — the slash-joined tags from the
 * root down — and never from draws taken on its parent. Two consequences, both load-bearing:
 *
 * <ul>
 * <li>Work done inside a scope cannot perturb the stream outside it. Generating a region mid-run
 * leaves the world stream's next draw exactly where it was, so a feature that starts consuming an
 * extra random number cannot re-roll the rest of the world.
 * <li>The same path always yields the same stream. Regenerating a region gives identical results
 * regardless of what else has happened, in what order, or on which worker.
 * </ul>
 *
 * <p>Because streams are addressed by name rather than allocated, two scopes pushed with the same
 * tag under the same parent <em>are</em> the same stream. That is the point — but it means tags must
 * describe what the scope is for, including the identity of the thing being generated
 * ({@code "region:3,-2"}, not {@code "region"}).
 *
 * <p>Use with try-with-resources. Scopes are server-thread only and are not thread-safe; a worker
 * that wants its own stream pushes its own scope.
 *
 * <pre>{@code
 * try (RandomScope region = world.push("region:3,-2")) {
 *     placeOre(region.random());
 * }
 * }</pre>
 */
public final class RandomScope implements AutoCloseable {
	/** Domain separator and version marker. Changing this re-rolls every stream in every save. */
	static final String SCHEME = "dwarfcraft:randomscope:1";

	/** Runaway nesting is a bug, not a workload. Deep enough for any real provenance path. */
	public static final int MAX_DEPTH = 64;

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	private final RandomScope parent;
	private final long rootSeed;
	private final String tag;
	private final String path;
	private final int depth;

	private RandomSource random;
	private RandomScope openChild;
	private boolean closed;

	private RandomScope(RandomScope parent, long rootSeed, String tag, String path, int depth) {
		this.parent = parent;
		this.rootSeed = rootSeed;
		this.tag = tag;
		this.path = path;
		this.depth = depth;
	}

	/**
	 * Opens the root of a stream tree — typically the world stream, seeded from the world seed, or
	 * a region stream seeded from {@link com.dwarfcraft.sim.seed.RegionSeeds}.
	 */
	public static RandomScope root(long seed, String tag) {
		String rootTag = validateTag(tag);
		return new RandomScope(null, seed, rootTag, rootTag, 0);
	}

	/**
	 * Opens a child stream for {@code tag}. Takes no draws from this scope, so the caller's own
	 * stream is unaffected whether the child draws once or a million times.
	 */
	public RandomScope push(String tag) {
		requireOpen();

		if (openChild != null) {
			throw new IllegalStateException("scope " + path + " already has an open child "
					+ openChild.path + "; close it before pushing " + tag);
		}

		if (depth + 1 > MAX_DEPTH) {
			throw new IllegalStateException("random scope nesting exceeded " + MAX_DEPTH + " at " + path);
		}

		String childTag = validateTag(tag);
		RandomScope child = new RandomScope(this, rootSeed, childTag, path + "/" + childTag, depth + 1);
		openChild = child;
		return child;
	}

	/**
	 * This scope's stream. The same instance every time, so draws advance one stream rather than
	 * restarting it; created on first use so an unused scope costs nothing.
	 */
	public RandomSource random() {
		requireOpen();

		if (random == null) {
			random = RandomSource.create(deriveSeed(rootSeed, path));
		}

		return random;
	}

	/** The slash-joined tags from the root down. Put this in log lines and error messages. */
	public String path() {
		return path;
	}

	/** This scope's own tag, without its ancestors. */
	public String tag() {
		return tag;
	}

	/** Nesting depth; the root is 0. */
	public int depth() {
		return depth;
	}

	public boolean isClosed() {
		return closed;
	}

	/**
	 * Closes this scope. Idempotent, but closing out of order — while a child is still open — is a
	 * bug in the caller's control flow and throws rather than silently unwinding.
	 */
	@Override
	public void close() {
		if (closed) {
			return;
		}

		if (openChild != null && !openChild.closed) {
			throw new IllegalStateException("cannot close scope " + path + " while child "
					+ openChild.path + " is still open");
		}

		closed = true;
		random = null;
		openChild = null;

		if (parent != null) {
			parent.openChild = null;
		}
	}

	private void requireOpen() {
		if (closed) {
			throw new IllegalStateException("random scope " + path + " is closed; a stream held past "
					+ "its scope would draw numbers nobody can attribute");
		}
	}

	private static String validateTag(String tag) {
		if (tag == null || tag.isEmpty()) {
			throw new IllegalArgumentException("a random scope needs a provenance tag");
		}

		if (tag.indexOf('/') >= 0) {
			throw new IllegalArgumentException("tag '" + tag + "' contains the path separator; "
					+ "nest scopes instead so the provenance path stays unambiguous");
		}

		return tag;
	}

	private static long deriveSeed(long rootSeed, String path) {
		byte[] pathBytes = path.getBytes(StandardCharsets.UTF_8);
		byte[] digest = sha256(ByteBuffer.allocate(SCHEME_BYTES.length + 8 + pathBytes.length)
				.put(SCHEME_BYTES)
				.putLong(rootSeed)
				.put(pathBytes)
				.array());
		long seed = 0;

		for (int i = 0; i < 8; i++) {
			seed = (seed << 8) | (digest[i] & 0xFFL);
		}

		return seed;
	}

	private static byte[] sha256(byte[] input) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(input);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is required by the JRE spec but is missing", e);
		}
	}
}
