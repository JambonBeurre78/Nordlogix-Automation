# Manufacturing (1.1): part-making machines, USB program keys, motors and PCBs

Ten machines make the parts of motors, drivers and circuit boards from ingots, plastic and metal powder. They are **data driven** (one block
entity, one GUI, one recipe type `mcautomation:machining`), take **FE**, need a **USB key** with the part program and a **wearing tool**, can be
**tended by a robot arm**, **commanded by a PLC** (NET card) and are **AE2 pattern provider targets** (processing patterns), so they replace the
molecular assembler for these parts. Nothing existing was changed: the lathe, mill and laser cutter are crafted from vanilla items, the others ask
for the parts the first ones make (bootstrap chain below).

## Machines

| Block | Makes | Tool | Process value |
|---|---|---|---|
| CNC Lathe (`cnc_lathe`) | steel shaft, rotor, gear set | turning insert (128) | spindle rpm |
| CNC Milling Machine (`cnc_mill`) | motor housing, heat sink, routed PCB | end mill (96) | spindle rpm |
| Laser Cutter (`laser_cutter`) | lamination stack, steel blank (from steel sheet) | laser lens (160) | laser W |
| Filament 3D Printer (`fdm_printer`) | plastic casing, printed gear (from filament) | print nozzle (256) | nozzle C |
| Metal SLS Printer (`sls_printer`) | precision housing (4 metal powder + **argon canister**, 600 ticks, 220 FE/t) | none | laser W |
| Press Brake (`press_brake`) | enclosure shell (from steel sheet) | bending die (200) | t |
| Wire Drawing Machine (`wire_drawer`) | 6 copper winding wire per ingot (2 by hand) | drawing die (256) | m/min |
| Injection Moulding Press (`injection_press`) | 4 plastic casings from 2 feed | mould (512) | C |
| PCB Lamination Press (`pcb_press`) | copper clad board (substrate + copper) | none | C |
| Reflow Oven (`reflow_oven`) | populated PCB (routed board + SMD kit), real lead-free profile | none | C |

Plastic feed is the tag `mcautomation:plastic_feed`: our **filament** and, when Mekanism is there, its HDPE pellets and sheets (MDG plastics can be added
to the tag by a pack). One casing from the FDM printer (slow, flexible), four from the injection press (fast, needs a mould).

## Using a machine
Right click: GUI (2 input slots, tool, USB key, output; FE, progress, status, process value). The machine starts by itself when the inputs, tool and key
match a recipe and the output has room. Inputs are consumed at the end of the cycle (nothing is lost if it is stopped). A redstone signal **holds** it.
A tool loses durability per part and **breaks**; a faster feed wears it faster (wear = base x (feed %)^2 / 10 000). The most demanding recipe wins when the
key holds several programs that fit (two filaments make a casing, not two gears). Sneak + right click: device number of the NET card (0 = auto).

- **Robot arms / hoppers / pipes** see an item handler of three slots: input A, input B (accept only ingredients that fit with each other, so they cannot jam)
  and the output (extract only). The comparator reads the output (1-15). Lesson: robot points on a chest, the machine and a second chest.
- **PLC** (NET card, shared slots with drives and robots): `%QW(8+2n)` control, bit 0 **enable** (a networked machine needs it), bit 1 reset; `%QW(9+2n)` feed
  override in % (10-150, 0 = 100); `%IW(8+3n)` status: bit 0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool
  life in %; `%IW(9+3n)` process value (rpm, W, C...); `%IW(10+3n)` progress %. A stopped PLC holds the machine.
- **AE2**: put a pattern provider next to the machine and encode a **processing** pattern of one of its recipes (inputs as in the recipe). The machine accepts the
  job only when it is idle with the key, tool and room for the part; the part goes back into the ME network (a cable on the machine makes it a node, no channel).

## USB keys (program prefabs)
A key holds the **part programs** of one machine kind; the machine only runs recipes whose program is on its key. The tooltip and `program.mcautomation.*` strings give
the real process data (Vc 180 m/min, feed 0.2 mm/rev, 215 C nozzle, 245 C reflow peak, 40 t bending...). Keys stack to 16.
Get them from: **village chests** (toolsmith, weaponsmith, armorer, mason: 35 % chance of one key, global loot modifier `workshop_keys_*`), **blank key + book + a
reference item** (e.g. iron ingot for the shaft program), and **copy** (a key + a blank key give two keys, recipes in `recipe/key_copy/`). The blank key is
crafted from iron, quartz, copper and redstone (two per craft).

| Key | Programs |
|---|---|
| key_lathe_shaft / key_lathe_gear | shaft, rotor / gear |
| key_mill_housing / key_mill_pcb | housing, heatsink / route |
| key_laser_sheet | lamination, blank |
| key_fdm_print | casing, printed_gear |
| key_sls_metal / key_brake_bend / key_wire_draw / key_inject_mould | precision / enclosure / copper_wire / casing_mould |
| key_pcb_press / key_reflow | clad / reflow |

## Progression (bootstrap)
Lathe, mill and laser cutter need only vanilla items and a Nordlogix drive. Lathe -> steel shafts, rotors, gears. Mill -> housings, heat sinks. Laser cutter (needs a
laser lens) -> laminations, blanks. Then: filament printer (nozzle, small motor), wire drawer, SLS (small motor, blanks), press brake and injection press (medium motor),
PCB press and reflow oven (enclosure shells, small motor / heat sink). Motors are **components** crafted from parts: `motor_micro`, `motor_small`, `motor_medium`
(rotor + housing + laminations + winding wire + gears), `servo_motor` (small motor + rotary encoder + servo driver + precision housing), `stepper_motor`
(micro motor + stepper driver), drivers from a populated PCB. They are ingredients of the machines and for packs (KubeJS) to use; they are not blocks.

## Multiblock layouts (Modern Industrialization style)
The eight machining machines are hollow rooms of structure blocks around a controller (single source: `tools/mb_machines.py`, section "Modern Industrialization / GregTech style layouts" -> `data/mcautomation/mfg/layouts.json` -> `MbLayout`, `MfgPlan`; blocks, textures, models and recipes by `tools/gen_mb_mi.py`, run by `python3 tools/gen_manufacturing.py`, never hand-edit what they write). Axes seen from the front: x left to right, y depth (0 = front), z up. The controller is in the middle of the front face at z = 1 (one block above the floor); its front is a big overlay of the machine (`mi_ctl_<id>.png`, lit `_on` variant while the block state `running` is true).

- **Casing tiers**: Plated Steel Casing (`mfg_plated_casing`, walls) < Stainless Casing (`mfg_stainless_casing`, roof row) < Heat-proof Casing (`mfg_heatproof_casing`, hot processes); Frame Column (`mfg_frame_column`) on the four vertical edges. A hatch may replace a plated, frame or stainless cell (`Kind.hatchCapable`).
- **Working blocks**: Pipe Casing (`mfg_pipe_casing`), Gearbox Casing (`mfg_gearbox_casing`), Filter Casing (`mfg_filter_casing`), Muffler Vent Casing (`mfg_vent_casing`, roof), T-slot Bed Block (`mfg_bed_block`), Copper / Heating / Optics Coil Block (`mfg_copper_coil`, `mfg_heating_coil`, `mfg_optics_coil`), Machine Window Glass (`mfg_glass`, translucent), Robot Plinth (`mfg_robot_plinth`) and Robot Arm Display (`mfg_robot_arm`). The robot arm of the FDM cell is a **static decorative model** (RA-6 look, no block entity): the printing is done by the machine logic (`FabBlockEntity`), not by the arm.
- **Hollow**: `.` cells of the layers must stay empty (air or a replaceable block) for the controller to form; PRINT clears replaceable blocks there and treats anything else as blocked.
- **layouts.json**: per machine `size`, `controller`, `ports` (the default hatches: type, io, cell, face), `hatches` (limits per group), `layers` (one string per row, one list of rows per z, characters of the root `palette`), and `legacy` = the old shape (size, controller, ports, hatches) of the previous layouts.
- **Compatibility**: a controller tries the new shape first, then the old one. A machine formed with the old solid box (3 x 2 x 3 ... of `machine_casing` + hatches, the models `mb/<id>_<cell>`) keeps working: its parts carry block state `machine` 1..8 (the old cell in `cell`), the controller `legacy=true`; formed parts of the new shape carry `machine` 9 and, for a hatch, the bit mask of its outside faces in `cell`. A controller saved before this change (formed, no `OldShape` tag) is read as an old machine and its block state repaired on the first tick. Old block ids, recipes and models are untouched (the hatch recipes take the item tag `mcautomation:machine_casings`: machine casing, plated casing or stainless casing).
- **Recipes**: Plated Steel Casing = iron ingots + steel sheets (4); frame column (4); the other blocks upgrade one plated casing (+ enclosure shell / heat sink + nether brick / steel shaft + copper / gear set + shaft / hopper + iron bars / iron bars + heat sink / sheets / copper wire (+ blaze powder / amethyst)); glass = 2 glass + sheet (2); plinth = casing + sheet + yellow dye; robot arm display = plinth + small motor + 2 shafts.

<!-- mb-layouts:begin -->
| Machine (`id`) | Size x, y, z | Controller | Working blocks | Default hatches (x, y, z) |
|---|---|---|---|---|
| Vertical machining centre (`vmc`) | 5 x 4 x 5 | (2, 0, 1) | 14 Machine Window Glass, 6 Pipe Casing, 6 T-slot Bed Block, 3 Gearbox Casing, 2 Muffler Vent Casing, 2 Filter Casing | Item Input Bus (0, 0, 0), Item Output Bus (4, 0, 0), Coolant Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 1, 1) |
| CNC turning centre (`turning`) | 5 x 4 x 4 | (2, 0, 1) | 9 Machine Window Glass, 4 Pipe Casing, 4 T-slot Bed Block, 2 Muffler Vent Casing, 1 Gearbox Casing, 1 Heat-proof Casing | Item Input Bus (0, 0, 0), Item Output Bus (4, 0, 0), Coolant Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 1, 1) |
| Fibre laser cutter (`laser`) | 5 x 5 x 4 | (2, 0, 1) | 13 Machine Window Glass, 9 T-slot Bed Block, 6 Optics Coil Block, 5 Filter Casing, 2 Muffler Vent Casing, 1 Gearbox Casing | Item Input Bus (1, 0, 0), Item Output Bus (3, 0, 0), Fluid Input Hatch (4, 1, 0), Coolant Hatch (4, 3, 0), Energy Hatch (4, 1, 1), Network Hatch (4, 1, 3) |
| Robot-arm FDM printer (`fdm`) | 5 x 5 x 5 | (2, 0, 1) | 23 Machine Window Glass, 3 Heat-proof Casing, 2 T-slot Bed Block, 1 Muffler Vent Casing, 1 Robot Plinth, 1 Robot Arm Display | Item Output Bus (0, 0, 0), Item Input Bus (4, 4, 1), Energy Hatch (4, 1, 0), Network Hatch (4, 0, 0) |
| Metal SLS printer (`sls`) | 5 x 4 x 5 | (2, 0, 1) | 11 Machine Window Glass, 10 Heating Coil Block, 6 T-slot Bed Block, 4 Heat-proof Casing, 2 Muffler Vent Casing | Item Output Bus (0, 0, 0), Item Input Bus (0, 1, 4), Fluid Input Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 3, 2) |
| CNC press brake (`brake`) | 5 x 4 x 4 | (2, 0, 1) | 9 Machine Window Glass, 6 Pipe Casing, 6 T-slot Bed Block, 1 Muffler Vent Casing | Item Input Bus (0, 0, 0), Item Output Bus (4, 0, 0), Coolant Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 1, 1) |
| Wire drawing machine (`wire`) | 5 x 4 x 4 | (2, 0, 1) | 9 Machine Window Glass, 6 Copper Coil Block, 4 Pipe Casing, 2 Muffler Vent Casing, 2 Gearbox Casing, 1 T-slot Bed Block | Item Input Bus (0, 0, 0), Item Output Bus (4, 0, 0), Fluid Input Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 1, 1) |
| Injection moulding press (`inject`) | 5 x 4 x 4 | (2, 0, 1) | 9 Machine Window Glass, 4 Pipe Casing, 4 T-slot Bed Block, 3 Heat-proof Casing, 2 Heating Coil Block, 1 Muffler Vent Casing, 1 Gearbox Casing | Item Output Bus (0, 0, 0), Item Input Bus (1, 1, 3), Coolant Hatch (4, 1, 0), Energy Hatch (4, 2, 0), Network Hatch (4, 1, 1) |
<!-- mb-layouts:end -->

## Hatches (free placement)
A machining multiblock is a hollow room of **casing** blocks around the controller, and **any plated, frame or stainless cell may be a hatch** instead: nothing says where a hatch goes. The controller forms the machine when every cell holds its structure block (or a hatch there) and the hollow cells are empty and the number of hatches of each group is within the limits of the machine (`hatches` in `layouts.json`, written by `tools/gen_manufacturing.py`: energy 1-2, item input 1-4, item output 1-4, fluid 0-3, network 0-1; the minimum of the item groups is 0 for a machine without such a port). The designed positions (`ports` in `layouts.json`) are only the **default hatch layout** the plan prints.

| Hatch | Block id | Behaviour | Look (front pattern, accent) |
|---|---|---|---|
| Energy hatch | `machine_port_fe` | FE into the controller | three contacts, yellow |
| Item input bus | `machine_hatch_item_in` | insert only (hoppers, pipes, robot arms, AE2 pattern providers) | slot grid, line on top, blue |
| Item output bus | `machine_hatch_item_out` | extract only | slot grid, line below, orange |
| Item bus | `machine_port_item` | both ways (counts as one input and one output bus; if it stands on a designed `in` / `out` cell it keeps that direction, as before) | slot grid, both lines, violet |
| Fluid input hatch | `machine_hatch_fluid_in` | fills the coolant tank, nothing comes out | port ring, line on top, cyan |
| Fluid output hatch | `machine_hatch_fluid_out` | drains the coolant tank | port ring, line below, green |
| Coolant hatch | `machine_port_fluid` | fills and drains the coolant tank | double ring, both lines, pale blue |
| Network hatch | `machine_port_net` | ME node linked to the controller, NET card words | data sockets and LEDs, white |

- The four first ids are the **old ports** (power, item, fluid, network): same blocks, same recipes, so no world breaks; formed machines keep working.
- Look: one steel frame, an accent colour per type, a front pattern per family (no glyph or text). Unformed, a hatch is a full block; formed in the new shape, it is a plated casing plus a 14 x 14 px plate of its tile, 1 px proud of each outside face (`hatch_<type>_<faces>` models; multipart over (machine 9, cell = face mask, facing)); formed in the old shape it is the old machine cell as before (multipart over (machine 1..8, cell, facing)). Generated by `tools/gen_manufacturing.py`.
- Recipes (shapeless): casing + copper ingot / hopper / empty bucket / network adapter (energy / item bus / coolant / network, as before); input and output variants add lapis (in) or redstone dust (out) to hopper or bucket.
- Plan: `MfgPlan` knows the kind of each cell (structure kinds, air, controller, 8 hatches) and a one-character-per-cell `code()` kept by `MfgPlanItem` (custom data `Hatches.<machine>`); `MfgPlanCellPayload` carries a cell change from the screen to the server. Without a projection a controller scan accepts any casing or hatch where the plan wants a casing or a hatch.
- Tests: `MfgPlanTest` (limits, default layout valid, cell changes, code, assets and names of every hatch; the 8 layouts equal the approved design: sizes, block counts, hatch positions; the old layouts are kept; assets, recipes and names of the 15 structure blocks), game tests in `MfgPlanTests` (hatches on non-default cells form and work, limits refused, custom plan printed, one-way fluid hatches) and `MbStyleTests` (every new layout forms in 4 directions, hollow cells and wrong blocks refused, hatches only on plated / frame / stainless, controller lit while running, old layouts still form and work, an old save is repaired, old ids and recipes). Run only these with `./gradlew runGameTestServer -Pgt_ns=mcautomation_mfg`.

## Machine plans (multiblock blueprint)
`mcautomation:mfg_plan` (recipe: 2 paper + PCB board + blue dye) is one item for the 8 machining multiblocks; the machine is chosen in its screen and kept in the stack.
- **Projection (like MDG's blueprint)**: right click a block = the chosen machine is projected there (translucent ghost blocks; front-bottom-centre cell on the clicked block, controller facing the player). Red frame / red glass box = a wrong block in a cell ("Mauvais bloc ! Il faut : <bloc>" / "Wrong block! Needed: <block>"); the aimed ghost cell is framed in yellow with "Ici : <bloc>" above the hotbar. Sneak + click on a block erases the projection; sneak + click in the air = next machine; right click in the air = the plan screen.
- **PRINT**: the PRINT button of the screen, the key **B** (`key.mcautomation.mfg_plan_print`) or a right click on a block while projected. The server builds the missing blocks block by block (4 placed cells a tick, sound + sparks), taking them from the inventory (creative: free), going through `mayInteract`, `blockActionRestricted` and `EventHooks.onBlockPlace` (protections), then the controller forms the multiblock (`FabBlockEntity.tryForm`). Anchor, machine and distance (24 blocks) come from the stack, never from the client. Config (server): `plan.buildsFromInventory` (false = free) and `plan.buildsBlockByBlock` (false = instant). The screen lists the cost: blocks in the bag / blocks still to place.
- Plan screen: machine list, **layer slider** (click / drag the track, or the mouse wheel over the view), **Rotate view** (button or R; the front of the machine is the blue edge), required blocks with counts and the **hatch counts** against the limits of the machine (red when out of range). Hatch cells keep the accent of their type (see Hatches); hover a cell for its role and coordinates. **Click a cell** = it becomes the next hatch (right click: previous, back to a casing after the last), **Default hatches** puts the designed layout back; the layout is kept by the plan item per machine and PRINT builds it (a custom layout out of the limits cannot be printed).
- **Right click a controller**: the screen opens on that machine and compares the world with the plan: each cell is placed (green), missing (red) or wrong (orange). With no projection, the missing cells are outlined while the plan is held and the controller looked at.
- Everything is read from `MfgPlan` (from `layouts.json`, written by `tools/gen_manufacturing.py` from `tools/mb_machines.py`); printing is `MfgPlanBuilder`.
- Item texture: `python3 tools/gen_mfg_plan.py`. Flat mock-up of the screen from the layout data: `python3 tools/mock_mfg_plan_gui.py [machine] [layer] [rot]` (`dist/previews/nlx_mfg_multiblock/blueprint_gui.png`).
- Tests: `MfgPlanTest` (JUnit: every layout gives a plan whose block counts match the cells, names in en and fr) and `MfgPlanTests` (game tests: a structure built as the plan lists it scans complete and forms in the 4 directions, a gap reads missing and a wrong block reads wrong; printing: all 8 machines in creative and from a survival inventory, blocked / wrong-block cell, protection refusal with blocks given back, block-by-block job from the item).

## Data and packs
Recipes: `data/mcautomation/recipe/machining/*.json`, e.g.
`{"type":"mcautomation:machining","machine":"lathe","program":"shaft","inputs":[{"ingredient":{"tag":"c:ingots/iron"},"count":1}],"result":{"id":"mcautomation:steel_shaft","count":1},"ticks":80,"fe":40,"tool":"mcautomation:turning_insert","wear":1,"value":2400}`.
Machining recipes live in a sub folder and ingredients are `c:` tags, so Almost Unified sees one recipe per result and unifies the materials. A pack can add or replace
machining recipes (machine ids: lathe, mill, laser, fdm, sls, brake, wire, inject, press, reflow). Assets are generated by `tools/gen_manufacturing.py`.
Not done (ideas): EMI / Jade views of the machining recipes, a Ponder scene, hard recipes for the PLC modules from populated PCBs (needs a recipe condition on a config
value), MDG plastic products as filament.

## Tests
`MfgTests` (game tests): the lathe makes a shaft, wrong / missing key, missing tool or power, tool breaks, output full, item handler and anti-jam, PLC enable and feed
override, redstone hold, comparator, AE2 pattern push, a robot tending a lathe, **every machining recipe runs on its machine**, data consistency, every item has a recipe.
