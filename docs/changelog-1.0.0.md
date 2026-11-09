# Nordlogix Automation 1.0.0

First public release. Nordlogix Automation adds industrial PLC cabinets to Minecraft: program them in ladder (LAD), function block diagram (FBD) or structured text (ST) with the in-game NX Studio, and wire the whole plant over the AE2 (ME) network, which acts as the bus.

## Features

- **PLC cabinets**: modular sections with power supply, CPU, digital and analog I/O cards and variable speed drives. FE powered, RUN / STOP, faults, restart after power loss.
- **Programming**: LAD, FBD and ST with identical behaviour, a typed tag table (Bool to Real, Time, Char), timers, counters, live monitoring, HMI panels and a laptop for project download.
- **I/O parts**: field modules for digital and analog input and output, patch cabinet and network couplers, all nodes of the ME network.
- **Sensors**: sensor blocks, encoders and a high speed counter card, with servo position control (MC_ blocks).
- **Digital input / output and stock reader**: network adapter style parts to read redstone, levels and inventory contents.
- **Network adapter**: connects machines and cables to the ME bus.
- **Robots RA-6 and RA-12**: robot arms with a teach pendant, taught points, a graphical sequence editor, a six axis wrist and PLC control, for machine tending, sorting and palletizing.
- **CC:Tweaked**: cabinets are peripherals, so a computer can read and command any machine it can see.
- **Mekanism Diesel Generators**: read and drive its engines and machines from the PLC.
- **Tutorials**: `/mca demo` lessons and showcase factories, Jade tooltips, English and French.

## Requirements

- Minecraft 1.21.1, NeoForge 21.1.194 or newer
- Applied Energistics 2 (required)
- Optional: Create, Mekanism, Mekanism Diesel Generators, CC:Tweaked, Jade
