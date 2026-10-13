# NX Studio project files (Minecraft Automation)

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
- The program is scanned once per game tick (20 per second): inputs are read, networks 1..12 are solved top to
  bottom (each sees what the networks above just wrote), outputs are written.

## project.json

```json
{
  "format": "nx-studio-1",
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
- A network with nothing in it can be left out. The order of keys does not matter. The game rewrites this file in
  its own layout when the player edits the program in the laptop.

## Tips for an assistant writing programs

1. Read `status.json` first: `connected`, `channels` (how many I / Q / drives the cabinet really has) and the tag values.
2. Write `project.json`, then wait about 3 seconds and read `errors.txt`. Fix every problem it lists.
3. A compile error (for example a timer on a Q address) does not stop the reload, but the laptop refuses to download
   until it is fixed. Warnings are fine.
4. After the player downloads (or with Auto download on), `status.json` shows `"sameProgram": true` and the live
   values, so you can check the logic.
