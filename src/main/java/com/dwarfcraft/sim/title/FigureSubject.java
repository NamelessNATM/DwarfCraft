package com.dwarfcraft.sim.title;

import com.dwarfcraft.sim.figure.FigureView;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.Objects;

/**
 * A person as a title subject: their name (§2.2).
 *
 * <p>The shortest of the three, and the one that shows the interface is the right size — a figure
 * has no noun table, no roll and nothing to discard, so its whole implementation is the one method.
 *
 * <p>Takes a {@link FigureView} rather than a {@code Figure} on purpose (§S2.3). A book from year
 * 200 read in year 400 names an author whose record was long ago stripped to a stub, and a stub
 * carries a name — that is what it is for. Titling has no failure path here and needs none.
 */
public record FigureSubject(FigureView figure) implements TitleSubject {
	public FigureSubject {
		Objects.requireNonNull(figure, "figure");
	}

	@Override
	public Binding titleSubject(Identifier form, RandomSource random) {
		return new Binding.OfName(figure.name());
	}
}
