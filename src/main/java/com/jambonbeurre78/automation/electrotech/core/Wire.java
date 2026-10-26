package com.jambonbeurre78.automation.electrotech.core;

/** One end of a wire: a terminal of a device in a host (a cabinet, identified by its packed position). */
public record Wire(long hostA, int compA, int termA, long hostB, int compB, int termB, int color) {
    public static final int BLUE = 0, RED = 1, BLACK = 2, EARTH = 3;
    public static final String[] COLOR_NAME = {"blue", "red", "black", "earth"};

    public boolean touches(long host, int comp, int term) {
        return hostA == host && compA == comp && termA == term || hostB == host && compB == comp && termB == term;
    }

    public boolean touchesComp(long host, int comp) {
        return hostA == host && compA == comp || hostB == host && compB == comp;
    }

    /** The same wire seen from the other end (equal wires compare equal whichever end they are written from). */
    public Wire flipped() {
        return new Wire(hostB, compB, termB, hostA, compA, termA, color);
    }

    public boolean same(Wire o) {
        return equals(o) || equals(o.flipped());
    }

    public static Wire of(long hostA, int compA, int termA, long hostB, int compB, int termB, int color) {
        // canonical order so that a wire is stored the same in both of its cabinets
        boolean swap = hostA > hostB || hostA == hostB && (compA > compB || compA == compB && termA > termB);
        return swap ? new Wire(hostB, compB, termB, hostA, compA, termA, color) : new Wire(hostA, compA, termA, hostB, compB, termB, color);
    }
}
