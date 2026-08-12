package com.dwarfcraft.command;

import com.dwarfcraft.sim.time.SimCalendar;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /dwarfcraft calendar} — what year the simulation thinks it is, and the conversion it got
 * there by.
 *
 * <p>Every date in every record is a year produced by {@link SimCalendar}, so an unexplained birth
 * year is nearly always a disagreement about the conversion rather than about the record. Printing
 * the constants beside the answer makes that one command instead of a debugging session.
 */
final class CalendarCommand {
	private CalendarCommand() {
	}

	static int run(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		ServerLevel level = source.getLevel();
		long gameTime = level.getGameTime();

		WorldAge age = WorldAgeStorage.age(source.getServer());
		int year = age.currentYear(gameTime);
		long day = SimCalendar.dayOf(gameTime);
		long dayOfYear = day % SimCalendar.DAYS_PER_YEAR;
		long month = dayOfYear / SimCalendar.DAYS_PER_MONTH;
		long dayOfMonth = dayOfYear % SimCalendar.DAYS_PER_MONTH;

		List<String> lines = new ArrayList<>();
		lines.add("Calendar — " + level.dimension().identifier());
		lines.add("  game time: " + gameTime + " ticks");
		lines.add("  year: " + year + " (year " + WorldAge.FIRST_YEAR + " is the start of history)");
		lines.add("  world age: " + age + "; play began in year " + age.preHistoryYears());
		lines.add("  day: " + day + " since creation, day " + (dayOfMonth + 1) + " of month "
				+ (month + 1));
		lines.add("  conversion: " + SimCalendar.TICKS_PER_DAY + " ticks/day, "
				+ SimCalendar.DAYS_PER_MONTH + " days/month, "
				+ SimCalendar.MONTHS_PER_YEAR + " months/year");
		lines.add("  therefore: " + SimCalendar.DAYS_PER_YEAR + " days/year, "
				+ SimCalendar.TICKS_PER_YEAR + " ticks/year");

		DwarfCraftCommand.send(source, lines);
		return Command.SINGLE_SUCCESS;
	}
}
