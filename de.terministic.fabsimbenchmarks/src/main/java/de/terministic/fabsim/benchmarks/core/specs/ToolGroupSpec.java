package de.terministic.fabsim.benchmarks.core.specs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import de.terministic.fabsim.metamodel.components.equipment.AbstractHomogeneousResourceGroup.ProcessingType;

public final class ToolGroupSpec {
	private final String name;
	private final int numberOfTools;
	private final ProcessingType processingType;
	private final long loadTime;
	private final long unloadTime;
	private final List<MaintenanceSpec> maintenanceRules;
	private final BreakdownSpec breakdown;

	public ToolGroupSpec(final String name, final int numberOfTools, final ProcessingType processingType,
			final long loadTime, final long unloadTime, final MaintenanceSpec maintenance) {
		this(name, numberOfTools, processingType, loadTime, unloadTime, maintenance, null);
	}

	public ToolGroupSpec(final String name, final int numberOfTools, final ProcessingType processingType,
			final long loadTime, final long unloadTime, final MaintenanceSpec maintenance,
			final BreakdownSpec breakdown) {
		this(name, numberOfTools, processingType, loadTime, unloadTime, breakdown,
				maintenance == null ? Collections.emptyList() : Collections.singletonList(maintenance));
	}

	private ToolGroupSpec(final String name, final int numberOfTools, final ProcessingType processingType,
			final long loadTime, final long unloadTime, final BreakdownSpec breakdown,
			final List<MaintenanceSpec> maintenanceRules) {
		if (name == null || name.trim().isEmpty()) {
			throw new IllegalArgumentException("name must not be blank");
		}
		if (numberOfTools <= 0) {
			throw new IllegalArgumentException("numberOfTools must be greater than 0");
		}
		if (processingType == null) {
			throw new IllegalArgumentException("processingType must not be null");
		}
		if (loadTime < 0L) {
			throw new IllegalArgumentException("loadTime must not be negative");
		}
		if (unloadTime < 0L) {
			throw new IllegalArgumentException("unloadTime must not be negative");
		}
		this.name = name;
		this.numberOfTools = numberOfTools;
		this.processingType = processingType;
		this.loadTime = loadTime;
		this.unloadTime = unloadTime;
		final List<MaintenanceSpec> rules = new ArrayList<>(maintenanceRules);
		if (rules.contains(null)) {
			throw new IllegalArgumentException("maintenanceRules must not contain null rules");
		}
		this.maintenanceRules = Collections.unmodifiableList(rules);
		this.breakdown = breakdown;
	}

	public ToolGroupSpec withMaintenanceRules(final List<MaintenanceSpec> rules) {
		if (rules == null) {
			throw new IllegalArgumentException("maintenanceRules must not be null");
		}
		return new ToolGroupSpec(this.name, this.numberOfTools, this.processingType, this.loadTime, this.unloadTime,
				this.breakdown, rules);
	}

	public String getName() {
		return this.name;
	}

	public int getNumberOfTools() {
		return this.numberOfTools;
	}

	public ProcessingType getProcessingType() {
		return this.processingType;
	}

	public long getLoadTime() {
		return this.loadTime;
	}

	public long getUnloadTime() {
		return this.unloadTime;
	}

	/** Returns the first rule for callers using the single-rule API. */
	public MaintenanceSpec getMaintenance() {
		return this.maintenanceRules.isEmpty() ? null : this.maintenanceRules.get(0);
	}

	public List<MaintenanceSpec> getMaintenanceRules() {
		return this.maintenanceRules;
	}

	public BreakdownSpec getBreakdown() {
		return this.breakdown;
	}
}
