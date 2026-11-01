# The tag table and its data types (NX Studio 0.31)

Idea of the TIA-style tag table: Ratrix1234 (Discord). French version: `TAG_TABLE_fr.md`.

The tag table (project tree, *PLC tags*) works like the TIA Portal one: **Name, Data type, Address, Monitor, Retain, Comment**.

## Data types and addresses

| Data type | Address | Cell |
|---|---|---|
| Bool | `%I0.1` `%Q0.1` `%M0.1` (also `%IX0.1`, `%T3`, `%C1`, `%D0`, `%S0`) | one bit |
| Byte | `%IB0` `%QB0` `%MB0` (0..3) | 8 bits of the area (`%MB1` = `%M1.0`..`%M1.7`) |
| Word, Int, UInt, Char | `%IW3` `%QW3` `%MW3` | a word cell, 16 bit view |
| DWord, DInt, UDInt, Real, Time | `%ID3` `%QD3` `%MD3` | the same word cell, 32 bit view |

The address field is **checked against the type** ("%MW3" is refused for a Real, "%MB4" does not exist). Changing the type to another size moves
the tag to the **next free address** of that size in the same area family (I, Q, M). Date, String and LReal are not offered: the cells are floats
(a DInt keeps 24 bits exactly, a Time is milliseconds up to 4.6 hours).

A tag that overlaps another one (a Byte tag `%MB0` and the Bool tag `%M0.3`) shows its address in red with the warning in the tooltip and the status line.
Old projects load unchanged: a tag without type is Bool on a bit, Real on a word cell.

## Where the type is used

- **Structured Text** sees the tag with its type: an `Int` tag wraps at 16 bits, a `Byte` tag is the 8 bits, a `Real` tag is a float. Putting a DInt into a REAL needs
  `DINT_TO_REAL`; the error says so. Output pins bound to an address (`OUT => %QW8`) take the float view.
- **LAD / FBD**: the operand picker of a contact or a coil lists only Bool tags, the pin picker lists tags by pin type (BOOL pins: bits; others: values) and says
  "its data type does not fit here" when you type the name of a tag that does not fit.
- **Monitoring**: the Monitor column and the HMI / SCADA views show the value by type (`12.50`, `T#1m30s`, `16#00FF`, `'A'`). HMI value fields read the tag type.
- **Retain**: a retentive M bit or MW word keeps its value through *RUN cold*.
- Project files (`.nxs.json`) store `"type"` and `"retain"` per tag.

## Keyboard and mouse

Click the name, address or comment to type; **Tab** goes name > data type list > address > comment > next row; Enter confirms, Esc cancels. In the type list:
arrows, first letter, Enter. Up / Down select a row, Enter or F2 renames it, Insert adds a tag, Delete removes it, Ctrl+F filters. Click a column header to sort
(again to reverse). The mouse wheel only scrolls the table; to write a value online, click it and type (`12`, `16#FF`, `T#5s`).
The add row creates a tag of the chosen data type in an area: `IW`, `QW` (analog) are there for hand-made analog tags.
