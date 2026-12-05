package de.terministic.fabsim.metamodel.dispatchrules;

import java.util.ArrayList;
import java.util.Comparator;

import de.terministic.fabsim.metamodel.AbstractFlowItem;
import de.terministic.fabsim.metamodel.externaldispatch.snapshots.SnapshotCalculations;

/** Selects the candidate with the shortest expected remaining processing time. */
public final class SRPT extends FIFO {

	public SRPT() {
		super("SRPT");
	}

	@Override
	public AbstractFlowItem getBestItem(final ArrayList<AbstractFlowItem> items) {
		return getBestItem(items, null, null);
	}

	@Override
	protected Comparator<AbstractFlowItem> candidateOrder(final long time) {
		return Comparator.comparingLong(SnapshotCalculations::calculateRemainingProcessingTime);
	}
}
