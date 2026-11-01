package com.jambonbeurre78.automation.cabinet;

/**
 * The modules that go on the rails of a cabinet. Each draws current from the power supplies of the cabinet (24 V
 * backplane): without enough supply the controller faults. Cards open channels in their order on the rails: the first
 * DI-8 gives I0..I7, the second I8..I15; same for DO-8 (Q) and variable speed drives (D0, D1...). VFD is the legacy drive card (still working); NET is the network card.
 */
public enum ModuleKind {
    PSU("psu", 0, 10),
    CPU("cpu", 2, 0),
    DI8("di8", 1, 0),
    DO8("do8", 1, 0),
    VFD("vfd", 3, 0),
    AI4("ai4", 1, 0),
    AQ4("aq4", 1, 0),
    /** Network card: the drives on the bus, as cyclic words (4 per card, 2 cards). */
    NET("net", 1, 0),
    /** High speed counter card: 4 counter channels (encoders, Hall sensors) as slots of the same cyclic words as the network card. */
    HSC("hsc", 1, 0);

    public final String id;
    /** Current drawn on the backplane, in amperes. */
    public final int draw;
    /** Current a power supply gives. */
    public final int supply;

    ModuleKind(String id, int draw, int supply) {
        this.id = id;
        this.draw = draw;
        this.supply = supply;
    }
}
