package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.item.crafting.Recipe;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * AR12's item half: <b>a named item consumed as material produces an ordinary product</b> (Artifacts
 * §8.3), and <b>a named item transformed into another form of itself keeps its name</b> (§8.2).
 *
 * <p><b>The mechanic being declined is the only one in this system that lets a named object
 * multiply.</b> Vanilla hands several kinds of result an input's whole component set without being
 * asked to, and for the cloning recipes the input survives the craft — so an inherited flag is two
 * live items and one record. That failure has no symptom: both items read as the same named thing,
 * every lookup succeeds, and the first report of it is a player asking which of their two identical
 * famous books is the famous one.
 *
 * <p><b>So the guard is about the class rather than the three recipes we thought of.</b> It reads the
 * shipped Minecraft jar and pins which classes can inherit anything at all — a list that changes when
 * Mojang adds a recipe rather than when we happen to notice one. The cut is one line at the one call
 * they all make ({@code TransmuteRecipeMixin}); the exception §8.2 names is put back afterwards by a
 * door that files an event for it ({@code SmithingHook}).
 *
 * <p><b>No stack is built below, and that is a limit of the suite rather than a choice.</b>
 * {@code ModRegistries} cannot be class-loaded without the mod loader — its attachments are
 * implemented by Fabric mixins — so nothing here can flag an item, and the behaviour of the two doors
 * is exercised on a running server through {@code /dwarfcraft debug transform}, the way the mint's
 * own behaviour has been since AR2b. <b>The loss is smaller than it looks</b>: what a stack test
 * could show is that one recipe inherits or does not, and what the scan shows is which recipes can,
 * for every recipe the game ships.
 */
class InheritanceIsCutTest {
	/**
	 * <b>Every vanilla class that can carry an input's components onto an output.</b> Each is a
	 * decision: a result assembled out of something already in the world, where a flag would otherwise
	 * ride across unasked.
	 *
	 * <p>Two of them are why §8.3 exists at all — a cloned book and a duplicated banner leave the
	 * original in the grid, so an inherited flag is two live items and one record. The rest consume
	 * what they read, and a flag riding across those would be §8.2's rule applied to a transformation
	 * nobody has decided about (§12).
	 */
	private static final Set<String> INHERITING = Set.of(
			"net/minecraft/world/item/crafting/BannerDuplicateRecipe.class",
			"net/minecraft/world/item/crafting/BookCloningRecipe.class",
			"net/minecraft/world/item/crafting/DyeRecipe.class",
			"net/minecraft/world/item/crafting/FireworkStarFadeRecipe.class",
			"net/minecraft/world/item/crafting/MapExtendingRecipe.class",
			"net/minecraft/world/item/crafting/ShieldDecorationRecipe.class",
			"net/minecraft/world/item/crafting/SmithingTransformRecipe.class",
			"net/minecraft/world/item/crafting/TransmuteRecipe.class");

	/**
	 * <b>The class, read off the shipped jar.</b> Every result that inherits anything is assembled
	 * through one helper, and this is the set of its callers. A ninth arrives as a failing build with
	 * the new class named, which is the review a new way to multiply a named object deserves.
	 *
	 * <p>Read as bytes rather than by reflection, for the reason the source scans in this package are
	 * read as text: a reflective check has to know what to ask about, and this sees the call the way
	 * somebody reading Mojang's diff would.
	 */
	@Test
	void everyResultThatInheritsAnythingComesThroughTheOneHelper() {
		assertEquals(INHERITING, classesMentioning("createWithOriginalComponents"),
				"the set of recipes that carry an input's components onto their output has changed; "
						+ "each new one is a way for a named object to multiply (§8.3), and each lost "
						+ "one may be a transformation that has stopped preserving a name (§8.2)");
	}

	/**
	 * <b>And there is no second route.</b> The helper is interesting because it is shared; what makes
	 * the cut cover the class is that nothing else in the crafting package reads a stack's patch at
	 * all. Everything else assembles from a bare template and has nothing to inherit.
	 */
	@Test
	void nothingElseInTheCraftingPackageReadsAStacksComponents() {
		Set<String> reading = new TreeSet<>(classesMentioning("getComponentsPatch"));
		reading.removeIf(entry -> !entry.startsWith("net/minecraft/world/item/crafting/"));

		assertEquals(Set.of("net/minecraft/world/item/crafting/TransmuteRecipe.class"), reading,
				"a recipe class reads an input's component patch without going through the helper "
						+ "this mod cuts inheritance at; the cut no longer covers the class (§8.3)");
	}

	/**
	 * <b>The cut is made at that call, through the one file that may name the flag.</b> The scans above
	 * are about vanilla; this ties them to the line that does the work, and fails if the injection is
	 * ever retargeted at a single recipe.
	 */
	@Test
	void theCutIsMadeAtTheSharedCall() {
		String mixin = read(Path.of("src/main/java/com/dwarfcraft/mixin/TransmuteRecipeMixin.java"));

		assertTrue(mixin.contains("createWithOriginalComponents"),
				"the inheritance cut no longer targets the shared assembler");
		assertTrue(mixin.contains("getComponentsPatch"),
				"the inheritance cut no longer narrows the patch that assembler reads");
		assertTrue(mixin.contains("ArtifactMint.uninherited("),
				"the inheritance cut no longer goes through the one file that may name the flag (§1)");
		assertTrue(mixin.contains("require = 1"),
				"a missed injection is now silent, and what it produces is a quiet lie rather than a "
						+ "crash: results inheriting a name nothing filed an event for");
	}

	/**
	 * <b>Done criterion: smelting a named sword yields an ordinary nugget</b> (§8.3).
	 *
	 * <p><b>Asserted as an absence from the set above, which is the stronger form of it.</b> A test
	 * that put a flagged sword into a furnace recipe would say this about one recipe; the set says it
	 * about every cooking recipe there will ever be, because a cooking result is assembled from the
	 * recipe's own template and there is no path by which one could reach the input's components at
	 * all. <b>No code of ours runs on this path</b> — §8.3 is satisfied here by an absence, and this
	 * is what fails if that stops being true.
	 */
	@Test
	void nothingThatConsumesAnItemAsMaterialInheritsFromIt() {
		Set<String> inheriting = classesMentioning("createWithOriginalComponents");
		Set<String> shipped = shipped();

		for (String consuming : List.of("SmeltingRecipe", "BlastingRecipe", "SmokingRecipe",
				"CampfireCookingRecipe", "AbstractCookingRecipe", "ShapedRecipe", "ShapelessRecipe",
				"StonecutterRecipe", "SingleItemRecipe")) {
			String entry = "net/minecraft/world/item/crafting/" + consuming + ".class";

			// Existence first, or a class Mojang renamed would satisfy the assertion below by not
			// being there — the shape of vacuous pass this project keeps writing guards against.
			assertTrue(shipped.contains(entry), consuming + " is no longer a class in this Minecraft; "
					+ "the assertion below it passes by absence and says nothing");
			assertFalse(inheriting.contains(entry),
					consuming + " now carries an input's components onto its output; the product of a "
							+ "named object consumed as material must be ordinary (§8.3)");
		}
	}

	/**
	 * <b>And the netherite upgrade is the one that does inherit</b>, which is what §8.2 is built on and
	 * what §8.3 has to be defended against everywhere else.
	 *
	 * <p>This is what fails the day Mojang stops copying the base's patch onto a smithing result — at
	 * which point the hook becomes the only thing keeping a name across an upgrade. It will keep it,
	 * because the door writes the reference itself rather than trusting the one vanilla copied; but
	 * this file should say out loud that the ground moved.
	 */
	@Test
	void theNetheriteUpgradeIsAssembledOutOfTheBladeThatWentIn() {
		assertTrue(
				classesMentioning("createWithOriginalComponents")
						.contains("net/minecraft/world/item/crafting/SmithingTransformRecipe.class"),
				"a smithing transform no longer reads the base stack, so an upgrade is a wholly new "
						+ "object as far as vanilla is concerned and §8.2 rests on the hook alone");
	}

	/**
	 * <b>The transformation door is the only thing that puts a name back on a result</b>, and it is
	 * reached from the one hook that knows about the one transformation §8.2 settles.
	 *
	 * <p>Source rather than behaviour, because the behaviour is unreachable from this suite: what can
	 * be said here is that no second caller has appeared, which is the same review
	 * {@code OneMintingDoorTest} gives the mint.
	 */
	@Test
	void theNameIsPutBackByOneHookAndNoOther() {
		// DebugCommand is the second caller and is meant to be: the door takes two stacks and cannot
		// be reached from this suite at all, so a subcommand is where it is walked through — the same
		// arrangement AR2b made for the mint, and pinned one call at a time by ReadOnlyCommandTest.
		assertEquals(Set.of("DebugCommand.java", "SmithingHook.java"),
				filesMatching("ArtifactMint.transform("),
				"something else carries a name across a transformation; which recipes preserve a name "
						+ "is decided per recipe (§12), and each one arrives as a decision");

		assertEquals(Set.of("TransmuteRecipeMixin.java"), filesMatching("ArtifactMint.uninherited("),
				"something other than the one cut filters the flag out of a component patch");
	}

	/**
	 * Which classes in the shipped Minecraft jar mention {@code symbol} in their constant pool.
	 *
	 * <p>Streamed a class at a time rather than read whole, because the jar is tens of thousands of
	 * classes and this runs inside the same JVM as the rest of the suite.
	 */
	private static Set<String> classesMentioning(String symbol) {
		Set<String> found = new TreeSet<>();
		byte[] needle = symbol.getBytes(StandardCharsets.UTF_8);

		try (JarFile jar = new JarFile(minecraft().toFile())) {
			Enumeration<JarEntry> entries = jar.entries();

			while (entries.hasMoreElements()) {
				JarEntry entry = entries.nextElement();

				if (!entry.getName().endsWith(".class")) {
					continue;
				}

				try (InputStream bytes = jar.getInputStream(entry)) {
					if (contains(bytes, needle)) {
						found.add(entry.getName());
					}
				}
			}
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read the Minecraft jar", failure);
		}

		return found;
	}

	/** Every class the shipped Minecraft jar holds, by entry name. */
	private static Set<String> shipped() {
		Set<String> classes = new TreeSet<>();

		try (JarFile jar = new JarFile(minecraft().toFile())) {
			Enumeration<JarEntry> entries = jar.entries();

			while (entries.hasMoreElements()) {
				String name = entries.nextElement().getName();

				if (name.endsWith(".class")) {
					classes.add(name);
				}
			}
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read the Minecraft jar", failure);
		}

		return classes;
	}

	/** Where the game this is compiled against actually is. */
	private static Path minecraft() {
		try {
			return Path.of(Recipe.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		} catch (URISyntaxException malformed) {
			throw new IllegalStateException("the Minecraft classes are not on a readable path, so the "
					+ "scans in this file cannot see what the game ships", malformed);
		}
	}

	/** Every {@code .java} under {@code src/main/java} containing {@code call}, by file name. */
	private static Set<String> filesMatching(String call) {
		Set<String> matched = new TreeSet<>();

		try (var sources = Files.walk(Path.of("src/main/java"))) {
			sources.filter(path -> path.toString().endsWith(".java"))
					.filter(path -> read(path).contains(call))
					.forEach(path -> matched.add(path.getFileName().toString()));
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read src/main/java", failure);
		}

		return matched;
	}

	/** Whether {@code needle} appears in the stream, matched byte by byte with no buffer of it kept. */
	private static boolean contains(InputStream haystack, byte[] needle) throws IOException {
		int matched = 0;

		for (int read = haystack.read(); read >= 0; read = haystack.read()) {
			// Restart from one rather than from zero on a mismatch that is itself the first byte, so
			// a needle whose start repeats is not skipped past.
			matched = (byte) read == needle[matched] ? matched + 1
					: (byte) read == needle[0] ? 1 : 0;

			if (matched == needle.length) {
				return true;
			}
		}

		return false;
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
