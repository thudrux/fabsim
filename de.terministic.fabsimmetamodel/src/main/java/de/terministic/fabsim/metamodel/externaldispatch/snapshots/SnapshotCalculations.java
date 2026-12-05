package de.terministic.fabsim.metamodel.externaldispatch.snapshots;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import de.terministic.fabsim.metamodel.AbstractFlowItem;
import de.terministic.fabsim.metamodel.components.Batch;
import de.terministic.fabsim.metamodel.components.Lot;
import de.terministic.fabsim.metamodel.components.ProcessStep;
import de.terministic.fabsim.metamodel.components.Recipe;
import de.terministic.fabsim.metamodel.components.equipment.AbstractTool;
import de.terministic.fabsim.metamodel.components.equipment.SetupState;
import de.terministic.fabsim.metamodel.components.equipment.ToolGroup;

public final class SnapshotCalculations {

	private SnapshotCalculations() {
	}

	static long calculateExpectedProcessingTime(final AbstractFlowItem item) {
		if (item == null || item.getRecipe() == null) {
			return 0L;
		}
		final int currentStepNumber = item.getCurrentStepNumber();
		if (currentStepNumber < 0 || currentStepNumber >= item.getRecipe().size()) {
			return 0L;
		}
		return Math.max(0L, item.getRecipe().get(currentStepNumber).getAvgDuration());
	}

	public static long calculateRemainingProcessingTime(final AbstractFlowItem item) {
		if (item == null) {
			return 0L;
		}
		if (item instanceof Batch) {
			final Batch batch = (Batch) item;
			return Math.round(batch.getItems().stream()
					.mapToDouble(SnapshotCalculations::calculateRemainingProcessingTime)
					.average().orElse(0.0d));
		}
		final Recipe recipe = item.getRecipe();
		final int currentStepNumber = item.getCurrentStepNumber();
		if (recipe == null || currentStepNumber < 0) {
			return 0L;
		}
		long remainingProcessingTime = 0L;
		for (int i = currentStepNumber; i < recipe.size(); i++) {
			remainingProcessingTime += Math.max(0L, recipe.get(i).getAvgDuration());
		}
		return remainingProcessingTime;
	}

	static long calculateRemainingCycleTime(final AbstractFlowItem item) {
		if (item == null || item.getRecipe() == null) {
			return 0L;
		}
		if (item instanceof Batch) {
			final Batch batch = (Batch) item;
			if (batch.getItems().isEmpty()) {
				return 0L;
			}
			long totalRemainingCycleTime = 0L;
			for (final AbstractFlowItem child : batch.getItems()) {
				totalRemainingCycleTime += calculateRemainingCycleTime(child);
			}
			return Math.round(totalRemainingCycleTime / (double) batch.getItems().size());
		}
		final int currentStepNumber = item.getCurrentStepNumber();
		if (currentStepNumber < 0 || currentStepNumber >= item.getRecipe().size()) {
			return 0L;
		}
		long remainingProcessTime = 0L;
		for (int i = currentStepNumber; i < item.getRecipe().size(); i++) {
			remainingProcessTime += calculateNominalStepDuration(item.getRecipe().get(i));
		}
		return calculateLeadTimeAdjustedRemainingCycleTime(item, remainingProcessTime);
	}

	static long calculateRemainingCycleTime(final AbstractFlowItem item, final long processingTimeLeft) {
		if (item == null || item.getRecipe() == null) {
			return Math.max(0L, processingTimeLeft);
		}
		if (item instanceof Batch) {
			final Batch batch = (Batch) item;
			if (batch.getItems().isEmpty()) {
				return Math.max(0L, processingTimeLeft);
			}
			long totalRemainingCycleTime = 0L;
			for (final AbstractFlowItem child : batch.getItems()) {
				totalRemainingCycleTime += calculateRemainingCycleTime(child, processingTimeLeft);
			}
			return Math.round(totalRemainingCycleTime / (double) batch.getItems().size());
		}
		final int currentStepNumber = item.getCurrentStepNumber();
		if (currentStepNumber < 0 || currentStepNumber >= item.getRecipe().size()) {
			return Math.max(0L, processingTimeLeft);
		}
		long futureProcessTime = 0L;
		for (int i = currentStepNumber + 1; i < item.getRecipe().size(); i++) {
			futureProcessTime += calculateNominalStepDuration(item.getRecipe().get(i));
		}
		return calculateLeadTimeAdjustedRemainingCycleTime(item, processingTimeLeft + futureProcessTime);
	}

	static long calculateWaferLevelProjectedTardiness(final AbstractFlowItem item, final long currentTime) {
		if (item == null) {
			return 0L;
		}
		if (item instanceof Batch) {
			final Batch batch = (Batch) item;
			if (batch.getItems().isEmpty()) {
				return 0L;
			}
			long total = 0L;
			for (final AbstractFlowItem lot : batch.getItems()) {
				total += calculateWaferLevelProjectedTardiness(lot, currentTime);
			}
			return total;
		}
		return item.getSize() * Math.max(0L, calculateLateness(item, currentTime)
				+ calculateRemainingCycleTime(item));
	}

	static long calculateWaferLevelWorkInProgress(final AbstractFlowItem item) {
		if (item == null) {
			return 0L;
		}
		if (item instanceof Batch) {
			final Batch batch = (Batch) item;
			if (batch.getItems().isEmpty()) {
				return 0L;
			}
			long total = 0L;
			for (final AbstractFlowItem lot : batch.getItems()) {
				total += calculateWaferLevelWorkInProgress(lot);
			}
			return total;
		}
		return Math.max(0L, item.getSize());
	}

	static long calculateExpectedSetupTime(final AbstractTool tool, final AbstractFlowItem item) {
		if (tool == null || item == null || item.getRecipe() == null) {
			return 0L;
		}
		final int currentStepNumber = item.getCurrentStepNumber();
		if (currentStepNumber < 0 || currentStepNumber >= item.getRecipe().size()) {
			return 0L;
		}
		final SetupState desiredState = item.getRecipe().get(currentStepNumber).getSetupDetails();
		if (desiredState == null) {
			return 0L;
		}
		final SetupState currentState = tool.getCurrentSetupState();
		if (currentState == null || currentState.equals(desiredState)) {
			return 0L;
		}
		final Map<SetupState, Long> transitions = tool.getSetupTransitions().get(currentState);
		if (transitions == null) {
			return 0L;
		}
		final Long transitionTime = transitions.get(desiredState);
		return transitionTime == null ? 0L : Math.max(0L, transitionTime);
	}

	static long calculateExpectedSetupTime(final ToolGroup toolGroup, final AbstractFlowItem item) {
		if (toolGroup == null) {
			return 0L;
		}
		final List<AbstractTool> candidateTools = new ArrayList<>();
		if (toolGroup.getStandbyTools() != null && !toolGroup.getStandbyTools().isEmpty()) {
			candidateTools.addAll(toolGroup.getStandbyTools());
		} else {
			candidateTools.addAll(toolGroup.getTools().values());
		}
		long bestSetupTime = Long.MAX_VALUE;
		for (final AbstractTool tool : candidateTools) {
			bestSetupTime = Math.min(bestSetupTime, calculateExpectedSetupTime(tool, item));
		}
		return bestSetupTime == Long.MAX_VALUE ? 0L : bestSetupTime;
	}

	static String calculateRecipe(final AbstractFlowItem item) {
		if (item == null || item.getRecipe() == null || item.getRecipe().getName() == null) {
			return "";
		}
		return item.getRecipe().getName();
	}

	public static long calculateTimeSinceArrival(final AbstractFlowItem item, final long currentTime) {
		if (item == null) {
			return 0L;
		}
		if (item instanceof Batch) {
			final Batch batch = (Batch) item;
			if (batch.getItems().isEmpty()) {
				return calculateSingleItemTimeSinceArrival(item, currentTime);
			}
			long totalTimeSinceArrival = 0L;
			for (final AbstractFlowItem lot : batch.getItems()) {
				totalTimeSinceArrival += calculateSingleItemTimeSinceArrival(lot, currentTime);
			}
			return Math.round(totalTimeSinceArrival / (double) batch.getItems().size());
		}
		return calculateSingleItemTimeSinceArrival(item, currentTime);
	}

	private static long calculateSingleItemTimeSinceArrival(final AbstractFlowItem item, final long currentTime) {
		if (item == null) {
			return 0L;
		}
		return Math.max(0L, currentTime - item.getTimeStamps(item.getCurrentStepNumber()).getArrivalTime());
	}

	static int calculatePriority(final AbstractFlowItem item) {
		if (item instanceof Lot) {
			return ((Lot) item).getPrio();
		}
		if (item instanceof Batch) {
			final Batch batch = (Batch) item;
			if (batch.getItems().isEmpty()) {
				return Integer.MAX_VALUE;
			}
			long totalPriority = 0L;
			for (final AbstractFlowItem child : batch.getItems()) {
				totalPriority += calculatePriority(child);
			}
			return Math.toIntExact(Math.round(totalPriority / (double) batch.getItems().size()));
		}
		return Integer.MAX_VALUE;
	}

	public static long calculateLateness(final AbstractFlowItem item, final long currentTime) {
		if (item instanceof Lot) {
			return currentTime - ((Lot) item).getDueDate();
		}
		if (item instanceof Batch) {
			final Batch batch = (Batch) item;
			if (batch.getItems().isEmpty()) {
				return 0L;
			}
			long totalLateness = 0L;
			for (final AbstractFlowItem child : batch.getItems()) {
				totalLateness += calculateLateness(child, currentTime);
			}
			return Math.round(totalLateness / (double) batch.getItems().size());
		}
		return 0L;
	}

	private static long calculateNominalStepDuration(final ProcessStep step) {
		return Math.max(0L, step.getLoadTime()) + Math.max(0L, step.getAvgDuration())
				+ Math.max(0L, step.getUnloadTime());
	}

	private static long calculateLeadTimeAdjustedRemainingCycleTime(final AbstractFlowItem item,
			final long remainingProcessTime) {
		final long boundedRemainingProcessTime = Math.max(0L, remainingProcessTime);
		final double leadTimeRatio = calculateLeadTimeRatio(item);
		return Math.round(boundedRemainingProcessTime * leadTimeRatio);
	}

	private static double calculateLeadTimeRatio(final AbstractFlowItem item) {
		final long totalProcessTime = calculateTotalNominalProcessTime(item);
		if (totalProcessTime <= 0L || !(item instanceof Lot)) {
			return 1.0d;
		}
		final Lot lot = (Lot) item;
		final long dueDate = lot.getDueDate();
		if (dueDate == Long.MAX_VALUE) {
			return 1.0d;
		}
		final long dueDateLeadTime = Math.max(0L, dueDate - lot.getCreationTime());
		if (dueDateLeadTime <= 0L) {
			return 1.0d;
		}
		return dueDateLeadTime / (double) totalProcessTime;
	}

	private static long calculateTotalNominalProcessTime(final AbstractFlowItem item) {
		if (item == null || item.getRecipe() == null) {
			return 0L;
		}
		long totalProcessTime = 0L;
		for (int i = 0; i < item.getRecipe().size(); i++) {
			totalProcessTime += calculateNominalStepDuration(item.getRecipe().get(i));
		}
		return totalProcessTime;
	}
}
