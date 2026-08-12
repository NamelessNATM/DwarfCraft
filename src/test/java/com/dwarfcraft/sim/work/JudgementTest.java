package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What replaced the placeholders, and the two properties that make the replacement worth having.
 */
class JudgementTest {
	private static final RegionId REGION = RegionId.of(0x1234L, 3, -2);
	private static final WorkId WORK = WorkId.of(REGION, 0);
	private static final SiteId SITE = SiteId.of(REGION, 0);
	private static final FigureId AUTHOR = FigureId.of(REGION, 0);

	private static final Identifier MANUSCRIPT =
			Identifier.fromNamespaceAndPath("dwarfcraft", "manuscript");

	/**
	 * <b>The reason this is a component and not two fields.</b> The old record took loose ints, so
	 * "nothing judged this" was spelled zero and one and was indistinguishable from a judgement.
	 * There is now no arrangement of arguments that builds an unjudged work — the type system
	 * refuses it, which is what the note asked for and what validation could never have given,
	 * because zero is a legal quality.
	 */
	@Test
	void aWorkCannotBeBuiltWithoutAJudgement() {
		assertThrows(NullPointerException.class,
			() -> new WrittenContent(WORK, Optional.empty(), Optional.of(AUTHOR), MANUSCRIPT,
					List.of(), SITE, 1043, null));

		Set<String> components = Arrays.stream(WrittenContent.class.getRecordComponents())
				.map(RecordComponent::getName)
				.collect(java.util.stream.Collectors.toCollection(HashSet::new));

		assertTrue(components.contains("judgement"),
			"the judgement stopped being a component, so an unjudged work is buildable again");
		assertTrue(components.stream().noneMatch(name -> name.equals("quality") || name.equals("pages")),
			"quality and pages are components again, which is the door this closed: " + components);
	}

	/**
	 * <b>Quality alone, flat in the entry's own map.</b> The judgement is not a nested object on
	 * disk and never was, and length is not on it at all: a work is as long as it narrates (§2.3).
	 */
	@Test
	void theJudgementEncodesAsQualityAloneAndDoesNotNest() {
		WrittenContent work = new WrittenContent(WORK, Optional.empty(), Optional.of(AUTHOR),
				MANUSCRIPT, List.of(), SITE, 1043, new Judgement(37));

		Tag written = WrittenContent.CODEC.encodeStart(NbtOps.INSTANCE, work).getOrThrow();
		CompoundTag compound = (CompoundTag) written;

		assertEquals(Optional.of(37), compound.getInt("quality"));
		assertEquals(Optional.empty(), compound.getInt("pages"),
			"a page count was written back onto the record, which is the number Pages replaced");
		assertNotNull(compound.get("composed_year"));
		assertTrue(compound.get("judgement") == null,
			"the judgement nested itself, which is a save format change nothing asked for");

		assertEquals(work, WrittenContent.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow());
	}

	/**
	 * An entry written while length was stored still loads, and comes back with the page count
	 * dropped. Kept forever: a save from such a build is on the other side of a real migration.
	 */
	@Test
	void anEntryFromBeforeTheLengthWasNarratedLoadsWithoutIt() {
		CompoundTag old = (CompoundTag) WrittenContent.CODEC.encodeStart(NbtOps.INSTANCE,
				new WrittenContent(WORK, Optional.empty(), Optional.of(AUTHOR), MANUSCRIPT,
						List.of(), SITE, 1043, new Judgement(37))).getOrThrow();

		old.putInt("pages", 12);

		WrittenContent read = WrittenContent.LEGACY_CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();

		assertEquals(37, read.quality());
		assertEquals(new Judgement(37), read.judgement());
		assertTrue(WrittenContent.CODEC.parse(NbtOps.INSTANCE, old).result().isPresent(),
			"the current reader refused an old entry over a field it no longer reads");
	}

	@Test
	void aQualityOffTheScaleIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> new Judgement(-1));
		assertThrows(IllegalArgumentException.class,
			() -> new Judgement(Judgement.MAX_QUALITY + 1));
	}

	/**
	 * <b>Quality is a roll, so one author's works spread.</b> This is the property that made the
	 * personality derivation wrong to ship: facets are fixed per figure, so deriving from them would
	 * give an author three near-identical numbers and make the title-page signal §2.6 asks a player
	 * to weigh a fact about the writer rather than about the book.
	 */
	@Test
	void oneAuthorsThreeWorksDoNotAllComeOutTheSame() {
		Judge judge = Judge.rolled();
		RandomSource random = RandomSource.create(0xB00C_1234L);

		Set<Integer> qualities = new HashSet<>();

		for (int practice = 0; practice < 3; practice++) {
			qualities.add(judge.judge(practice, 1043, random).quality());
		}

		assertTrue(qualities.size() > 1,
			"an author's works all came out at one quality, which is a label on the person: "
					+ qualities);
	}

	/**
	 * <b>Practice is worth something, and is not worth everything.</b> A practised hand is usually
	 * better and can still have a bad year, which is what a shift buys over a floor — a floor would
	 * make a third work incapable of being poor, a stronger claim than the simulation supports.
	 */
	@Test
	void practiceRaisesTheAverageWithoutGuaranteeingAnything() {
		Judge judge = Judge.rolled();

		assertTrue(mean(judge, 2) > mean(judge, 0),
			"writing two books first made no difference to how the third came out");

		assertTrue(worst(judge, 2) < Judgement.MAX_QUALITY / 2,
			"a practised author could not write anything poor, which a shift must not guarantee");
	}

	private static double mean(Judge judge, int practice) {
		RandomSource random = RandomSource.create(99L);
		long total = 0;

		for (int i = 0; i < 2_000; i++) {
			total += judge.judge(practice, 1043, random).quality();
		}

		return total / 2_000.0;
	}

	private static int worst(Judge judge, int practice) {
		RandomSource random = RandomSource.create(7L);
		int worst = Judgement.MAX_QUALITY;

		for (int i = 0; i < 2_000; i++) {
			worst = Math.min(worst, judge.judge(practice, 1043, random).quality());
		}

		return worst;
	}
}
