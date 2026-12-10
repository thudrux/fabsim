package de.terministic.fabsim.benchmarks.implementations;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import de.terministic.fabsim.benchmarks.core.BenchmarkFab;
import de.terministic.fabsim.benchmarks.core.BenchmarkFabSetupManager;
import de.terministic.fabsim.benchmarks.core.specs.FabSpec;
import de.terministic.fabsim.benchmarks.core.specs.ProductSpec;
import de.terministic.fabsim.benchmarks.core.specs.RouteSpec;
import de.terministic.fabsim.benchmarks.core.specs.RouteStepSpec;
import de.terministic.fabsim.benchmarks.core.specs.SetupTimeSpec;
import de.terministic.fabsim.benchmarks.core.specs.ToolGroupSpec;
import de.terministic.fabsim.benchmarks.implementations.SMT2020LVHMData.ProductData;
import de.terministic.fabsim.benchmarks.implementations.SMT2020LVHMData.Release;
import de.terministic.fabsim.benchmarks.implementations.SMT2020LVHMData.RouteStep;
import de.terministic.fabsim.core.duration.DurationFactory;
import de.terministic.fabsim.core.duration.IValue;
import de.terministic.fabsim.metamodel.FabModel;
import de.terministic.fabsim.metamodel.components.LotSource;
import de.terministic.fabsim.metamodel.components.ProcessStep;
import de.terministic.fabsim.metamodel.components.ProcessStep.ProcessType;
import de.terministic.fabsim.metamodel.components.Product;
import de.terministic.fabsim.metamodel.components.Recipe;
import de.terministic.fabsim.metamodel.components.ReworkDetails;
import de.terministic.fabsim.metamodel.components.ReworkGate;
import de.terministic.fabsim.metamodel.components.Sink;
import de.terministic.fabsim.metamodel.components.equipment.ToolGroup;
import de.terministic.fabsim.metamodel.dispatchrules.AbstractDispatchRule;
import de.terministic.fabsim.metamodel.externaldispatch.DispatchProvider;
import de.terministic.fabsim.metamodel.externaldispatch.LocalLogWriter;


public final class SMT2020LVHM extends BenchmarkFab {
	public SMT2020LVHM(final DispatchProvider provider) {
		super(provider);
	}

	public SMT2020LVHM(final AbstractDispatchRule dispatchRule, final LocalLogWriter logWriter) {
		super(dispatchRule, logWriter);
	}

	@Override
	protected String getBenchmarkName() {
		return "SMT2020LVHM";
	}

	@Override
	protected FabSpec createFabSpec(final FabModel model) {
		final DurationFactory durations = model.getValueObjectFactory();
		final List<ToolGroupSpec> groups = SMT2020LVHMData.toolGroups(durations);
		final List<ProductSpec> products = new ArrayList<>();
		for (final ProductData product : SMT2020LVHMData.getProducts()) {
			final Release release = product.releases.get(0);
			final List<RouteStepSpec> steps = new ArrayList<>(product.route.size());
			for (final RouteStep step : product.route) {
				steps.add(createStepSpec(durations, step));
			}
			products.add(new ProductSpec(product.name, release.priority,
					durations.createConstantValueObject(release.interval), release.dueDateLeadTime,
					new RouteSpec(steps)));
		}
		// Build maintenance distributions after the routes to preserve the seeded distribution order.
		final List<ToolGroupSpec> groupsWithMaintenance = new ArrayList<>(groups.size());
		for (final ToolGroupSpec group : groups) {
			groupsWithMaintenance.add(group.withMaintenanceRules(
					SMT2020LVHMData.maintenanceRules(durations, group.getName())));
		}
		return new FabSpec(STEP_SINK, LOT_SIZE, false, groupsWithMaintenance, products);
	}

	private static RouteStepSpec createStepSpec(final DurationFactory durations, final RouteStep step) {
		final List<SetupTimeSpec> transitions = new ArrayList<>();
		if (step.setupState != null) {
			transitions.addAll(SMT2020LVHMData.setupTransitions(step.setupState));
			if (step.setupMinutes > 0) {
				transitions.add(SetupTimeSpec.fromAnyCurrentState(step.setupMinutes * MINUTE));
			}
		}
		return new RouteStepSpec(step.tool, step.type,
				uniform(durations, step.meanMinutes, step.offsetMinutes, MINUTE),
				step.batchMinimum, step.batchMaximum, step.setupState, transitions);
	}

	@Override
	protected Recipe createRecipe(final FabModel model, final ProductSpec productSpec,
			final Map<String, ToolGroup> groups, final Map<String, ToolGroupSpec> groupSpecs,
			final BenchmarkFabSetupManager setupManager) {
		final Recipe recipe = super.createRecipe(model, productSpec, groups, groupSpecs, setupManager);
		final List<ProcessStep> steps = new ArrayList<>(recipe);
		final List<RouteStep> route = SMT2020LVHMData.getProduct(productSpec.getName()).route;
		final int[] stepEntries = new int[route.size()];
		int entry = 0;
		for (int i = 0; i < route.size(); i++) {
			final RouteStep step = route.get(i);
			stepEntries[i] = entry++;
			if (step.samplingPercent < 100) {
				entry++;
			}
			if (step.reworkStep > 0) {
				entry++;
			}
		}

		final ReworkGate sampling = createGate(model, recipe.getName() + "_Sampling");
		final ReworkGate rework = createGate(model, recipe.getName() + "_Rework");
		recipe.clear();
		for (int i = 0; i < route.size(); i++) {
			final RouteStep definition = route.get(i);
			final ProcessStep step = steps.get(i);
			final double skip = (100 - definition.samplingPercent) / 100;
			if (skip > 0) {
				// Skip both the process and its optional rework check for unsampled lots.
				final int next = i + 1 < route.size() ? stepEntries[i + 1] : entry;
				addGate(model, recipe, sampling, step.getName() + "_Sampling", skip, next);
			}
			recipe.add(step);
			if (definition.reworkStep > 0) {
				final int target = stepEntries[definition.reworkStep - 1];
				addGate(model, recipe, rework, step.getName() + "_Rework", definition.reworkPercent / 100, target);
			}
		}
		return recipe;
	}

	private static ReworkGate createGate(final FabModel model, final String name) {
		final ReworkGate gate = model.getSimComponentFactory().createReworkGate(name);
		final long seed = model.getValueObjectFactory().createUniformValueObject(0, Integer.MAX_VALUE).getValue();
		gate.setRandom(new Random(seed));
		return gate;
	}

	private static void addGate(final FabModel model, final Recipe recipe, final ReworkGate gate,
			final String name, final double probability, final int targetIndex) {
		final ProcessStep step = model.getSimComponentFactory().createProcessStepAndAddToRecipe(
				name, gate, 0L, ProcessType.LOT, recipe);
		step.addDetails(ReworkGate.getProcessDetailsKey(), new ReworkDetails(probability, targetIndex));
	}

	@Override
	protected LotSource createProductLine(final FabModel model, final ProductSpec spec, final Sink sink,
			final Map<String, ToolGroup> groups, final Map<String, ToolGroupSpec> groupSpecs,
			final BenchmarkFabSetupManager setupManager, final FabSpec fabSpec) {
		final LotSource first = super.createProductLine(model, spec, sink, groups, groupSpecs, setupManager, fabSpec);
		final List<Release> streams = SMT2020LVHMData.getProduct(spec.getName()).releases;
		final Product product = first.getProduct();
		first.setCreateFirstAtTimeZero(true);
		for (int i = 1; i < streams.size(); i++) {
			final Release release = streams.get(i);
			final LotSource source = (LotSource) model.getSimComponentFactory()
					.createSource(release.name, product, release.interval);
			source.setLotSize(fabSpec.getLotSize());
			source.setCreateFirstAtTimeZero(true);
			source.setDefaultPriority(release.priority);
			source.setDueDateLeadTime(release.dueDateLeadTime);
		}
		return first;
	}

	@Override
	protected String getSourceName(final ProductSpec spec) {
		return SMT2020LVHMData.getProduct(spec.getName()).releases.get(0).name;
	}

	static IValue uniform(final DurationFactory durations, final double mean, final double offset,
			final long unit) {
		final long min = Math.round((mean - offset) * unit);
		final long max = Math.round((mean + offset) * unit);
		return min == max ? durations.createConstantValueObject(min) : durations.createUniformValueObject(min, max);
	}
}
