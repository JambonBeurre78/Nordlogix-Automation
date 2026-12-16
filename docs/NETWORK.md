# Network level 1: addresses, tunnel and remote tags

Optional (config `serverconfig/mcautomation-server.toml`, section `[network]`, `enabled = true`). Off, or never touched: the mod behaves as before
(`PLC_n` names, `#shared` tags, no extra data in saves). Level 1 is "functional": no DHCP, routing, VLAN, WLAN or Modbus, no frames.

## What it gives

- **Address per device** (PLC cabinets and patch cabinets): a stable MAC (derived from a persistent id) and an IPv4 style address, automatic
  (10.77.x.y, invisible unless you open the *Network* page) or fixed by you. One address book per world; a second device can not take a fixed address
  (clear message), a device loaded with an address already used is flagged *conflict* and has no address until one of them changes. Copying a block entity
  (structure, clone) gives the copy its own id.
- **Tunnel**: two patch cabinets whose upper halves are on the same ME network are linked. The sub-networks below stay separate AE2 grids; only data crosses.
  The tunnel is up while the ME network is powered and booted. Up to 4 hops.
- **Remote tags** from programs (Structured Text): `FILL.Level_R`, `PLC_2.Pump`, `IP_10_77_0_3.Setpoint_R`.

## Using remote tags

1. In the producer PLC, mark the tag in its comment: `#shared` (others may read) or `#shared:rw` (they may also read and write; `M` and `MW` tags only).
   Without the marker the tag does not exist for the others.
2. In the consumer program, write `UNIT.Tag`:
   - UNIT: the PLC name (name tag / IDE rename), `PLC_k` (own network first, then the other networks nearest first), or `IP_a_b_c_d` (its address, dots as `_`).
   - `Tag` alone is BOOL (as before); `Tag_R` is the numeric value (REAL); `Tag_Q` is the quality (BOOL, TRUE = good); `LINK_Q` is the quality of the path to the PLC.
     Names ending in `_R` / `_Q` are reserved.
   - Writing: `UNIT.Setpoint_R := 7.5;` or `UNIT.Pump := TRUE;` (sent on change, and again every `resendTicks`).
3. Rights: a write needs `#shared:rw` and, if the target PLC is locked (config `lockNewPlcs` or locked by hand), that the writing PLC has the same owner or team.

## Failure is safe

Updates cross the tunnel with a latency (`tunnelLatencyTicks` per hop) and are refreshed every `refreshTicks`. The server handles at most
`messageBudgetPerTick` messages per tick (the others wait). If the ME network is unpowered or split, the remote PLC is stopped, the tag is not exported or
nothing answers for `timeoutTicks`, the quality is bad and the value follows `badQualityValue` (HOLD the last good value, or ZERO). A program that reads `Tag_Q`
can react. Nothing waits, loops or queues: one request and one write in flight per tag, `maxRemoteTagsPerPlc` tags per PLC, idle tags are dropped.
No work at all while no program uses a remote tag.

## IDE (engineering laptop)

- Device configuration: *Network address* field (click, type `10.77.0.20`, Enter; empty = automatic) and the MAC.
- *Network* page: every PLC and patch cabinet in reach (name, address, MAC, state, network number, `>` = across a tunnel, `!` = tunnel down), click an address to
  fix it; below, the remote tags the selected PLC uses with their quality. Opening the page gives the listed devices their address.

## Worked example: two PLC cabinets, two patch cabinets, an ME node

```
[cabinet B]-[patch 2]  (upper halves)  cable - ME interface - energy source - cable  [patch 1]-[cabinet A]
```
Each patch cabinet faces its cabinet (its front touches the cabinet; the cable meets its back/top, upper half). Power both cabinets (FE).
In A: tag `Level` (`%MW0`) with comment `#shared`, tag `Setpoint` (`%MW1`) with comment `#shared:rw`; rename A to `FILL`.
In B (ST):
```
VAR lvl : REAL; ok : BOOL; END_VAR
lvl := FILL.Level_R;        ok := FILL.Level_Q;
IF ok THEN FILL.Setpoint_R := lvl * 0.5; END_IF
```
Cut the energy source: `ok` goes FALSE and `lvl` holds. This is the game test `tagsCrossThePatchCabinetTunnel`.

## The patch cabinet, and what was wrong with the routing

A patch cabinet is two blocks high and has two sides that never touch: the **lower half** is the sub-network (front, sides, bottom: put the PLC cabinet against the front), the **upper half** is the ME
uplink (back and top: the ME cable goes there, e.g. a riser on top). A cable on the wrong half joins the wrong network. Two patch cabinets whose upper halves are on one ME network form a tunnel.

Bug found while testing the routing on a realistic ME network (controller, drive, interface, energy source; game tests `NetRoutingTests`, namespace `mcanet`): a program that named a remote PLC with a tag that looks like a machine
signal (`Running`, `Start`, `Run`, `Speed`, `State`...: the I/O list of a coupler) was compiled as a coupler access: `PUMP.Running := TRUE` was refused ("is a measure: read it, do not write it") and the types were those of a
machine. The compiler now also knows the names of the PLCs across the tunnels (`Plc.remoteNames`, from `NetTopology.remoteNames`, also in the laptop's IDE) and recompiles when a name appears or changes; `IP_` units were already safe.
The tunnel itself (patch cabinets, controller grid, build order, chains of two tunnels, reload from saves) is covered by `routingOnAControllerNetwork`, `routingWhateverTheBuildOrder`, `routingAcrossTwoTunnels` and `routingSurvivesAReload`.

## Demo

`/mca demo net_demo`: see `TUTORIALS.md` (four sub-networks, two ME networks, a machine and a robot cell, remote writes by address and by name). Chapter *Network demo* of the in-game manual.

## Network overview page (laptop IDE)

Tree of the engineering laptop: *Network overview*, next to *Network*. One page for every device of the network, instead of one PLC at a time.

- **Tree**: ME network(s) > sub-networks (the AE2 grid under each patch cabinet; the laptop's own one is sub-network 1, `>` hops away through the tunnels) > devices: PLCs, Redwell racks, patch cabinets, machining controllers (formed multiblocks, which talk through their network hatch), robots and drives on the NET cards. Devices the address book remembers but the network no longer reaches (chunk unloaded, no power, split off) are listed last as *out of reach*, with the time since they were last seen.
- **Per device**: name, address (auto or fixed) and MAC, sub-network and ME network, CPU model (`NX-1200`, `RX-1..3`), state (RUN, STOP, FAULT, tunnel up / down) and the fault reason, scan time, tags used / allowed by the CPU tier, position (dimension, coordinates, distance from the laptop), owner and lock.
- **Filters**: state (all / RUN / STOP / FAULT), ME network, sub-network (click the buttons to cycle, or click a sub-network header: *only this*), and a text search (name, address, MAC, CPU, owner, kind). They combine.
- **Actions** (only where the existing rules allow it): *Open* the tag table of a PLC of the laptop's own sub-network in the IDE (a PLC across a tunnel is opened from a laptop on its own sub-network); *Locate* (a column of particles above the device, only you see it, and a chat line with clickable coordinates that copy to the clipboard); *Run* / *Stop* a PLC in reach: the server applies the usual `PlcAccess.mayControl` rules (owner, team, operator, or not locked) and the hardware check.
- **Data**: the server builds a snapshot (at most 128 rows, `NetOverview.MAX_ROWS`; the page shows *list cut* when it is cut) when the page is opened and again every `network.pageRefreshTicks` (default 40, 10 to 1200) while it stays open; nothing is built while it is closed. The client only receives the rows; the actions send a row id, and the server looks the device up again in a fresh snapshot (the coordinates of the client are never used). Like the *Network* page, opening it gives the devices in reach their address.
- Code: `net/NetOverview` (rows, grouping, filters, encoding: pure, unit tested), `net/NetOverviewBuilder` (server snapshot), `station/LaptopBlockEntity` (`NET_OV_VIEW`, `NET_OV_ACT`), `client/LaptopScreen.drawNetOv`. Tests: `NetOverviewTest`, game test `netOverviewListsEveryDevice` (`/mca demo net_demo`).

## Not in level 1 (candidates for level 2)

DHCP, masks / gateways / routing, VLAN, WLAN, Modbus-style ports, drives / robots / couplers as addressed devices, producer/consumer declared in the tag table,
tunnel bandwidth per link, Jade display of addresses, numeric typing of `Tag` without `_R`.
