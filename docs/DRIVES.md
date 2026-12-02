# Standalone variable speed drives (0.23)

## Blocks
- **Drive VF-2** (`mcautomation:drive`): small wall enclosure with a keypad and display. Takes FE from any energy cable (20 000 FE
  buffer, up to 32 FE/t at full speed). Sits against the motor: an MDG motor (any block of it) or a Create machine with a speed setting;
  the *Motor side* parameter can pick one side. Right click: run / stop (or reset a fault); sneak + right click: next preset; a renamed
  name tag names it. It is a node of the ME network (cables plug in on every side).
- **Braking resistor** (`mcautomation:brake_resistor`): put it against a drive set to *Resistor* braking.
- **NET network card** (`module_net`, rack module, 1 A): gives 4 drive slots (2 cards = 8). A drive takes the slot of its *device number*
  (1-8); *auto* = the next free slot by position. Several PLCs with a NET card on one network would all write the same drives: give
  the card to one PLC.
- The old **VF-1 card** (D0-D7, speed 1 / 2 / ramp, motor terminal) works exactly as before; it is marked *legacy* in its tooltip and its
  crafting recipe is removed (cards in worlds and in the creative tab stay).

Robot arms (`ROBOTS.md`) take the same slots: a slot is either a drive or a robot (device number or the next free one), with the robot words of that document.

## Process data (slot n = 0..7)
| Address | Direction | Meaning |
|---|---|---|
| `%QW(8+2n)` | PLC to drive | control word: bit 0 run, bit 1 reverse, bit 2 fault reset (also on the keypad), bits 4-7 preset 0-15 |
| `%QW(9+2n)` | PLC to drive | setpoint word (INT) |
| `%IW(8+3n)` | drive to PLC | status word: bit 0 ready, 1 running, 2 at speed, 3 fault, 4 braking, 5 warning, 6 reverse; bits 8-15 fault code (1 = overvoltage) |
| `%IW(9+3n)` | drive to PLC | actual speed, rpm (negative = reverse) |
| `%IW(10+3n)` | drive to PLC | current, FE/t |

`%IW` / `%QW` are 32 words now (the 8 analog channels stay at 0-7). A PLC that is stopped or faulted sends zeros, so the drives stop.
NX Studio *Drives*: *Create tags* adds `<Name>_Control`, `_Setpoint`, `_Status`, `_Speed`, `_Current`. In ST, `DRIVE_CTRL`:

```iecst
VAR d : DRIVE_CTRL; END_VAR
d(RUN := start, REVERSE := FALSE, RESET := ack, PRESET := 5, STATUS := %IW8);
%QW8 := d.CTRL;          (* control word *)
ready := d.READY; fault := d.FAULT; code := d.FAULT_CODE;   (* also RUNNING AT_SPEED BRAKING WARNING *)
```

## Parameters (NX Studio, Drives, one page per drive; click a value, type, Enter)
Name, device number, min / max speed (-256..256 rpm, any value), 16 presets P0-P15, acceleration and deceleration ramps (ticks for 256 rpm;
0 = instant), setpoint source, braking, motor side.

| Setpoint source | Speed |
|---|---|
| Preset (4 bits) | preset selected by bits 4-7 of the control word |
| Preset (word) | preset selected by the setpoint word (0-15) |
| Analog word | the setpoint word is the speed in rpm (clamped to min..max; the control word's reverse bit mirrors it) |
| Scaled 0-15 | min + (max - min) x word / 15 |
| Keypad | the speed typed on the keypad page |
| Redstone 0-15 | strongest redstone signal on the drive: 0 = stop, 1 = min ... 15 = max |

Without a PLC on the bus the keypad (block, or the page's RUN / REV / RESET / preset / speed) gives run, reverse and the preset (or, with the
analog source, the keypad speed).

## Braking
The motor runs down by itself in 200 ticks (10 s) from 256 rpm. A deceleration ramp shorter than that makes the motor feed energy
back into the drive (E = K x rpm squared; K from the motor via MDG `MotorBrake.kineticEnergy`, else 0.05 FE/rpm squared):
- **None**: the DC bus (60 FE) overflows (new drives decelerate in 200 ticks, the natural run-down, so they do not trip), the drive trips with **overvoltage** (fault code 1), coasts down and stays out until reset.
- **Resistor** (block against the drive): the excess heats the resistor (100 % limit, cools 0.25 %/tick). Past the limit the drive falls
  back to the natural run-down and shows a *warning* until the resistor is below 60 %.
- **Regenerative**: 80 % of the excess goes back into the drive's own FE buffer; when the buffer is full it falls back like the resistor.

With MDG `MotorBrake` (reflection, warn once and free run-down when absent): the drive sets the motor's ramps (`setRamp`), sends the target
speed and takes the energy out of the motor each tick (`brake`).
Only a stop or a reversal brakes the motor (MDG's `brake` starts its stop ramp): a slow-down to a lower speed follows the motor's own
ramp (1.0.1 fix: the motor used to drop to 0 and restart). A drive whose FE buffer ran dry restarts at 640 FE (no on/off every tick on a weak supply).

## Compatibility
Projects and worlds with the VF-1 card keep working. Operand `IW` / `QW` grew from 8 to 32 words: older saves load with zeros.



## Fail-safe (0.31)
When the link to the PLC is lost the outputs go to 0 within a second: a network coupler (adapter) takes back the commands it sent (`SPEED`, `RUN`, `START`, `THROTTLE`,
`RATE_SP`, `ON` to 0) when its PLC stops or faults, when the cable to the cabinet is cut, or when the coupler is broken; a drive stops its motor when it is broken
(the motor keeps no last speed); output modules and motor terminals that the cabinet no longer drives switch off. A drive whose NET card stops writing falls back to its keypad (stopped).
