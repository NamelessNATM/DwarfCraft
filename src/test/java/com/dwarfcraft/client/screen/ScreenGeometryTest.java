package com.dwarfcraft.client.screen;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.Hardware;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.dwarfcraft.sim.sizing.WorldSizing;

import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Supplier;

/**
 * Every control on a screen this mod owns can be reached, at every window size and GUI scale a
 * player can actually be at.
 *
 * <p><b>Why this exists.</b> Three layout defects shipped in a row and all three reached a
 * screenshot, because nothing in the suite looked at where a widget was: the entry button landed on
 * top of Create New World at most scales; it was re-added on every screen init and piled up six
 * deep; and the sizing screen's content column ran off the top of the window, taking the world size
 * dial with it at every window size tested at its own auto GUI scale. None is reachable from the
 * model. All three are one assertion over the widget tree.
 *
 * <p><b>The invariant.</b> At every standard scale, from the minimum supported window size upward:
 * every interactive widget lies entirely inside the thing that can show it, and no two of them
 * overlap. "The thing that can show it" is the screen, unless the widget is inside a scrolling
 * container, in which case it is the band that container's scrollbar can actually travel over —
 * because content below the fold of a scroll view is reached, not lost, and a check that could not
 * tell those apart would forbid the fix for the third defect.
 *
 * <p><b>No rendering, no pixels, no timing.</b> The layout classes are vanilla's, the arithmetic in
 * them is vanilla's, and the answer is a set of integers. The only thing standing in for the running
 * game is the glyph advance ({@link FixedWidthFont}) — and it stands in high rather than low, so a
 * text block measures at least as tall here as it draws.
 *
 * <p>Adding a screen to this test is one entry in {@link #screens()}.
 */
class ScreenGeometryTest {
	/**
	 * Fixed rather than detected. {@code Hardware.detect} reads this machine's heap and disk, which
	 * moves the feasibility line, which moves the height of the readout block, which moves every
	 * widget under it — a geometry test whose geometry depends on the runner is not a test.
	 */
	private static final Hardware MACHINE =
			new Hardware(8L * 1024 * 1024 * 1024, 8, 4, 512L * 1024 * 1024 * 1024);

	/**
	 * Window sizes worth caring about: Minecraft's own default window, and the common desktop and
	 * laptop resolutions a player is full-screen at.
	 */
	private static final int[][] WINDOWS = {
		{854, 480}, {1280, 720}, {1366, 768}, {1600, 900}, {1920, 1080}, {2560, 1440},
	};

	/**
	 * The smallest effective size vanilla will ever hand a screen: {@code Window.calculateScale}
	 * stops raising the GUI scale the moment the next step would go under it.
	 */
	private static final int MIN_WIDTH = 320;

	private static final int MIN_HEIGHT = 240;

	@BeforeAll
	static void english() {
		ShippedLanguage.install();
	}

	/** One entry per screen this mod owns, as a supplier because a screen is laid out once. */
	private static List<Named> screens() {
		return List.of(new Named("SizingScreen", () -> new SizingScreen(null, new FixedWidthFont(),
				null, null,
				WorldSizing.of(WorldSize.MEDIUM, CivDensity.NORMAL, 250, OptionalInt.empty())
						.sizing(),
				MACHINE)));
	}

	private record Named(String name, Supplier<Screen> screen) {
		@Override
		public String toString() {
			return name;
		}
	}

	/**
	 * What {@code Screen.init(int, int)} does, minus its last two lines.
	 *
	 * <p>Those two lines narrate, and narration reads the client's last input type, so the public
	 * entry point needs a running game and this does not. Everything that decides where a widget
	 * goes happens before them, in this order, and is called here in that order. Reflection because
	 * both are {@code protected} on {@code Screen} and this test is not in Mojang's package.
	 */
	private static void layOut(Screen screen, int width, int height) {
		screen.width = width;
		screen.height = height;

		try {
			Method init = Screen.class.getDeclaredMethod("init");
			Method reposition = Screen.class.getDeclaredMethod("repositionElements");
			init.setAccessible(true);
			reposition.setAccessible(true);

			Method clear = Screen.class.getDeclaredMethod("clearWidgets");
			clear.setAccessible(true);
			clear.invoke(screen);

			init.invoke(screen);
			reposition.invoke(screen);
		} catch (ReflectiveOperationException failed) {
			throw new IllegalStateException("cannot lay out " + screen.getClass(), failed);
		}
	}

	private record Frame(int left, int top, int right, int bottom, String what) {
		boolean contains(AbstractWidget widget) {
			return widget.getX() >= left && widget.getY() >= top
					&& widget.getX() + widget.getWidth() <= right
					&& widget.getY() + widget.getHeight() <= bottom;
		}
	}

	private record Placed(AbstractWidget widget, Frame frame) {
		String describe() {
			return "\"" + widget.getMessage().getString() + "\" at x="
					+ widget.getX() + ".." + (widget.getX() + widget.getWidth())
					+ " y=" + widget.getY() + ".." + (widget.getY() + widget.getHeight());
		}

		boolean overlaps(Placed other) {
			return widget.getX() < other.widget.getX() + other.widget.getWidth()
					&& other.widget.getX() < widget.getX() + widget.getWidth()
					&& widget.getY() < other.widget.getY() + other.widget.getHeight()
					&& other.widget.getY() < widget.getY() + widget.getHeight();
		}
	}

	@ParameterizedTest(name = "{0} fits at every supported window size and GUI scale")
	@MethodSource("screens")
	void everyControlIsReachableAndNoneOverlaps(Named named) {
		List<String> failures = new ArrayList<>();

		for (int[] window : WINDOWS) {
			for (int scale = 1; scale <= autoScale(window[0], window[1]); scale++) {
				int width = Math.ceilDiv(window[0], scale);
				int height = Math.ceilDiv(window[1], scale);

				if (width < MIN_WIDTH || height < MIN_HEIGHT) {
					continue;
				}

				check(named, width, height, scale, failures);
			}
		}

		// The floor itself, whatever window and scale produce it — the case a sweep over real
		// resolutions can miss and a player on a resized window cannot.
		check(named, MIN_WIDTH, MIN_HEIGHT, 0, failures);

		if (!failures.isEmpty()) {
			fail(named.name() + " has " + failures.size() + " geometry failure(s):\n  "
					+ String.join("\n  ", failures));
		}
	}

	private static void check(Named named, int width, int height, int scale, List<String> failures) {
		Screen screen = named.screen().get();
		layOut(screen, width, height);

		String where = named.name() + " at " + width + "x" + height
				+ (scale == 0 ? " (minimum)" : " (scale " + scale + ")") + ": ";

		List<Placed> placed = new ArrayList<>();
		collect(screen.children(), new Frame(0, 0, width, height, "the screen"), placed);

		for (Placed widget : placed) {
			if (!widget.frame().contains(widget.widget())) {
				failures.add(where + widget.describe() + " is outside " + widget.frame().what()
						+ " (x=" + widget.frame().left() + ".." + widget.frame().right()
						+ " y=" + widget.frame().top() + ".." + widget.frame().bottom() + ")");
			}
		}

		// Only widgets sharing a clip frame can collide. A scrolling container scissors its
		// children, so a dial below the fold is behind the viewport rather than on top of the
		// footer, and the container is not colliding with the things it contains.
		for (Frame frame : placed.stream().map(Placed::frame).distinct().toList()) {
			List<Placed> siblings = placed.stream().filter(p -> p.frame() == frame).toList();

			for (int i = 0; i < siblings.size(); i++) {
				for (int j = i + 1; j < siblings.size(); j++) {
					if (siblings.get(i).overlaps(siblings.get(j))) {
						failures.add(where + siblings.get(i).describe() + " overlaps "
								+ siblings.get(j).describe());
					}
				}
			}
		}
	}

	/**
	 * Every interactive widget in the tree, each paired with the frame it has to fit inside.
	 *
	 * <p>Text is skipped: a label that wraps a pixel wide of its column is a typographic complaint,
	 * not a control a player cannot use, and this test is about controls a player cannot use.
	 */
	private static void collect(List<? extends GuiEventListener> children, Frame frame,
			List<Placed> into) {
		for (GuiEventListener child : children) {
			if (child instanceof AbstractScrollArea area && child instanceof ContainerEventHandler
					container) {
				// The container itself must fit on screen; its children need only fit inside what
				// the scrollbar can travel over, which is the viewport plus everything below the
				// fold. Children are laid out from the top at scroll zero, which is where init
				// leaves them.
				into.add(new Placed(area, frame));
				collect(container.children(),
						new Frame(area.getX(), area.getY(), area.getX() + area.getWidth(),
								area.getY() + area.getHeight() + area.maxScrollAmount(),
								"the scrollable area of \"" + area.getMessage().getString() + "\""),
						into);
			} else if (child instanceof ContainerEventHandler container) {
				collect(container.children(), frame, into);
			} else if (child instanceof AbstractWidget widget
					&& !(child instanceof AbstractStringWidget)) {
				into.add(new Placed(widget, frame));
			}
		}
	}

	/** Vanilla's rule, from {@code Window.calculateScale}. */
	private static int autoScale(int width, int height) {
		int scale = 1;

		while (width / (scale + 1) >= MIN_WIDTH && height / (scale + 1) >= MIN_HEIGHT) {
			scale++;
		}

		return scale;
	}

	/**
	 * The entry button on vanilla's create-world screen: one of it however many times the screen is
	 * built, sharing its siblings' column and width, and colliding with none of them.
	 *
	 * <p>Vanilla's own screen cannot be built without a running game, so the grid it appends into is
	 * built here with two stand-ins for Game Rules and Data Packs. That is enough for both halves of
	 * what went wrong: the button used to be positioned against the screen's bottom edge and landed
	 * on Create New World, and it used to be appended on every init and piled up.
	 */
	@Test
	void theEntryButtonJoinsVanillasGridExactlyOnce() {
		GridLayout grid = new GridLayout().spacing(4);
		grid.addChild(Button.builder(Component.literal("Game Rules"), press -> {
		}).width(210).build(), 0, 0);
		grid.addChild(Button.builder(Component.literal("Data Packs"), press -> {
		}).width(210).build(), 1, 0);

		for (int i = 0; i < 5; i++) {
			SizingButton.appendOnce(grid, press -> {
			});
		}

		List<AbstractWidget> rows = new ArrayList<>();
		grid.visitChildren(child -> {
			if (child instanceof AbstractWidget widget) {
				rows.add(widget);
			}
		});

		assertTrue(rows.size() == 3, "the grid holds " + rows.size() + " buttons after five inits");

		grid.arrangeElements();

		for (int i = 0; i < rows.size(); i++) {
			for (int j = i + 1; j < rows.size(); j++) {
				Placed one = new Placed(rows.get(i), null);
				assertTrue(!one.overlaps(new Placed(rows.get(j), null)),
						one.describe() + " overlaps " + new Placed(rows.get(j), null).describe());
			}
		}

		assertTrue(rows.stream().allMatch(row -> row.getWidth() == rows.getFirst().getWidth()),
				"the entry button is the odd width in vanilla's column");
	}

	@ParameterizedTest(name = "{0} lays out identically when rebuilt")
	@MethodSource("screens")
	void widgetsDoNotAccumulateAcrossRebuilds(Named named) {
		Screen screen = named.screen().get();
		layOut(screen, 854, 480);

		int once = screen.children().size();

		// What a resize does. The entry button on vanilla's create-world screen was added on every
		// init and never removed, and a scale sweep left six of them stacked at three stale
		// positions, all still clickable; the count is the cheap half of that check.
		for (int i = 0; i < 4; i++) {
			layOut(screen, 854, 480);
		}

		assertTrue(screen.children().size() == once,
				named.name() + " had " + once + " widgets after one layout and "
						+ screen.children().size() + " after five");
	}
}
