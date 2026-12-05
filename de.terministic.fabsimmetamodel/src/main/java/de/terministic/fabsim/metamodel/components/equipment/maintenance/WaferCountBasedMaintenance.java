package de.terministic.fabsim.metamodel.components.equipment.maintenance;

import java.util.LinkedHashMap;
import java.util.Map;

import de.terministic.fabsim.core.ISimEvent;
import de.terministic.fabsim.core.SimEventListener;
import de.terministic.fabsim.core.duration.IValue;
import de.terministic.fabsim.metamodel.AbstractFlowItem;
import de.terministic.fabsim.metamodel.FabModel;
import de.terministic.fabsim.metamodel.components.InvalidDataException;
import de.terministic.fabsim.metamodel.components.equipment.AbstractResource;
import de.terministic.fabsim.metamodel.components.equipment.ProcessFinishedEvent;

/** Counts processed wafers in whole lots and batches and triggers PM at the processing boundary. */
public final class WaferCountBasedMaintenance extends AbstractMaintenance {
	private final int interval;
	private final Map<AbstractResource, Integer> remaining = new LinkedHashMap<>();

	public WaferCountBasedMaintenance(final FabModel model, final String name, final IValue duration,
			final int interval) {
		super(model, name, duration);
		if (interval <= 0) {
			throw new IllegalArgumentException("Wafer maintenance interval must be positive");
		}
		this.interval = interval;
	}

	@Override
	public void addTool(final AbstractResource tool) {
		this.remaining.putIfAbsent(tool, this.interval);
	}

	/** Sets the wafer threshold for the first maintenance of an attached tool before simulation. */
	public void setFirstWaferThreshold(final AbstractResource tool, final int threshold) {
		if (threshold <= 0) {
			throw new IllegalArgumentException("First wafer maintenance threshold must be positive");
		}
		if (this.remaining.replace(tool, threshold) == null) {
			throw new InvalidDataException("Resource " + tool.getName() + " is not covered by " + getName());
		}
	}

	@Override
	public void initialize() {
		if (this.remaining.isEmpty()) {
			return;
		}
		final SimEventListener listener = new SimEventListener() {
			@Override
			public void processEvent(final ISimEvent event) {
				if (event instanceof ProcessFinishedEvent) {
					countWafers((AbstractResource) event.getComponent(), (AbstractFlowItem) event.getFlowItem());
				}
			}
		};
		for (final AbstractResource tool : this.remaining.keySet()) {
			listener.addComponentFilter(tool);
		}
		getSimulationEngine().addListener(listener);
	}

	private void countWafers(final AbstractResource tool, final AbstractFlowItem item) {
		final int before = this.remaining.get(tool);
		if (before > 0) {
			final int after = before - item.getSize();
			this.remaining.put(tool, after);
			if (after <= 0) {
				getFabModel().getEventFactory().scheduleNewMaintenanceTriggeredEvent(0L, tool, this);
			}
		}
	}

	@Override
	public void maintenanceFinished(final AbstractResource tool) {
		this.remaining.put(tool, this.interval);
	}

	@Override
	protected long calculateNextOccuranceOnTool(final AbstractResource tool) {
		return Long.MAX_VALUE;
	}

	@Override
	public long getTimeOfFirstOccurance(final AbstractResource tool) {
		return Long.MAX_VALUE;
	}

	@Override
	public long getTimeOfNextOccurance(final AbstractResource tool) {
		return Long.MAX_VALUE;
	}

	@Override
	public long getTimeTillNextOccuranceOnTool(final AbstractResource tool) {
		return Long.MAX_VALUE;
	}

	@Override
	public long getNextOccuranceOnTool(final AbstractResource tool) {
		return Long.MAX_VALUE;
	}

	@Override
	public double getAvgCycleLength() {
		// Calendar-time capacity effects depend on the simulated wafer throughput.
		return 1.0;
	}

	@Override
	public double getAvgDownTimePerCycle() {
		return 0.0;
	}
}
