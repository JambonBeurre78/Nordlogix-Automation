package com.jambonbeurre78.automation.drive;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The network card's view of the drives on the bus: each drive gets a slot (device number - 1) of the card(s). Words per slot:
 * %QW(8+2k) control word, %QW(8+2k+1) setpoint word; %IW(8+3k) status word, %IW(8+3k+1) actual speed (rpm), %IW(8+3k+2)
 * current (FE/t). {@link #FIRST_WORD} is where the cyclic data starts, after the 8 analog channels.
 */
public final class DriveBus {
    private DriveBus() {}

    public static final int FIRST_WORD = 8, SLOTS_PER_CARD = 4, MAX_CARDS = 2, MAX_SLOTS = SLOTS_PER_CARD * MAX_CARDS;

    public static int qwControl(int slot) { return FIRST_WORD + 2 * slot; }

    public static int qwSetpoint(int slot) { return FIRST_WORD + 2 * slot + 1; }

    public static int iwStatus(int slot) { return FIRST_WORD + 3 * slot; }

    public static int iwSpeed(int slot) { return FIRST_WORD + 3 * slot + 1; }

    public static int iwCurrent(int slot) { return FIRST_WORD + 3 * slot + 2; }

    /** The drive of each slot (null = empty): configured device numbers first (the first by position wins a number), then the others in order. */
    public static <D extends DriveBlockEntity> List<D> assign(List<D> drives, int slots) {
        List<D> sorted = new ArrayList<>(drives);
        sorted.sort(Comparator.comparing(DriveBlockEntity::getBlockPos));
        List<D> map = new ArrayList<>();
        for (int i = 0; i < slots; i++) map.add(null);
        for (D d : sorted) {
            int a = d.cfg.address;
            if (a >= 1 && a <= slots && map.get(a - 1) == null) map.set(a - 1, d);
        }
        for (D d : sorted) {
            if (map.contains(d) || d.cfg.address != 0) continue;
            int free = map.indexOf(null);
            if (free >= 0) map.set(free, d);
        }
        return map;
    }
}
