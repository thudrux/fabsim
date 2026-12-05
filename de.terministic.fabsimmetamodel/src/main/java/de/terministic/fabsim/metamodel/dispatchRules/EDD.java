package de.terministic.fabsim.metamodel.dispatchrules;

import java.util.ArrayList;
import java.util.Comparator;

import de.terministic.fabsim.metamodel.AbstractFlowItem;
import de.terministic.fabsim.metamodel.externaldispatch.snapshots.SnapshotCalculations;

/** Selects the candidate with the earliest due date. */
public final class EDD extends FIFO {

	public EDD() {
		super("EDD");
	}

	@Override
	public AbstractFlowItem getBestItem(final ArrayList<AbstractFlowItem> items) {
		return getBestItem(items, null, null);
	}

	@Override
	protected Comparator<AbstractFlowItem> candidateOrder(final long time) {
		return Comparator.comparingLong((AbstractFlowItem item) ->
				SnapshotCalculations.calculateLateness(item, time)).reversed();
	}
}
