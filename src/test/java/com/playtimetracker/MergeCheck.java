package com.playtimetracker;

import java.lang.reflect.Field;
import java.util.ArrayList;

/**
 * Exercises the name-change merge arithmetic without a client. Test-only.
 *
 * <p>The thing being guarded is quiet corruption: a merge that double-counts, or that treats the
 * account hash as a duration, inflates someone's history with no error anywhere.
 */
public class MergeCheck
{
	private static int failures = 0;

	public static void main(String[] args) throws Exception
	{
		final PlayTimePlugin plugin = new PlayTimePlugin();
		final Field cfg = PlayTimePlugin.class.getDeclaredField("config");
		cfg.setAccessible(true);
		cfg.set(plugin, new PlayTimeConfig()
		{
		});

		// The character we are on: two days.
		plugin.records.put("01.12.26", new PlayTimeRecord("01.12.26", 1000));
		plugin.records.put("02.12.26", new PlayTimeRecord("02.12.26", 2000));

		// The old name's file: one overlapping day, one new day, plus every special record and a
		// junk line. ACCOUNTHASH is deliberately a huge negative long, as a real one is.
		final ArrayList<PlayTimeRecord> old = new ArrayList<>();
		old.add(new PlayTimeRecord("02.12.26", 500));
		old.add(new PlayTimeRecord("30.11.26", 700));
		old.add(new PlayTimeRecord(PlayTimePlugin.ACCOUNT_HASH_KEY, -5755424120732197983L));
		old.add(new PlayTimeRecord(PlayTimePlugin.EXTERNAL_TIME_KEY, 123456789L));
		old.add(new PlayTimeRecord(PlayTimePlugin.PRE_INSTALL_KEY, 120000000L));
		old.add(new PlayTimeRecord(PlayTimePlugin.GAME_TOTAL_KEY, 999999999L));
		old.add(new PlayTimeRecord("not-a-date", 42));
		old.add(new PlayTimeRecord("03.12.26", -5));

		final long[] result = plugin.mergeDailyRecords(old);

		check("days merged", 2, result[0]);
		check("ticks added", 1200, result[1]);
		check("overlapping day summed", 2500, plugin.records.get("02.12.26").getTime());
		check("untouched day", 1000, plugin.records.get("01.12.26").getTime());
		check("new day carried", 700, plugin.records.get("30.11.26").getTime());
		check("account hash not merged", true, plugin.records.get(PlayTimePlugin.ACCOUNT_HASH_KEY) == null);
		check("baselines not merged", true, plugin.records.get(PlayTimePlugin.EXTERNAL_TIME_KEY) == null);
		check("junk key ignored", true, plugin.records.get("not-a-date") == null);
		check("negative day ignored", true, plugin.records.get("03.12.26") == null);

		// The whole point: the tracked total is the two files' dated time and nothing else.
		check("tracked total", 1000 + 2500 + 700, plugin.getTrackedTicks());

		// And the account hash must never reach a duration, however it is read back.
		plugin.records.put(PlayTimePlugin.ACCOUNT_HASH_KEY,
			new PlayTimeRecord(PlayTimePlugin.ACCOUNT_HASH_KEY, -5755424120732197983L));
		check("tracked total still clean with hash present", 4200, plugin.getTrackedTicks());

		System.out.println(failures == 0 ? "\nALL PASS" : "\n" + failures + " FAILURE(S)");
		if (failures > 0)
		{
			System.exit(1);
		}
	}

	private static void check(String what, Object expected, Object actual)
	{
		final boolean ok = String.valueOf(expected).equals(String.valueOf(actual));
		if (!ok)
		{
			failures++;
		}
		System.out.printf("  %-42s expected=%-10s actual=%-10s %s%n",
			what, expected, actual, ok ? "ok" : "<-- FAIL");
	}
}
