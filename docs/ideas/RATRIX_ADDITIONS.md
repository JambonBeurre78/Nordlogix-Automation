# Nordlogix additions - ideas from Ratrix1234 (Discord, received 2026-11-01)

Verbatim text of his document (images not included). Status: ideas backlog; hand-wired cabinets are on hold (branch electrotech), sensors are next.

PORTABLE HMI

Working similiar to a map. You can walk around with it with a limited range that you can extend. You can quickly look down at it or right click to open a screen like one already in the mod.

It will have a hanger where you can place it down when you don’t need it

ELECTRICAL CABINETS, CIRCUITS, CONTROL PANELS

It all starts with the special automation workbench, you use it to craft the cabinets and electrical components like contactors, relays, timers, the plc modules that are already in the mod, wires etc. You pick what you need and it shows you what things you need. Similar to the one below:

After you place down the electrical cabinet you can shift + right click it to open the door. When you right click the door with a paper you can add an electrical scheme that you can use to design the wiring and show how the circuit is wired for other players.

When you hover on the rail while holding the electrical component it will show you how much space it will occupy. You right click to place it down and right click while holding a screwdriver to take it out. 

When you hover on a terminal with the screwdriver in hand it shows you what the terminal corresponds to: number and what its used for example NO/NC. The plc modules now also have the terminals so they can be used with other components.

When holding the screwdriver and wire in hand you can right click the terminal to start the wiring you pick another terminal and right click it to finish the wire.

The wire is in spools that have a durability and they don’t stack. The durability corresponds to the maximum length of it. The longer the wire more of the durability is used.

You can also add buttons, lights and small hmi screen on the cabinets door. 

To get the wire out of the cabinet you need to use the cable gland: 

Or heavy duty connector:

If you use the heavy duty connector the wire will work like the lead and you can detach them from the cabinet. Various sizes of them will give you the ability to connect only a set amount of wires. The more connections the more costly they are. To wire the circuit and the outside cables you can use the terminal block to make it tidier:

The control panels can be only used to wire the buttons, lights and the small hmi. It can be moved by picking it up but only when its disconnected from the cabinet. That’s where the heavy duty connectors will find their use.

When you use the cable gland the wire can be placed down on any side of the block, just like in the Create:power grid making you able to wire other things I will talk about later.

You need to craft the needed wire with correct cross-sectional area or the wire will break it can be stopped by using the correct breaker inside the cabinet. They will also have a set amount of strands. So you need to craft the wire with correct amount of strands if you want to use all terminals of the heavy duty connector.

I use the mm2 for the cross sectional area but someone might use the AVG you could pick which one you want inside the workbench.

The contacts of contactors and relays can weld themselves if you use too weak contact to turn on your motors or other appliances making them unable to turn off. The contactors and relays would have different coils inside them, for 24V from the power supply you already added or 230V. connecting wrong voltage would burn the coil.

HOME WIRING AND OTHER USEFULL THINGS

Using the ability to place down wires you can add lights, motion sensors, other types of sensors like capacitive, resistive or reflective. The sensors could be use to detect players or things on create conveyors. You could also wire the shutters and gates suggested by Abel Official™.

Linear and rotary encoders:

The linear encoder will work similar to create ganty making you able to read how much something on your contraption moved

The rotary encoder would have the create shaft on one end to read the rotations

To process the signal you need to use a HSC module inside the cabinet and HSC blocks inside the PLC program.

---

# Ideas from Abel Official (Discord, 2026-11-01)

1. Shutter: metal shutter opened by hand / redstone / control panel; status LED on the header box (off = no power, red = closed/locked, yellow = broken/low power, green = open/unlocked).
2. Gate: 3x3 / 4x4 / 5x5 / 6x6 titanium gate with hydraulics that can break down; hydraulics and cables exposed until covered by (breakable, replaceable) panels; opened only by control panel or redstone. Modules: window (visibility vs durability; with lockdown a shutter drops), lights (spotlights, MK2 colours), locks (more durability, slower), lockdown (alarms, redstone ignored, durability up, extra locks), keycard/button (local open/close, disabled in lockdown), lockdown MK2 (emergency overdrive: opens just enough to let players pass).
3. Monitor: multiblock screen connected to any machine, shows all its information.
4. Control panel: adds modules to blocks and gives full control of them (e.g. generator fans).
