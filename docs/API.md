# Nordlogix API (version 1)

Everything here is stable within API major version 1 (`NordlogixApi.VERSION`): methods and Lua functions are only added. Anything else in the mod is internal.

Three ways in: the **NET card words** (PLC / HMI), the **Java API** (`com.jambonbeurre78.automation.api`), the **ComputerCraft peripheral** `nx_machine`. All three drive the same machine code.

## Autocraft request ("prompting" a craft)

A machining machine (single block, or the controller of a multiblock whose network port is connected) is a node of the ME network. It can ask that network for an autocraft: AE2 calculates the plan, a crafting CPU runs it, and the result is stored in the network. The machine is the AE2 *crafting requester* (`ICraftingRequester`); the pattern-provider path of the machine (it receives processing patterns) is unchanged and independent.

States (`CraftState`, the code is what the NET card shows): `0 idle`, `1 calculating`, `2 crafting`, `3 missing` (the network lacks ingredients, detail lists them), `4 done`, `5 busy` (no free / big enough CPU: ask again), `6 error` (not on a network, or no pattern for the item). One request at a time; a request while one is running is refused. A job survives a world reload (the AE2 link is saved), a calculation does not.

### NET card words

The machine is a device of the NET card (slot = its device number). Two words out of the PLC (`%QW`), three words back (`%IW`):

| Word | Bits | Meaning |
|---|---|---|
| out 0 (control) | 0 | enable (as before) |
| | 2 | **start** an autocraft (rising edge) |
| | 3 | **cancel** / forget a finished or failed request (rising edge) |
| | 8..23 | amount to craft (1..65535), read at the start edge |
| out 1 (setpoint) | 0..7 | feed override % (10..150, 0 = 100), as before |
| | 8.. | registry id of the item to craft (read at the start edge): `BuiltInRegistries.ITEM.getId`; the PLC library of the tutorials has the ids of the parts |
| in 0 (status) | 0..15 | as before (ready, running, done, fault bits, tool % in 8..15) |
| | 16..18 | **craft state** code (0..6 above) |
| | 19..22 | **craft progress** 0..15 (steps of 6.7 %, share of the amount back in the network) |
| in 1 / in 2 | | process value / job progress %, as before |

An HMI panel or any ladder / ST program drives it through those tags; no extra block is needed.

### Java

```java
MachiningMachine m = NordlogixApi.machineAt(level, pos);   // controller, casing or port of a formed multiblock, or a single block; null if none
m.programs();            // ids on the USB key
m.recipes();             // every recipe of this machine kind (datapack / KubeJS / CraftTweaker ones included)
m.runnableRecipes();     // those whose program is on the key
m.status(); m.progress(); m.currentRecipe(); m.energy();
m.stop(); m.start();     // hold / release (like the NET enable bit); the job keeps its progress
var r = m.requestCraft(ResourceLocation.parse("mcautomation:steel_shaft"), 16);   // r.accepted(), r.state(), r.detail()
m.craft();               // item, amount, progress 0..100, state, detail ("missing:minecraft:iron_ingotx12", "cpu_busy", "no_cpu", "no_network", "not_craftable")
m.cancelCraft();
NordlogixApi.recipes(level, "lathe");   // recipes without a machine
```

Events, on the NeoForge bus (server side): `api.event.CraftStateEvent` (machine, from, to, item, amount, detail) and `api.event.JobFinishedEvent` (machine, recipe id).

### ComputerCraft: peripheral `nx_machine`

On every machining machine and multiblock controller (CC: Tweaked 1.115+, optional). Functions: `getApiVersion()`, `getKind()`, `isFormed()`, `getStatus()` (`idle running no_key no_tool full no_power hold no_job not_formed`), `getProgress()`, `getEnergy()`, `getCurrentRecipe()`, `getPrograms()`, `getRecipes([onlyRunnable])`, `isEnabled()`, `start()`, `stop()`, `requestCraft(item, amount)` -> `{ok, state, detail}`, `cancelCraft()`, `getCraft()` -> `{item, amount, progress, state, detail}`. Events on the attached computers: `nx_craft` (name, state, item, amount, detail) and `nx_job` (name, recipe id).

```lua
local m = peripheral.find("nx_machine")
print(m.getKind(), m.getStatus(), m.getPrograms()[1])
local r = m.requestCraft("mcautomation:steel_shaft", 16)
if not r.ok then print("refused:", r.state, r.detail) end
while true do
  local ev, name, state = os.pullEvent("nx_craft")
  print(state)
  if state == "done" or state == "missing" then break end
end
```

## Machining recipes: JSON schema

Recipe type `mcautomation:machining`, file `data/<namespace>/recipe/machining/<name>.json` (or added by script). The same JSON is used everywhere.

```json
{
  "type": "mcautomation:machining",
  "machine": "lathe",
  "program": "shaft",
  "inputs": [ { "ingredient": { "tag": "c:ingots/iron" }, "count": 1 } ],
  "result": { "id": "mcautomation:steel_shaft", "count": 1 },
  "ticks": 80,
  "fe": 40,
  "tool": "mcautomation:turning_insert",
  "wear": 1,
  "value": 2400
}
```

| Field | Required | Meaning |
|---|---|---|
| `machine` | yes | `lathe mill laser fdm sls brake wire inject press reflow` |
| `program` | yes | program id; the machine runs it only if the USB key in it has that program (keys: `shaft rotor gear housing heatsink lamination blank casing printed_gear precision enclosure copper_wire casing_mould clad route reflow`; a new program needs a key whose program list contains it) |
| `inputs` | yes | 1 or 2 entries `{ingredient: {item|tag}, count}` |
| `result` | yes | `{id, count}` |
| `ticks` | yes | work time at 100 % feed |
| `fe` | no (40) | FE per tick |
| `tool` | no ("") | item id of the wearing tool, empty for none |
| `wear` | no (1) | tool wear per job |
| `value` | no (0) | process value (rpm, W, C...) shown and sent to the PLC |

Coolant is a property of the machine, not of the recipe: a multiblock with coolant in its fluid port halves the tool wear of every recipe.

### KubeJS (Twogether)

No binding needed: the recipe is plain JSON.

```js
ServerEvents.recipes(event => {
  event.custom({
    type: 'mcautomation:machining', machine: 'lathe', program: 'shaft',
    inputs: [{ ingredient: { item: 'minecraft:stick' }, count: 2 }],
    result: { id: 'mcautomation:steel_shaft', count: 1 },
    ticks: 20, fe: 10, tool: 'mcautomation:turning_insert', wear: 1, value: 1200
  }).id('kubejs:sticks_to_shaft')
  event.remove({ type: 'mcautomation:machining', output: 'mcautomation:gear_set' })
})
```

A KubeJS recipe schema (typed `event.recipes.mcautomation.machining(...)`) is not provided: it needs KubeJS as a build dependency; `event.custom` is equivalent.

### CraftTweaker

CraftTweaker exposes every recipe type; the machining one is `<recipetype:mcautomation:machining>`. With CraftTweaker installed the mod also teaches it to dump machining recipes (`/ct recipes`) as the `addJsonRecipe` call that recreates them.

```zenscript
val m = <recipetype:mcautomation:machining>;
// add
m.addJsonRecipe("sticks_to_shaft", {
  "machine": "lathe", "program": "shaft",
  "inputs": [{"ingredient": {"item": "minecraft:stick"}, "count": 2}],
  "result": {"id": "mcautomation:steel_shaft", "count": 1},
  "ticks": 20, "fe": 10, "tool": "mcautomation:turning_insert", "wear": 1, "value": 1200
});
// remove / replace (remove, then add the new JSON under the same name)
m.removeByName("mcautomation:machining/gear_set");
m.remove(<item:mcautomation:rotor>);
```

The JSON above is validated by the game test `jsonRecipeAddedThroughTheRecipeManager` (parse, recipe manager, a machine runs it) and a recipe without `program` is refused.

## Viewers and tooltips (optional)

* **EMI**: one category per machine kind (inputs, output, program key, tool, time, FE/t, process value; the machines are the workstations) and a "fill" handler that moves the inputs into the machine GUI. JEI is not bound directly (EMI shows JEI-style plugins; no JEI dependency exists).
* **Jade**: looking at a machine or a multiblock controller shows status, key programs, current recipe and progress, held state and the autocraft request.
