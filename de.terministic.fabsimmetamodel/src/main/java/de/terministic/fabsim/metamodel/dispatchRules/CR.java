package de.terministic.fabsim.metamodel.dispatchrules;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;

import de.terministic.fabsim.metamodel.AbstractFlowItem;
import de.terministic.fabsim.metamodel.externaldispatch.snapshots.SnapshotCalculations;

/** Selects the candidate with the lowest critical ratio. */
public final class CR extends FIFO {

	public CR() {
		super("CR");
	}

	@Override
	public AbstractFlowItem getBestItem(final ArrayList<AbstractFlowItem> items) {
		return getBestItem(items, null, null);
	}

	@Override
	protected Comparator<AbstractFlowItem> candidateOrder(final long time) {
		return (first, second) -> compareCriticalRatios(first, second, time);
	}

	private static int compareCriticalRatios(final AbstractFlowItem first, final AbstractFlowItem second,
			final long time) {
		final long firstRemaining = Math.max(1L, SnapshotCalculations.calculateRemainingProcessingTime(first));
		final long secondRemaining = Math.max(1L, SnapshotCalculations.calculateRemainingProcessingTime(second));
		final BigInteger firstProduct = BigInteger.valueOf(SnapshotCalculations.calculateLateness(first, time))
				.multiply(BigInteger.valueOf(secondRemaining));
		final BigInteger secondProduct = BigInteger.valueOf(SnapshotCalculations.calculateLateness(second, time))
				.multiply(BigInteger.valueOf(firstRemaining));
		// Compare in reverse order because the critical ratio uses negative lateness.
		return secondProduct.compareTo(firstProduct);
	}
}
