# Nordlogix Automation 1.0.2

Bug fix release. Saves, projects and drives of 1.0.1 load unchanged.

## Fixes

- **Network coupler fail-safe after a reload.** A motor commanded through a coupler keeps its speed if the world is killed or reloaded before the coupler could send the 0. The coupler now saves the live commands it sent and, when the PLC does not send them again within 5 s of a load, takes them back to 0. Every coupler is also watched from the server tick (no dependence on AE2 ticking a grid that lost power). Game test with a real MDG motor: PLC stop, cable cut, coupler removed, cable block broken, cabinet broken, reload.
- **HMI text no longer goes outside the screen.** Elements made for a bigger wall are cut to a smaller panel, the panel face clips what it draws, and the automatic overview fits or wraps its texts (PLC chips, plant list, hints) for any size from 1 to 8 blocks.
- **Drives** refresh the speed on an MDG motor every second (so an MDG-side watchdog for unrefreshed remote speeds is safe).

## Other

- New `docs/QUICKSTART.md` (en + fr): power a PLC, link the HMI, command a motor or two generators.
- Wording: part numbers, "Portal view", "Field PG", "SCL" and the AI assistant name removed from the texts; credit to Sea_Kerman for the network coupler.
- Game tests: real-MDG link loss and drive scenarios (tick-by-tick setpoint, low / high, reversal, weak supply, two drives on one motor: the last writer wins).
