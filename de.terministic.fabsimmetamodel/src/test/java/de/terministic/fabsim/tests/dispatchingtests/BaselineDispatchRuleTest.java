package de.terministic.fabsim.tests.dispatchingtests;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import de.terministic.fabsim.metamodel.AbstractFlowItem;
import de.terministic.fabsim.metamodel.FabModel;
import de.terministic.fabsim.metamodel.FabSimulationEngine;
import de.terministic.fabsim.metamodel.SimComponentFactory;
import de.terministic.fabsim.metamodel.components.Batch;
import de.terministic.fabsim.metamodel.components.Lot;
import de.terministic.fabsim.metamodel.components.ProcessStep.ProcessType;
import de.terministic.fabsim.metamodel.components.Recipe;
import de.terministic.fabsim.metamodel.dispatchrules.CR;
import de.terministic.fabsim.metamodel.dispatchrules.EDD;
import de.terministic.fabsim.metamodel.dispatchrules.FIFO;
import de.terministic.fabsim.metamodel.dispatchrules.SRPT;

class BaselineDispatchRuleTest {

	private final FabModel model = new FabModel();

	@Test
	void fifoUsesMeanQueueAgeForBatches() {
		this.model.setSimulationEngine(new FabSimulationEngine() {
			@Override
			public long getTime() {
				return 100L;
			}
		});
		final Lot oldest = lot(10L, 200L, 0L);
		final Batch batch = new Batch(this.model, oldest.getRecipe());
		batch.addItem(oldest);
		batch.addItem(lot(10L, 200L, 80L));
		final Lot firstAtThirty = lot(10L, 200L, 30L);
		final Lot secondAtThirty = lot(10L, 200L, 30L);

		assertSame(firstAtThirty, new FIFO().getBestItem(items(batch, firstAtThirty, secondAtThirty), null, null));
	}

	@Test
	void eddAndSrptSelectByTheirOwnScoreAndKeepTheFirstTie() {
		final Lot shorter = lot(10L, 200L, 0L);
		final Lot sooner = lot(15L, 100L, 0L);
		final Lot tied = lot(10L, 100L, 0L);

		assertSame(sooner, new EDD().getBestItem(items(shorter, sooner, tied)));
		assertSame(shorter, new SRPT().getBestItem(items(sooner, shorter, tied)));
	}

	@Test
	void criticalRatioUsesOneMillisecondForZeroAndKeepsTheFirstTie() {
		final Lot lessUrgent = lot(10L, -10L, 0L);
		final Lot zeroRemaining = lot(0L, -5L, 0L);
		final Lot tied = lot(3L, -15L, 0L);

		assertSame(zeroRemaining, new CR().getBestItem(items(lessUrgent, zeroRemaining, tied)));
	}

	@Test
	void criticalRatioDistinguishesFractionsThatRoundToTheSameDouble() {
		final long duration = 4_000_000_000_000_000_000L;
		final Lot first = lot(duration, duration, 0L);
		final Lot second = lot(duration, duration - 1L, 0L);

		assertSame(second, new CR().getBestItem(items(first, second)));
	}

	private Lot lot(final long duration, final long dueDate, final long arrivalTime) {
		final SimComponentFactory factory = this.model.getSimComponentFactory();
		final Recipe recipe = factory.createRecipe("Recipe");
		factory.createProcessStepAndAddToRecipe("Step", factory.createSink(), duration, ProcessType.LOT, recipe);
		final Lot lot = new Lot(this.model, factory.createProduct("Product", recipe), 1, 1, dueDate);
		lot.getCurrentTimeStemp().setArrivalTime(arrivalTime);
		return lot;
	}

	private static ArrayList<AbstractFlowItem> items(final AbstractFlowItem... items) {
		return new ArrayList<>(Arrays.asList(items));
	}
}
