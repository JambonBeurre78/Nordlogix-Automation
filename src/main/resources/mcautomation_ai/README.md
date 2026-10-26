# NX Studio project files (Nordlogix Automation)

This folder belongs to one engineering laptop (Nordlogix Field PG) placed in a Minecraft world.
The laptop programs PLC cabinets. Everything here is plain text, so you (or an AI coding assistant
such as Claude Code) can write the program in `project.json`.

| File | Who writes it | What it is |
|---|---|---|
| `project.json` | you and the game | The project: tags and networks. Save it: the laptop reloads it within 2 seconds. Edits made in the game are written back here. |
| `errors.txt` | the game | Result of the last reload: `OK ...` with the compile result, or `NOT LOADED` with the list of problems (the laptop then keeps its previous project). |
| `status.json` | the game | Live state of the connected controller: mode (RUN / STOP), fault, every tag value, I / Q / M bits, drives, and the compile result of the current project. |
| `README.md` | the game | This file (rewritten by the game, do not edit). |

A reloaded project is not sent to the controller by itself: the player presses **Download to device**
in the laptop, unless they switched on **Auto download** (laptop, External files page).

## The machine

- Inputs `%I0.0` .. `%I3.7` (32 bits): redstone input modules, channel n = `%I(n/8).(n%8)`. A channel only works if
  the cabinet has enough DI-8 cards (8 channels each).
- Outputs `%Q0.0` .. `%Q3.7` (32 bits): redstone output modules. Same rule with DQ-8 cards.
- Memory `%M0.0` .. `%M3.7` (32 bits): internal bits, kept in STOP.
- Timers `%T0` .. `%T15`: the contact `%Tn` is the timer's Q output.
- Counters `%C0` .. `%C7`: the contact `%Cn` is true when the count reached the preset.
- Drives `%D0` .. `%D7`: as an output, run command of variable speed drive n; as a contact, "drive n is turning".
- Drive speed select `%S0` .. `%S7`: output true = speed 2 (fast) instead of speed 1.
- Numeric words (real numbers): `%MW0` .. `%MW31` memory words (also written from outside: this file, ComputerCraft),
  `%IW0` .. `%IW7` analog inputs and `%QW0` .. `%QW7` analog outputs (hardware, not available yet).
- `%MW8` .. `%MW15` are also written every scan by an ME coupler (Applied Energistics 2) on the field bus: the ME stock of the up to 8 items it watches.
- `%MW16` .. `%MW31` are written every scan by data probes on the bus (probe n: `%MW(16+4n)` energy %, `+1` fluid mB, `+2` fluid %, `+3` item count of the machine it faces).
- Comparison result bits `%X0` .. `%X15`: read only, usable as contacts everywhere (see "compares").
- The program is scanned once per game tick (20 per second): inputs are read, networks 1..12 are solved top to
  bottom (each sees what the networks above just wrote), outputs are written.

## project.json

```json
{
  "format": "nx-studio-2",
  "tags": [
    {"name": "Start_PB", "address": "%I0.0", "comment": "green button"},
    {"name": "Stop_PB", "address": "%I0.1", "comment": "red button"},
    {"name": "Conveyor_On", "address": "%M0.0"},
    {"name": "Belt_Motor", "address": "%D0"},
    {"name": "Run_Lamp", "address": "%Q0.0"},
    {"name": "Lamp_Delay", "address": "%T0"}
  ],
  "networks": [
    {"n": 1, "title": "Start / stop with self-hold", "lang": "LAD",
     "a": ["Start_PB", "/Stop_PB"],
     "b": ["Conveyor_On", "/Stop_PB"],
     "out": {"op": "COIL", "operand": "Conveyor_On"}},
    {"n": 2, "title": "Motor", "a": ["Conveyor_On"], "out": "Belt_Motor"},
    {"n": 3, "title": "Lamp after 2 s", "a": ["Conveyor_On"], "out": {"op": "TON", "operand": "Lamp_Delay", "preset": "2s"}},
    {"n": 4, "title": "Lamp", "lang": "FBD", "gateA": "AND", "gateB": "AND", "join": "OR",
     "a": ["Lamp_Delay"], "b": ["Start_PB", "Stop_PB"],
     "out": "Run_Lamp"}
  ]
}
```

- `tags`: symbolic names. Name: letters, digits and `_`, unique. Address: `%I0.0` style (byte.bit) for I, Q, M;
  `%T3`, `%C1`, `%D0`, `%S0` for the others. At most 256 tags. Untagged addresses get a `Tag_n` name when the
  project is compiled in the game.
- `networks`: up to 12. `n` = network number 1..12 (optional: networks without `n` take the next free number).
  `title` is optional.
- Operands (in `a`, `b`, `out`) are tag names or absolute addresses (`"%I0.3"`). A leading `/` (or `!`, or `NOT `)
  negates a contact: normally closed in LAD, negated input in FBD.
- `a`, `b`: up to 6 contacts each.
  - `"lang": "LAD"` (default): the contacts of `a` in series, in parallel with the contacts of `b` (the classic
    self-holding branch). `b` may be omitted.
  - `"lang": "FBD"`: box A combines the inputs of `a` with `gateA`, box B combines `b` with `gateB`, and `join`
    combines the outputs of the two boxes (if only one box has inputs, its output is used directly). Gates: `AND`,
    `OR`, `XOR` (also `&`, `>=1`, `X`; XOR of several inputs = odd number of true inputs). Defaults: AND, AND, OR,
    which is exactly the LAD shape.
- `out`: the instruction at the end of the network. A plain string is an assignment (`COIL`). Object form:
  `{"op": ..., "operand": ..., "preset": ...}` with `op`:
  - `COIL` (`=`): operand = result. Operand in Q, M, D or S.
  - `SET` (`S`) / `RESET` (`R`): set / clear the operand while the result is true. Q, M, D or S.
  - `TON`: on-delay timer, operand `%Tn`, `preset` a time: `"2s"`, `"500ms"`, `"40t"` (ticks), or a number of seconds.
  - `TOF`: off-delay timer, same.
  - `CTU`: counts the rising edges of the result, operand `%Cn`, `preset` = count (whole number).
  - `RES`: resets counter `%Cn` while the result is true.
- `compares` (optional): `{"n": 0, "a": "Level", "op": "<", "b": 1000}` sets the bit `%X0` to (a op b) every cycle. `a` is a numeric
  word (tag or `%MW3`), `b` a numeric word or a number, `op` one of `>` `<` `>=` `<=` `==` `<>`. Give `%X0` a tag
  (`{"name": "Low_Level", "address": "%X0"}`) and use it as a contact.
- `calcs` (optional, up to 8, run every cycle before the comparisons): `{"dst": "Setpoint", "op": "ADD", "a": "Level", "b": 10,
  "enable": "Running"}`. `op`: `MOVE` (a only), `ADD`, `SUB`, `MUL`, `DIV` (division by 0 gives 0), `MIN`, `MAX`, or
  `SCALE` with `"scale": [inLow, inHigh, outLow, outHigh]` (a clamped to the input range, then mapped to the output range).
  `dst` is a `%MW` or `%QW` word. `enable` (optional) is a bit: the calculation only runs while it is true.
- `bindings` (optional, up to 16): `{"peripheral": "mekanism:digital_miner_0", "method": "getEnergy", "tag": "Miner_Energy", "dir": "in"}`.
  A ComputerCraft computer running `plc_bridge.lua` (next to this file) relays them: `in` reads the peripheral method every second
  into the tag (a `%MW` word for numbers, a `%M` bit for booleans), `out` calls the method with the tag value when it changes.
  `peripheral` can also be a name the cabinet gives natively, no computer: a data probe names the machine it faces like ComputerCraft does (`<type>_<n>`, e.g. `basicEnergyCube_0`, `digitalMiner_0`; needs the ComputerCraft mod; `probe0`.. still works), and every OTHER PLC on the same bus (or on a bridged ME network) is a peripheral `plc_0`, `plc_1`... with methods `isRunning`, `getFault`, `read.<Tag>` and `write.<Tag>` (any tag of its program; write only %M / %MW): PLC to PLC like Ethernet/IP. A dotted `method` digs in a table result (`getTanks.cold.amount`). Otherwise `peripheral` is the name the computer sees (`peripheral.getNames()`). NX Studio lists the peripherals and their methods
  (page "ComputerCraft peripherals") and `status.json` shows the values.
- Structured Text blocks (`"blocks": [{"name": "LOGIC", "st": "...", "stVersion": 2}]`): write `"stVersion": 2` for the IEC 61131-3
  language (typed INT / DINT / REAL ..., arrays, structures, functions and function blocks, RETAIN); without it the block runs in the
  compatibility mode of the first versions. `out` can be `{"op": "BOX", "code": "TON(IN := %I0.0, PT := T#2s, Q => %Q0.0)"}`.
  The language is described in docs/ST_LANGUAGE.md of the mod. A runtime fault (array index, division by zero) stops the CPU.
- A network with nothing in it can be left out. The order of keys does not matter. The game rewrites this file in
  its own layout when the player edits the program in the laptop.

## ComputerCraft bridge

The cabinet is a ComputerCraft peripheral of type `nx_plc` (every section). From Lua: `getMode()`, `setRun(bool)`, `getFault()`,
`getTags()`, `readTag(name)`, `writeTag(name, value)` (only `%M` bits and `%MW` words), `getBindings()`, `publishPeripherals(list)`.
To read any machine: put a computer against a cabinet section (or reach one through a wired modem network that also reaches the
machines), copy `plc_bridge.lua` to it as `startup.lua` (or in game, as an op: `/mca bridge <computer id>`), restart it, then bind
methods in NX Studio or in the `bindings` list above.

## Tips for an assistant writing programs

1. Read `status.json` first: `connected`, `channels` (how many I / Q / drives the cabinet really has) and the tag values.
2. Write `project.json`, then wait about 3 seconds and read `errors.txt`. Fix every problem it lists.
3. A compile error (for example a timer on a Q address) does not stop the reload, but the laptop refuses to download
   until it is fixed. Warnings are fine.
4. After the player downloads (or with Auto download on), `status.json` shows `"sameProgram": true` and the live
   values, so you can check the logic.
