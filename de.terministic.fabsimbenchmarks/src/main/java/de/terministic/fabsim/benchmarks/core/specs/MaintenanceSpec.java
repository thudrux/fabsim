package de.terministic.fabsim.benchmarks.core.specs;

import de.terministic.fabsim.core.duration.IValue;

public final class MaintenanceSpec {
	private final String name;
	private final IValue intervalDistribution;
	private final int waferInterval;
	private final IValue durationDistribution;
	private final long firstOccurrenceHorizon;

	public MaintenanceSpec(final IValue intervalDistribution, final IValue durationDistribution) {
		this(null, requireInterval(intervalDistribution), 0, durationDistribution, 0L);
	}

	/** A calendar rule with first occurrences evenly spaced through the given time horizon in milliseconds. */
	public static MaintenanceSpec calendarTime(final String name, final IValue intervalDistribution,
			final IValue durationDistribution, final long firstOccurrenceHorizon) {
		return new MaintenanceSpec(name, requireInterval(intervalDistribution), 0, durationDistribution,
				firstOccurrenceHorizon);
	}

	public static MaintenanceSpec waferCount(final int waferInterval, final IValue durationDistribution) {
		return waferCount(null, waferInterval, durationDistribution, 0);
	}

	/** A wafer-count rule with first thresholds evenly spaced through the given wafer horizon. */
	public static MaintenanceSpec waferCount(final String name, final int waferInterval,
			final IValue durationDistribution, final int firstWaferHorizon) {
		if (waferInterval <= 0) {
			throw new IllegalArgumentException("waferInterval must be positive");
		}
		return new MaintenanceSpec(name, null, waferInterval, durationDistribution, firstWaferHorizon);
	}

	private MaintenanceSpec(final String name, final IValue intervalDistribution, final int waferInterval,
			final IValue durationDistribution, final long firstOccurrenceHorizon) {
		if (name != null && name.trim().isEmpty()) {
			throw new IllegalArgumentException("maintenance name must not be blank");
		}
		if (durationDistribution == null) {
			throw new IllegalArgumentException("durationDistribution must not be null");
		}
		if (firstOccurrenceHorizon < 0L) {
			throw new IllegalArgumentException("firstOccurrenceHorizon must not be negative");
		}
		this.name = name;
		this.intervalDistribution = intervalDistribution;
		this.waferInterval = waferInterval;
		this.durationDistribution = durationDistribution;
		this.firstOccurrenceHorizon = firstOccurrenceHorizon;
	}

	private static IValue requireInterval(final IValue intervalDistribution) {
		if (intervalDistribution == null) {
			throw new IllegalArgumentException("intervalDistribution must not be null");
		}
		return intervalDistribution;
	}

	public String getName() {
		return this.name;
	}

	public boolean isWaferCountBased() {
		return this.waferInterval > 0;
	}

	public IValue getIntervalDistribution() {
		return this.intervalDistribution;
	}

	public int getWaferInterval() {
		return this.waferInterval;
	}

	public IValue getDurationDistribution() {
		return this.durationDistribution;
	}

	/** Time in milliseconds or wafers according to the rule type. Zero uses the regular interval. */
	public long getFirstOccurrenceHorizon() {
		return this.firstOccurrenceHorizon;
	}
}
