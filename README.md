# Nordlogix Automation (working name)

Industrial PLC mod for Minecraft (NeoForge 1.21.1), inspired by Siemens S7 and Rockwell ControlLogix: rack, power supply,
CPU, I/O cards, ladder programming, RUN/STOP with online view, public tag API, optional CC:Tweaked integration.

Playable prototype (0.6.0-proto): modular cabinet sections, rack hardware (power supply, CPU, DI / DQ cards,
variable speed drives), redstone I/O modules, motor terminals (Create speed, optional),
field cables carrying power + I/O + bus, wireless modems, FE-powered cabinets, engineering laptop with NX Studio
(TIA-like: project tree, LAD / FBD gates, tag table, device view, compile / download / upload, online monitoring),
AE2-style thin / dense cables in 16 colours, and project files an AI assistant can write (`docs/AI_PROGRAMMING.md`), simple-mode ladder editor with
online view. Numeric words, comparisons, calculations and a ComputerCraft bridge to any peripheral (`docs/COMPUTERCRAFT.md`). How to test: `docs/TEST_GUIDE.md` (`/mca demo traffic_light|conveyor|mdg_motors` builds ready installations). Build: `./gradlew build`; tests: `./gradlew runGameTestServer`.

Concept: `docs/CONCEPT.md` (game design: cabinet, hardware, tags, engineering station, cooling, Create links) and `docs/AVIS_CONCEPT.md` (review), both in French.

## Preview (concept, nothing in game yet)

`preview/`: block renders (cabinet closed / open, air conditioner, air / water exchanger, engineering station, remote I/O
island, Redwell rack, a full installation), `architecture.png` (power, FieldNet bus, redstone, CC, Create links, cooling
water), GUI mockups (`gui_cabinet.png`, `gui_ide.png`, `gui_grafcet.png`). Made by `tools/preview/` (the 3D renders reuse
the voxel pipeline of Mekanism Diesel Generators, `pack/src`).
