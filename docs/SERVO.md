# Servo: a drive in position mode (0.33)

A **VF-2 drive** with an **encoder** on the motor shaft becomes a servo: it closes a position loop instead of following a speed set point. It works with MDG motors and with a Create
speed controller / creative motor (the speed setting path of the drives, see `DRIVES.md`); the encoder reads the shaft, so it needs Create (without it the servo cannot see its shaft and
reports the fault *no encoder*; the drive stays a normal speed drive).

## Setting it up
1. Put a **rotary encoder** (`rotary_encoder`, see `SENSORS.md`) on the motor shaft (looking at an MDG motor, a Create shaft, cogwheel or motor) on the same ME network as the drive.
   *Counts per revolution* is the resolution. An encoder is the servo's feedback when its *For servo no.* is the drive's device number, or (auto) when it is the nearest free encoder within 8 blocks.
2. In NX Studio, *Servos*: set the drive's **Drive mode** to *Position (servo)*, a **device number**, **units per turn** (360 = degrees; any value: millimetres of a screw, steps...),
   the **in-position window**, the **following error** limit, max speed, acceleration and deceleration (the drive's ramps) and the **home input** (below).
3. Brake it: stops are short ramps, so use a **braking resistor** (or regenerative braking) or a deceleration of 200 ticks (the natural run-down): see `DRIVES.md`.

## Process data (NET card slot n)
| Address | Direction | Meaning |
|---|---|---|
| `%QW(8+2n)` | PLC to servo | control word: bit 0 **POWER**, 1 **RESET** (rising edge), 2 **EXECUTE** (rising edge starts the command), bits 4-6 the **command** (0 absolute, 1 relative, 2 velocity, 3 home, 4 stop), bits 8-14 speed **override** in % (0 = 100) |
| `%QW(9+2n)` | PLC to servo | position (absolute), distance (relative) in units, or rpm (velocity): DINT, `%QD(9+2n)` |
| `%IW(8+3n)` | servo to PLC | status word: bit 0 ready, 1 **busy**, 2 **done** (in position / speed reached; kept until the next EXECUTE), 3 **fault**, 4 **homed**, 5 powered, 6 standstill, 7 homing; bits 8-15 the **fault code** |
| `%IW(9+3n)` | servo to PLC | actual speed, rpm |
| `%IW(10+3n)` | servo to PLC | actual **position** in units (DINT, `%ID(10+3n)`) |

Fault codes: 1 **following error** (the shaft is further than the limit from where the drive's ramps should have put it: stalled, jammed, no energy), 2 **no encoder**, 3 **home switch not
found** within the timeout, 4 the **drive** tripped (overvoltage: add a resistor). A fault stops the drive; RESET clears it. Powering off clears *busy* and *done*; the homed state is kept.

## Motion
A rising EXECUTE latches the command. **Absolute** and **relative** moves follow a stopping-distance profile (speed limited by max speed x override, by what the drive's deceleration can stop
in the distance, and proportionally near the goal), end inside the **window** and set *done*. The servo then **holds** the position (a push is corrected). **Velocity** runs at the
rpm until another command (*done* when the speed is reached). **Stop** stops and holds. **Home**: with a *home input* (the digital input channel I0-I31 of a **limit switch or Hall
sensor**) the servo searches in the *home direction* at the *home speed*; where the switch comes on, the position is set to the *home position* (the offset) and the servo moves there;
without a home input the position where the shaft is becomes the home position at once. A Hall sensor on the shaft with one magnet per turn gives an index pulse to home on.

## MC_ blocks (ST, LAD, FBD) - PLCopen style, simplified
Each block adds its bits to `CTRL_IN` and passes the set point on: chain them and write the last one to the slot (`STATUS` is `%IW(8+3n)`).
```iecst
pw(ENABLE := power, CTRL_IN := 0, STATUS := %IW8);              (* POWER *)
rs(EXECUTE := reset, CTRL_IN := pw.CTRL, STATUS := %IW8);       (* MC_RESET *)
hm(EXECUTE := home, CTRL_IN := rs.CTRL, SETPOINT_IN := 0, STATUS := %IW8);                (* MC_HOME *)
mv(EXECUTE := go, POSITION := 90, OVERRIDE := 0, CTRL_IN := hm.CTRL, SETPOINT_IN := hm.SETPOINT, STATUS := %IW8);   (* MC_MOVEABSOLUTE *)
sp(EXECUTE := halt, CTRL_IN := mv.CTRL, SETPOINT_IN := mv.SETPOINT, STATUS := %IW8);      (* MC_STOP *)
%QW8 := sp.CTRL;  %QD9 := sp.SETPOINT;
stt(STATUS := %IW8);   (* MC_STATUS: READY BUSY DONE ERROR ERROR_ID HOMED STANDSTILL HOMING POWER *)
```
Also `MC_MOVERELATIVE` (`DISTANCE`) and `MC_MOVEVELOCITY` (`VELOCITY` in rpm). The move blocks give `DONE` (while EXECUTE and done), `BUSY` and `ERROR`. EXECUTE works on its **rising edge**: use a
short pulse (a `TP` of 150 ms) when the trigger is a held button. `DONE` is valid from the second scan after the edge.

## Keypad
Without a PLC, the *Servos* page has a motion keypad: Power on / off, Reset, a target with *Move to* (absolute) and *Move by* (relative), Home, Stop.

## Lesson
`/mca demo servo` (lesson 14, also `lad`): Power, Home on a Hall sensor, 0 / 90 / 180 / 270 degrees from the HMI, a jammed shaft faults. See `TUTORIALS.md`.

## Tests
`ServoLogicTest` (JUnit, against a plant with the drive's ramps and lag: moves reach the window with no overshoot beyond it for fast and slow speed updates, override, hold, the following
error of a seized shaft and its reset, no encoder, homing on a switch / without a switch / timeout, velocity and stop), `DemoTests` (lesson 14: homing, four targets, a seized shaft).
