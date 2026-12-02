<h1 align="center">fabsim</h1>

<p align="center"><i>A Java-based simulator for semiconductor fabrication facilities.</i></p>

<p align="center">
  <a href="#repository-structure"><b>Repository Structure</b></a> ·
  <a href="#supported-benchmarks"><b>Supported Benchmarks</b></a> ·
  <a href="#installation-and-usage"><b>Installation & Usage</b></a> ·
  <a href="#dispatch-log-format"><b>Dispatch Logs</b></a> ·
  <a href="#development"><b>Development</b></a>
</p>

---

`fabsim` is a Java-based discrete-event simulator for modelling semiconductor fabrication facilities.
It is primarily intended to be embedded from Python so external dispatching logic, such as custom
heuristics, optimization routines, or machine learning agents, can drive dispatch decisions through 
[JPype](https://jpype.readthedocs.io/en/latest/). 
The project provides reusable simulation primitives for fab environments and includes
out-of-the-box benchmark implementations such as MiniFab. A Docker-based runner is also available as a
convenience path for baseline simulations and dispatch-log data generation with predefined local rules.

## Repository Structure

The repository is organized as a multi-module Maven project:

- [`de.terministic.fabsimcore`](de.terministic.fabsimcore/): core discrete-event simulation infrastructure,
  including events, event-list managers, simulation end conditions, duration distributions, and base
  simulation interfaces.
- [`de.terministic.fabsimmetamodel`](de.terministic.fabsimmetamodel/): fab-specific metamodel built on top
  of the core simulator, including components for lots, wafers, tools, routing, setup, batching,
  dispatching rules, statistics, and external dispatch integration.
- [`de.terministic.fabsimbenchmarks`](de.terministic.fabsimbenchmarks/): runnable benchmark implementations,
  the benchmark CLI entrypoint, and benchmark result aggregation.

## Supported Benchmarks

Benchmark implementations are located in
[`benchmarks/`](de.terministic.fabsimbenchmarks/src/main/java/de/terministic/fabsim/benchmarks/).

Currently supported:

- MiniFab: an implementation of the Intel five-machine, six-step benchmark introduced in
  James C. Spier and Karl G. Kempf,
  ["Simulation of emergent behavior in manufacturing systems"](https://ieeexplore.ieee.org/document/484347).
- SMT2020LVHM: an implementation of the low-volume, high-mix benchmark described by
  Denny Kopp, Michael Hassoun, Adar Kalir, and Lars Mönch in
  ["SMT2020—A Semiconductor Manufacturing Testbed"](https://ieeexplore.ieee.org/document/9115710).

## Installation and Usage

fabsim supports two common execution modes:

- [JPype](https://jpype.readthedocs.io/en/latest/) execution from Python, useful when dispatch decisions should come from an external Python policy,
  such as a reinforcement-learning agent or a custom heuristic.
- Docker execution with predefined local dispatch rules (`random`, `fifo`, `edd`, `srpt`, `cr`), useful as a convenience option
  for baseline simulations and dispatch-log data generation.

### Build the jar and run via JPype

This setup lets MiniFab delegate dispatch decisions to an external Python-based service through
[JPype](https://jpype.readthedocs.io/en/latest/). The Java simulation sends each dispatch request to Python,
and Python returns the selected candidate.

Use Maven from the repository root to build the shaded jar:

```bash
mvn clean package -Dmaven.test.skip=true
```

Copy the resulting single jar into your Python project, for example into a `libs/` folder inside that
project:

- `de.terministic.fabsimbenchmarks/target/fabsim-1.0.0.jar`

This jar bundles the project classes and runtime dependencies needed by JPype.

The Java side exposes a `DispatchProvider` interface that Python implements through JPype. Java passes a
`DispatchDecisionRequest` containing `fab_state` and `candidates`, and Python returns a
`DispatchDecisionResponse` with the selected flow item id. The request methods available inside
`selectDispatchCandidate` are described in [Dispatch Request API](#dispatch-request-api).

Example flow:

```python
from pathlib import Path

import jpype
from jpype import JImplements, JOverride

python_project_root = Path("/path/to/your/python/project")
jar_dir = python_project_root / "libs"
jpype.startJVM(
    jpype.getDefaultJVMPath(),
    "--enable-native-access=ALL-UNNAMED",
    classpath=[
        str(jar_dir / "fabsim-1.0.0.jar"),
    ],
)

DispatchProvider = jpype.JClass("de.terministic.fabsim.metamodel.externaldispatch.DispatchProvider")
MiniFab = jpype.JClass("de.terministic.fabsim.benchmarks.implementations.MiniFab")
DispatchDecisionResponse = jpype.JClass("de.terministic.fabsim.metamodel.externaldispatch.DispatchDecisionResponse")

@JImplements(DispatchProvider)
class Provider:
    @JOverride
    def selectDispatchCandidate(self, request):
        return DispatchDecisionResponse.of(request.getCandidates().get(0).getId())

provider = Provider()
mini_fab = MiniFab(provider)
simulation_time_hours = 168
warmup_time_hours = 24
seed = 123

result = mini_fab.run(
    simulation_time_hours,
    warmup_time_hours,
    seed,
)

completed_wafers_per_day = result.getCompletedWafersPerDay()
```

All result methods available on `result` are listed in [Run Result Methods](#run-result-methods).

### Build the container and run via Docker

Build the image from the repository root:

```bash
docker build -t fabsim .
```

Run fabsim in Docker when you want to use predefined dispatch rules and optionally write dispatch logs to
a mounted host path. This mode is intended as a convenience option for data generation and baseline runs;
use the JPype flow above when dispatch decisions should come from external Python logic.

The Docker launcher requires selecting a fab implementation with `--fab`.

```bash
docker run --rm \
  fabsim \
  --fab minifab \
  --simulation-time 168 \
  --warmup-time 24 \
  --seed 123 \
  --dispatch-rule fifo
```

To write the dispatch log to disk in the format described in
[Dispatch Log Format](#dispatch-log-format), mount a host directory and pass `--log-file`.

```bash
mkdir -p logs

docker run --rm \
  -v "$PWD/logs:/logs" \
  fabsim \
  --fab minifab \
  --simulation-time 168 \
  --warmup-time 24 \
  --seed 123 \
  --dispatch-rule fifo \
  --log-file /logs/minifab.jsonl.gz
```

#### CLI reference

Required arguments:

- `--fab minifab|smt2020lvhm`
- `--simulation-time <hours>`
- `--seed <long>`
- `--dispatch-rule random|fifo|edd|srpt|cr`

Optional arguments:

- `--warmup-time <hours>`: warmup period excluded from reported metrics.
- `--log-file <path>`: Dispatch-log output path. Use `.jsonl.gz` for gzip compression or `.jsonl` for plain JSONL.
- `--help`, `-h`: print CLI usage.

**NOTE**: The `--seed` controls benchmark-internal stochastic model inputs, such as generated duration distributions. Dispatching remains outside this seed: for example, `--dispatch-rule random` still makes unseeded random dispatch decisions.

After the simulation finishes, the launcher prints metrics for:

- completed wafers per day
- tardiness per wafer in minutes
- flow factor

These metrics exclude any time spent in the warmup window.

## Dispatch Log Format

When `--log-file <path>` is passed to the Docker/CLI runner, `LocalLogWriter` writes dispatch decisions as
JSONL. Each line is one complete JSON object for one dispatch decision.

All time values are in milliseconds unless stated otherwise.

| Field | Type | Description |
| --- | --- | --- |
| `fab_state` | object | Fab snapshot before the dispatch decision. |
| `fab_state.simulation_time` | integer | Current simulation timestamp. |
| `fab_state.tool_groups` | array | Snapshot of every tool group in the fab. |
| `cost_snapshot` | object | Aggregate cost and WIP snapshot. |
| `cost_snapshot.total_projected_tardiness` | integer | Projected wafer-level tardiness, in milliseconds, over queued and in-process work. |
| `cost_snapshot.work_in_progress` | integer | Current wafer-level work in progress. |
| `fab_state.tool_groups[].name` | string | Tool-group name. |
| `fab_state.tool_groups[].waiting_for_dispatch` | boolean | Whether this is the tool group currently requesting a dispatch decision. |
| `fab_state.tool_groups[].tools` | array | Tools belonging to the tool group. |
| `fab_state.tool_groups[].tools[].id` | integer | Tool identifier. |
| `fab_state.tool_groups[].tools[].current_tool_state` | string | Current tool state, such as `PR`, `SB_NO_MATERIAL`, `SB_NO_OPERATOR`, `SD_SETUP`, `SD_MAINT`, or `UD`. |
| `fab_state.tool_groups[].tools[].in_process_item` | object or null | Item currently being processed by this tool, or `null` if the tool is not actively processing an item. |
| `fab_state.tool_groups[].tools[].in_process_item.remaining_cycle_time` | integer | Projected remaining cycle time. |
| `fab_state.tool_groups[].tools[].in_process_item.processing_time_left` | integer | Remaining processing time on this tool. Uses `0` only for true zero remaining processing time; non-processing tools have `in_process_item: null`. |
| `fab_state.tool_groups[].tools[].in_process_item.priority` | integer | Item priority. |
| `fab_state.tool_groups[].tools[].in_process_item.lateness` | integer | Current lateness relative to the item's due-date target. |
| `fab_state.tool_groups[].queued_items` | array | Items waiting in the tool-group queue. |
| `fab_state.tool_groups[].queued_items[].remaining_processing_time` | integer | Sum of mean processing times from the current step onward, excluding setup, loading, and unloading. For batches, the rounded mean across member lots. |
| `fab_state.tool_groups[].queued_items[].remaining_cycle_time` | integer | Projected remaining cycle time. |
| `fab_state.tool_groups[].queued_items[].expected_processing_time` | integer | Expected processing time required at the current operation. |
| `fab_state.tool_groups[].queued_items[].expected_setup_time` | integer | Expected setup time before processing can start. |
| `fab_state.tool_groups[].queued_items[].time_since_arrival` | integer | Time since the item arrived in the current queue. |
| `fab_state.tool_groups[].queued_items[].priority` | integer | Item priority. |
| `fab_state.tool_groups[].queued_items[].lateness` | integer | Current lateness relative to the item's due-date target. |
| `fab_state.tool_groups[].queued_items[].recipe` | string | Recipe required for the current operation. |
| `dispatch_decision` | object | Decision recorded by the selected dispatch rule. |
| `dispatch_decision.chosen_flow_item` | object | Snapshot of the selected queued item. |
| `dispatch_decision.chosen_flow_item.*` | mixed | Same fields as a queued item in `fab_state.tool_groups[].queued_items[]`. |
| `dispatch_decision.candidate_flow_items` | array | Snapshots of the items presented to the dispatch rule for the requesting tool, including the selected item. |
| `dispatch_decision.candidate_flow_items[]` | object | Same fields as a queued item, with expected setup time for the requesting tool. |

Example line:

```json
{"fab_state":{"simulation_time":86400000,"tool_groups":[{"name":"Toolgroup","waiting_for_dispatch":true,"tools":[{"id":1,"current_tool_state":"PR","in_process_item":{"remaining_cycle_time":90000,"processing_time_left":30000,"priority":0,"lateness":0}},{"id":2,"current_tool_state":"SB_NO_MATERIAL","in_process_item":null}],"queued_items":[{"remaining_processing_time":90000,"remaining_cycle_time":120000,"expected_processing_time":60000,"expected_setup_time":0,"time_since_arrival":30000,"priority":0,"lateness":0,"recipe":"recipe-a"}]}]},"cost_snapshot":{"total_projected_tardiness":0,"work_in_progress":25},"dispatch_decision":{"chosen_flow_item":{"remaining_processing_time":90000,"remaining_cycle_time":120000,"expected_processing_time":60000,"expected_setup_time":0,"time_since_arrival":30000,"priority":0,"lateness":0,"recipe":"recipe-a"},"candidate_flow_items":[{"remaining_processing_time":90000,"remaining_cycle_time":120000,"expected_processing_time":60000,"expected_setup_time":0,"time_since_arrival":30000,"priority":0,"lateness":0,"recipe":"recipe-a"}]}}
```

## Dispatch Request API

Snapshot classes are top-level types in
`de.terministic.fabsim.metamodel.externaldispatch.snapshots`.

All time values are in milliseconds unless stated otherwise.

| Java object | Methods |
| --- | --- |
| `DispatchDecisionRequest` | `getFabState()`, `getCandidates()`, `getSimulationTime()` |
| `FabStateSnapshot` | `getSimulationTime()`, `getToolGroups()` |
| `ToolGroupSnapshot` | `getName()`, `getWaitingForDispatch()`, `getTools()`, `getQueuedItems()` |
| `ToolSnapshot` | `getId()`, `getCurrentToolState()`, `getInProcessItem()` |
| `FlowItemQueuedSnapshot` | `getRemainingCycleTime()`, `getRemainingProcessingTime()`, `getExpectedProcessingTime()`, `getExpectedSetupTime()`, `getTimeSinceArrival()`, `getPriority()`, `getLateness()`, `getRecipe()` |
| `FlowItemInProcessSnapshot` | `getRemainingCycleTime()`, `getProcessingTimeLeft()`, `getPriority()`, `getLateness()` |
| `FlowItemQueuedWithIDSnapshot` | `getId()` plus all `FlowItemQueuedSnapshot` methods |
| `DispatchDecisionResponse` | `of(selected_flow_item_id)`, `getSelectedFlowItemId()` |

`getCandidates()`, `getToolGroups()`, `getTools()`, and `getQueuedItems()` return Java lists. From Python,
use `.size()` and `.get(index)` or JPype's Java collection iteration support. `ToolSnapshot.getInProcessItem()`
returns either a `FlowItemInProcessSnapshot` or `null`.

## Run Statistics Methods

`MiniFab.run(...)` returns single-run `BenchmarkFabStatistics`. External callers should orchestrate repeated runs
and aggregate statistics outside the Java benchmark.

| Method | Description |
| --- | --- |
| `getSimulationTimeHours()` | Simulation time in hours. |
| `getCompletedWafersPerDay()` | Completed wafers per day after warmup. |
| `getTardinessPerWaferMinutes()` | Tardiness per wafer in minutes after warmup. |
| `getFlowFactor()` | Flow factor after warmup. |

## Development

To develop a new fab environment, start with the benchmark implementations in
[`benchmarks/`](de.terministic.fabsimbenchmarks/src/main/java/de/terministic/fabsim/benchmarks/). 

Build all modules and run tests:

```bash
mvn clean test
```

Build the shaded JPype/Docker jar after running tests:

```bash
mvn clean package
```

The shaded jar is written to:

- `de.terministic.fabsimbenchmarks/target/fabsim-1.0.0.jar`
