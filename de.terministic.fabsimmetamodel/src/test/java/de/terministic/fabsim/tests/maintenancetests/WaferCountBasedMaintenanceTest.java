package de.terministic.fabsim.tests.maintenancetests;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import de.terministic.fabsim.core.ISimEvent;
import de.terministic.fabsim.core.SimEventListener;
import de.terministic.fabsim.metamodel.FabModel;
import de.terministic.fabsim.metamodel.FabSimulationEngine;
import de.terministic.fabsim.metamodel.SimComponentFactory;
import de.terministic.fabsim.metamodel.components.LotSource;
import de.terministic.fabsim.metamodel.components.ProcessStep.ProcessType;
import de.terministic.fabsim.metamodel.components.Product;
import de.terministic.fabsim.metamodel.components.Recipe;
import de.terministic.fabsim.metamodel.components.equipment.AbstractHomogeneousResourceGroup.ProcessingType;
import de.terministic.fabsim.metamodel.components.equipment.BatchDetails;
import de.terministic.fabsim.metamodel.components.equipment.MaintenanceFinishedEvent;
import de.terministic.fabsim.metamodel.components.equipment.ToolGroup;
import de.terministic.fabsim.metamodel.components.equipment.maintenance.WaferCountBasedMaintenance;

class WaferCountBasedMaintenanceTest {
	private final FabModel model = new FabModel(123L);
	private final SimComponentFactory factory = this.model.getSimComponentFactory();

	@Test
	void countsWholeBatchesAndCompletesAllQueuedMaintenanceRules() {
		final ToolGroup group = (ToolGroup) this.factory.createToolGroup("Batch tools", 1, ProcessingType.BATCH);
		final BatchDetails batch = this.factory.createBatchDetailsAndAddToToolGroup("Batch", 50, 50, group);
		for (final String rule : Arrays.asList("A", "B", "C")) {
			addMaintenance(rule, group);
		}
		createSource(group, ProcessType.BATCH, batch);

		assertEquals(Arrays.asList("A:7", "B:10", "C:13", "A:27", "B:30", "C:33"), runThrough(35L));
	}

	@Test
	void usesPerToolFirstThresholdsThenResetsToTheRecurringInterval() {
		final ToolGroup group = (ToolGroup) this.factory.createToolGroup("Lot tools", 2, ProcessingType.LOT);
		final WaferCountBasedMaintenance rule = addMaintenance("Wafers", group);
		rule.setFirstWaferThreshold(group.getToolByIndex(0), 25);
		createSource(group, ProcessType.LOT, null);

		assertEquals(Arrays.asList("Wafers:7", "Wafers:27", "Wafers:47"), runThrough(50L));
	}

	private WaferCountBasedMaintenance addMaintenance(final String name, final ToolGroup group) {
		return this.factory.createWaferCountBasedMaintenanceAndAddToToolGroup(name,
				this.model.getValueObjectFactory().createConstantValueObject(3L), 50, group);
	}

	private void createSource(final ToolGroup group, final ProcessType type, final BatchDetails batch) {
		final Recipe recipe = this.factory.createRecipe("Recipe");
		this.factory.createProcessStepAndAddToRecipe("Process", group, 4L, batch, type, recipe);
		this.factory.createProcessStepAndAddToRecipe("Finish", this.factory.createSink(), 0L, ProcessType.LOT, recipe);
		final Product product = this.factory.createProduct("Product", recipe);
		final LotSource source = (LotSource) this.factory.createSource("Source", product, 20L);
		source.setLotSize(25);
		source.setReleaseSize(2);
		source.setCreateFirstAtTimeZero(true);
	}

	private List<String> runThrough(final long time) {
		final List<String> finishes = new ArrayList<>();
		final FabSimulationEngine engine = new FabSimulationEngine();
		engine.init(this.model);
		engine.addListener(new SimEventListener() {
			@Override
			public void processEvent(final ISimEvent event) {
				if (event instanceof MaintenanceFinishedEvent) {
					final MaintenanceFinishedEvent finished = (MaintenanceFinishedEvent) event;
					finishes.add(finished.getMaintenance().getName() + ":" + event.getEventTime());
				}
			}
		});
		engine.runSimulation(time);
		return finishes;
	}
}
