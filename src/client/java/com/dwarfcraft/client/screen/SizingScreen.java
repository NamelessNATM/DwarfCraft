package com.dwarfcraft.client.screen;

import com.dwarfcraft.registry.ModRegistries;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.sizing.Feasibility;
import com.dwarfcraft.sim.sizing.Grounding;
import com.dwarfcraft.sim.sizing.Hardware;
import com.dwarfcraft.sim.sizing.SizingCap;
import com.dwarfcraft.sim.sizing.SizingEstimate;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.dwarfcraft.sim.sizing.WorldSizing;
import com.dwarfcraft.sim.time.WorldAge;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.layouts.CommonLayouts;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.gamerules.GameRules;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.Set;

/**
 * The world sizing menu: the dials, and everything they imply, before the world exists.
 *
 * <p><b>It shows what it derived.</b> Dimensions, civilizations, sites, founding time and
 * world-data size are all on screen and all move as the dials move, because the alternative — three words and
 * a surprise twenty minutes later — is what this screen exists to replace. The numbers come from
 * {@code SizingEstimate} on the server side of the mod, not from a copy of the model living here:
 * the client renders and requests, it never decides.
 *
 * <p><b>Two modes, one set of dials underneath.</b> Single-player offers size and density, which are
 * orthogonal — boundary is how far the world goes and density is how full it feels, and cost follows
 * the second (§S7.1b). A multiplayer host is asked for the one number they actually know, expected
 * players, and the size is derived from it with density held constant, so a bigger world comes out
 * fuller rather than emptier. The Advanced toggle shows the underlying values in either mode, so the
 * collapse is never a black box.
 *
 * <p><b>Every derived line says what it rests on.</b> A {@link Grounding} marker is appended to each
 * one and explained in a legend under the block, because the numbers are unlike each other: the
 * machine is measured, world data is projected from measured rates, the founding band is a model,
 * and the civilization count is a request no system honours yet. Unmarked they read as one voice,
 * which is how an estimate for an unbuilt system once left this screen as a founding measurement.
 *
 * <p><b>The feasibility band warns and never blocks.</b> There is no world this screen refuses to
 * create. Above the line it says so and names the largest world this machine is recommended for.
 *
 * <p><b>The civilization count is one dial whose default is not one of its positions.</b> "From
 * world size" is a default a game rule cannot hold — a rule's default is a constant and this one
 * reads off the size dials above it (§S3.2.1) — so it is a state, and the state is <em>whether
 * anybody has touched the dial</em>, not where the handle sits. Untouched, the handle rests on the
 * count the size implies and the label says where that came from, so the count follows the size
 * dials and a player who picks Large afterwards gets Large's number. Any move commits that position
 * as a choice and the label drops the qualifier. The absence is not a position at the bottom of the
 * range: that shipped at T2.3b, where a click two pixels wide was the whole difference between the
 * default and a world of one civilization.
 *
 * <p>Committing is one-way within a visit — there is no gesture back to the derived state short of
 * leaving and re-entering. Vanilla's game rules offer no revert either, and the affordance that
 * suggests itself, a detent at one end of the travel, is the T2.3b defect again.
 *
 * <p><b>Nothing is written until Done.</b> The dials are pending state on this screen; the four
 * game rules they travel in are only touched on the way out, so a cancelled visit leaves the
 * world-creation screen exactly as it was found.
 */
public final class SizingScreen extends Screen {
	private static final Component TITLE = Component.translatable("dwarfcraft.sizing.title");

	/**
	 * 300 rather than vanilla's usual 310, because the column scrolls: {@code ScrollableLayout}
	 * reserves a scrollbar's width on both sides so the content stays centred whether or not the bar
	 * is showing, which is 10 a side. At the 320-wide floor a 310 column came to 330 and hung off
	 * both edges — found by the geometry test at the one size the resolution sweep never produced.
	 */
	private static final int CONTENT_WIDTH = 300;

	/** Two of these and one gap is exactly {@link #CONTENT_WIDTH}, so the size row squares up. */
	private static final int DIAL_WIDTH = 146;

	private final Screen parent;

	private final GameRules rules;

	private final Hardware hardware;

	private WorldSize size;

	private CivDensity density;

	private int preHistoryYears;

	private OptionalInt civilizations;

	private boolean multiplayer;

	private int expectedPlayers = 8;

	private boolean advanced;

	private HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);

	/**
	 * The content column's viewport. Held across {@link #repositionElements()} because the height it
	 * has to fit into is only known there, and changes on every resize.
	 */
	private ScrollableLayout column;

	/**
	 * Opens onto {@code rules} — the world-creation screen's own pending rules, which is where the
	 * three dials live until the world is made. {@code savesDirectory} is what the disk half of the
	 * feasibility check is measured against, so it has to be the folder this world will land in.
	 */
	public SizingScreen(Screen parent, GameRules rules, Path savesDirectory) {
		this(Minecraft.getInstance(), Minecraft.getInstance().font, parent, rules,
				ModRegistries.sizingFrom(rules).sizing(), Hardware.detect(savesDirectory));
	}

	/**
	 * The same screen with the two things it cannot work out for itself handed in: the sizing the
	 * dials open on, and the machine the feasibility band is judged against.
	 *
	 * <p>This is what {@code ScreenGeometryTest} builds. The public constructor reads both off
	 * a running game — {@code ModRegistries}' static initialiser registers game rules and attachments
	 * and throws outside one — and {@code Hardware.detect} answers differently on every machine,
	 * which would make the readout's height, and so the whole column's geometry, a property of the
	 * test runner. Neither is a decision this screen makes; both are inputs, and they are written
	 * here as inputs.
	 */
	SizingScreen(Minecraft client, Font font, Screen parent, GameRules rules, WorldSizing current,
			Hardware hardware) {
		super(client, font, TITLE);
		this.parent = parent;
		this.rules = rules;
		this.hardware = hardware;

		this.size = current.size();
		this.density = current.density();
		this.preHistoryYears = current.preHistoryYears();
		this.civilizations = current.civilizations();
	}

	@Override
	protected void init() {
		// Rebuilt rather than mutated: the multiplayer and advanced toggles change which widgets
		// exist, and a screen that hides widgets instead of dropping them leaves them focusable and
		// narrated. A fresh layout each time also keeps children from accumulating across rebuilds.
		layout = new HeaderAndFooterLayout(this);
		layout.addTitleHeader(TITLE, font);

		LinearLayout contents = LinearLayout.vertical().spacing(8);

		contents.addChild(CommonLayouts.labeledElement(font,
				CycleButton.booleanBuilder(
						Component.translatable("dwarfcraft.sizing.mode.multiplayer"),
						Component.translatable("dwarfcraft.sizing.mode.singleplayer"), multiplayer)
						.withValues(true, false)
						.create(0, 0, DIAL_WIDTH, Button.DEFAULT_HEIGHT,
								Component.translatable("dwarfcraft.sizing.mode"),
								(button, value) -> {
									multiplayer = value;
									rebuildWidgets();
								}),
				Component.translatable("dwarfcraft.sizing.mode")));

		if (multiplayer) {
			contents.addChild(new IntSlider(DIAL_WIDTH, 1, WorldSizing.MAX_SIZED_PLAYERS, 1,
					expectedPlayers, "dwarfcraft.sizing.players", players -> {
						expectedPlayers = players;
						refresh();
					}));
		} else {
			LinearLayout dials = LinearLayout.horizontal().spacing(8);

			dials.addChild(CycleButton.<WorldSize>builder(
					value -> Component.translatable("dwarfcraft.sizing.size." + value.getSerializedName()),
					size)
					.withValues(WorldSize.values())
					.create(0, 0, DIAL_WIDTH, Button.DEFAULT_HEIGHT,
							Component.translatable("dwarfcraft.sizing.size"),
							(button, value) -> {
								size = value;
								refresh();
							}));

			dials.addChild(CycleButton.<CivDensity>builder(
					value -> Component.translatable("dwarfcraft.sizing.density." + value.getSerializedName()),
					density)
					.withValues(CivDensity.values())
					.create(0, 0, DIAL_WIDTH, Button.DEFAULT_HEIGHT,
							Component.translatable("dwarfcraft.sizing.density"),
							(button, value) -> {
								density = value;
								refresh();
							}));

			contents.addChild(dials);
		}

		// The year dial sits with the other two rather than on the vanilla game-rules screen,
		// because it is a sizing dial: it multiplies the population directly (§S7.1c), and a player
		// who cannot see it beside the size has no way to understand why the estimate moved.
		contents.addChild(new IntSlider(CONTENT_WIDTH, 0, WorldAge.MAX_PRE_HISTORY_YEARS,
				25, preHistoryYears, "dwarfcraft.sizing.years", years -> {
					preHistoryYears = years;
					refresh();
				}));

		// Below the size dials because it reads off them: "from world size" is only meaningful beside
		// the size that is implying it.
		//
		// The handle opens on the count the size implies, so the first move is an adjustment of the
		// default rather than a jump away from it — and so that the default is not a position on the
		// track. The absence used to be one: one step of 302 on a 310-pixel track, where a click two
		// pixels right of the left edge silently turned "from world size (9)" into "1" with the handle
		// still hard against the end (§S3.2.1, T2.3b). Leaving the default is the commonest thing a
		// player does here and it must not be one stray pixel from a world with one civilization in
		// it. What separates the two states now is whether this callback has ever fired.
		contents.addChild(new IntSlider(CONTENT_WIDTH, CivilizationCount.NONE, CivilizationCount.MAX,
				1, CivilizationCount.read(civilizations, current().sizing().shape()).count(),
				this::civilizationsLabel, count -> {
					civilizations = OptionalInt.of(count);
					refresh();
				}));

		contents.addChild(new MultiLineTextWidget(derivedText(), font).setMaxWidth(CONTENT_WIDTH));

		contents.addChild(CycleButton.booleanBuilder(
				Component.translatable("dwarfcraft.sizing.advanced.shown"),
				Component.translatable("dwarfcraft.sizing.advanced.hidden"), advanced)
				.withValues(true, false)
				.create(0, 0, DIAL_WIDTH, Button.DEFAULT_HEIGHT,
						Component.translatable("dwarfcraft.sizing.advanced"),
						(button, value) -> {
							advanced = value;
							rebuildWidgets();
						}));

		if (advanced) {
			contents.addChild(new MultiLineTextWidget(advancedText(), font).setMaxWidth(CONTENT_WIDTH));
		}

		// The column scrolls rather than sitting at an absolute offset. HeaderAndFooterLayout puts its
		// contents at min(headerHeight + 30, height - footerHeight - contentHeight) and does not clamp
		// that at zero, so a column taller than the viewport is positioned above the top edge and the
		// widgets up there are simply gone — not clipped, not scrolled to, unreachable. At T2.3c that
		// was four dials including World size, at every window size tested at its own auto GUI scale.
		// This is vanilla's own answer to the same problem, used the way DialogScreen uses it.
		column = new ScrollableLayout(minecraft, contents, layout.getContentHeight());
		layout.addToContents(column);

		LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
		footer.addChild(Button.builder(CommonComponents.GUI_DONE,
				button -> applyAndClose()).width(Button.DEFAULT_WIDTH).build());
		footer.addChild(Button.builder(CommonComponents.GUI_CANCEL,
				button -> onClose()).width(Button.DEFAULT_WIDTH).build());

		layout.visitWidgets(this::addRenderableWidget);
		repositionElements();
	}

	@Override
	protected void repositionElements() {
		// The viewport's height is the window's, minus header and footer, and it is only knowable
		// here — a resize reaches the screen through this method and not through init.
		column.arrangeElements();
		column.setMaxHeight(layout.getContentHeight());
		layout.arrangeElements();
	}

	/**
	 * The sizing the dials currently describe, and anything the model refused to give.
	 *
	 * <p>In multiplayer mode this is derived from the player count, so the size and density shown in
	 * the readout are outputs rather than inputs — which is the whole of what "collapses to expected
	 * players" means.
	 */
	private WorldSizing.Result current() {
		return multiplayer
				? WorldSizing.forPlayers(expectedPlayers, preHistoryYears, civilizations)
				: WorldSizing.of(size, density, preHistoryYears, civilizations);
	}

	/**
	 * The civilization dial's label at {@code atHandle}: the number, and — until somebody has moved
	 * it — where that number came from.
	 *
	 * <p>The derived value is shown rather than hidden behind the word, because a control that says
	 * only "from world size" tells a player nothing about what turning it would change; the qualifier
	 * is what says the number is not yet a decision. Which of the two states this is, and the number
	 * in it, is {@link CivilizationCount#read(OptionalInt, com.dwarfcraft.sim.sizing.WorldShape)} —
	 * the model's answer rather than this screen's, so that a screen coercing the absent dial into a
	 * count is a failing test rather than a world founded with a number nobody chose.
	 */
	private Component civilizationsLabel(int atHandle) {
		CivilizationCount.Reading reading = CivilizationCount.read(
				civilizations.isEmpty() ? OptionalInt.empty() : OptionalInt.of(atHandle),
				current().sizing().shape());

		return Component.translatable(reading.derived()
				? "dwarfcraft.sizing.civilizations.derived"
				: "dwarfcraft.sizing.civilizations.count", reading.count());
	}

	/** What the dials imply, as the screen shows it. */
	private Component derivedText() {
		WorldSizing.Result result = current();
		SizingEstimate estimate = result.sizing().estimate();
		Feasibility.Assessment feasibility = Feasibility.assess(estimate, hardware);

		List<Component> lines = new ArrayList<>();
		Set<Grounding> used = EnumSet.noneOf(Grounding.class);

		add(lines, used, Grounding.FROM_MODEL,
				Component.translatable("dwarfcraft.sizing.derived.dimensions",
						estimate.blocksAcross(), estimate.blocksAcross(), estimate.civilizedRegions()));

		// A dial read back, not a projection: the founding seats exactly this many civilizations, and
		// the census behind T3.1 measured every shape on this menu doing so. The marker is what tells
		// it apart from the estimates around it; see Grounding for the readout quoted without one.
		add(lines, used, Grounding.AS_SET,
				Component.translatable("dwarfcraft.sizing.derived.civilizations",
						estimate.civilizations()));

		add(lines, used, Grounding.FROM_MODEL,
				Component.translatable("dwarfcraft.sizing.derived.settlements", estimate.sites()));
		add(lines, used, Grounding.FROM_MODEL,
				Component.translatable("dwarfcraft.sizing.derived.founding",
						estimate.generationTime().description()));

		// A number rather than a band, because the population rate under it is measured over whole
		// foundings (§E6) and holds to about a percent across seeds. What is left uncertain is which
		// regions a given seed civilizes, and the marker's legend is where that few percent is said.
		add(lines, used, Grounding.FROM_MEASURED_RATES,
				Component.translatable("dwarfcraft.sizing.derived.worlddata",
						estimate.describeWorldData()));

		add(lines, used, Grounding.FROM_MODEL,
				Component.translatable("dwarfcraft.sizing.derived.feasibility",
								Component.translatable("dwarfcraft.sizing.band." + feasibility.band().name().toLowerCase(Locale.ROOT)),
								feasibility.reason())
						.withStyle(colourOf(feasibility.band())));

		feasibility.recommendedMaximum().ifPresent(recommended -> add(lines, used,
				Grounding.FROM_MODEL,
				Component.translatable("dwarfcraft.sizing.derived.recommended",
								Component.translatable("dwarfcraft.sizing.size." + recommended.size().getSerializedName()),
								Component.translatable("dwarfcraft.sizing.density." + recommended.density().getSerializedName()),
								recommended.preHistoryYears())
						.withStyle(ChatFormatting.GRAY)));

		// A cap is what was refused of the request, which is the same kind of thing as the dials.
		for (SizingCap cap : result.caps()) {
			add(lines, used, Grounding.AS_SET,
					Component.literal(cap.describe()).withStyle(ChatFormatting.YELLOW));
		}

		lines.addAll(legend(used));
		return join(lines);
	}

	/** The underlying values, so the collapse and the ladder are both inspectable. */
	private Component advancedText() {
		WorldSizing sizing = current().sizing();
		SizingEstimate estimate = sizing.estimate();

		List<Component> lines = new ArrayList<>();
		Set<Grounding> used = EnumSet.noneOf(Grounding.class);

		add(lines, used, Grounding.AS_SET,
				Component.translatable("dwarfcraft.sizing.advanced.dials",
						sizing.size().getSerializedName(), sizing.density().getSerializedName(),
						sizing.preHistoryYears()));
		add(lines, used, Grounding.FROM_MODEL,
				Component.translatable("dwarfcraft.sizing.advanced.extent",
						estimate.radiusRegions(), estimate.civilizedRegions(), estimate.regionsInRadius()));
		add(lines, used, Grounding.FROM_MEASURED_RATES,
				Component.translatable("dwarfcraft.sizing.advanced.figures", estimate.describeFigures()));
		add(lines, used, Grounding.FROM_MODEL,
				Component.translatable("dwarfcraft.sizing.advanced.scopeyears", estimate.scopeYears()));
		add(lines, used, Grounding.MEASURED,
				Component.translatable("dwarfcraft.sizing.advanced.hardware", hardware.describe()));

		lines.addAll(legend(used));
		return join(lines);
	}

	/**
	 * One readout line with its marker on the end, greyed so the marker reads as an annotation and
	 * not as part of the number.
	 *
	 * <p>The only way a line reaches either block, for the reason {@link Grounding} gives: a term
	 * that has not been classified should not be renderable at all. The console readout is built the
	 * same way, from the same enum, so the two surfaces cannot classify a shared term differently
	 * without somebody editing both.
	 */
	private static void add(List<Component> lines, Set<Grounding> used, Grounding grounding,
			Component line) {
		used.add(grounding);
		lines.add(Component.empty().append(line).append(Component.literal("  "))
				.append(Component.translatable(grounding.translationKey())
						.withStyle(ChatFormatting.GRAY)));
	}

	/** What the markers above mean — only the ones this block used, in declaration order. */
	private static List<Component> legend(Set<Grounding> used) {
		List<Component> lines = new ArrayList<>();

		for (Grounding grounding : Grounding.values()) {
			if (used.contains(grounding)) {
				lines.add(Component.translatable(grounding.legendKey())
						.withStyle(ChatFormatting.DARK_GRAY));
			}
		}

		return lines;
	}

	private static ChatFormatting colourOf(Feasibility.Band band) {
		return switch (band) {
			case COMFORTABLE -> ChatFormatting.GREEN;
			case TIGHT -> ChatFormatting.YELLOW;
			case ABOVE_RECOMMENDED -> ChatFormatting.RED;
		};
	}

	private static Component join(List<Component> lines) {
		MutableComponent joined = Component.empty();

		for (int i = 0; i < lines.size(); i++) {
			if (i > 0) {
				joined.append("\n");
			}

			joined.append(lines.get(i));
		}

		return joined;
	}

	/** A dial moved: the readout is stale, and its height may have changed with it. */
	private void refresh() {
		rebuildWidgets();
	}

	/**
	 * Writes the three dials into the pending game rules and leaves.
	 *
	 * <p>{@code null} for the server is what the create-world screen has and what {@code
	 * GameRules.set} expects there — it only uses the server to notify a running one, and none is
	 * running when a world is being created.
	 */
	private void applyAndClose() {
		WorldSizing sizing = current().sizing();

		rules.set(ModRegistries.WORLD_SIZE, sizing.size().ruleValue(), null);
		rules.set(ModRegistries.CIV_DENSITY, sizing.density().ruleValue(), null);
		rules.set(ModRegistries.PRE_HISTORY_YEARS, sizing.preHistoryYears(), null);
		rules.set(ModRegistries.CIVILIZATIONS, ModRegistries.civilizationsRuleValue(sizing), null);

		onClose();
	}

	@Override
	public void onClose() {
		minecraft.setScreenAndShow(parent);
	}
}
