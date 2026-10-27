package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.hmi.HmiConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/** The HMI screens of the refinery demo, as an operator would draw them in the HMI editor. */
final class DemoHmi {
    private DemoHmi() {}

    static final int GREEN = 0xFF3DBE5A, RED = 0xFFE04040, BLUE = 0xFF4AA3E0, ORANGE = 0xFFE0A030, INK = 0xFF1E2A35, GREY = 0xFF7D8892;

    static CompoundTag e(ListTag es, int type, int x, int y, int w, int h, String text, String tag) {
        CompoundTag c = HmiConfig.element(type, x, y);
        c.putInt("W", w);
        c.putInt("H", h);
        c.putString("S", text);
        c.putString("G", tag);
        es.add(c);
        return c;
    }

    static ListTag screen(ListTag screens, String name) {
        CompoundTag s = new CompoundTag();
        s.putString("N", name);
        ListTag es = new ListTag();
        s.put("E", es);
        screens.add(s);
        return es;
    }

    /** The control room wall, 4 x 3 panels (256 x 192 px): crude unit, conversion, alarms. */
    static CompoundTag controlRoom() {
        ListTag screens = new ListTag();
        // 1. crude unit
        ListTag a = screen(screens, "Crude unit");
        e(a, HmiConfig.LABEL, 6, 15, 100, 9, "CRUDE UNIT  (PLC CRUDE)", "").putInt("C", INK);
        e(a, HmiConfig.BUTTON, 6, 27, 46, 16, "Start", "CRUDE.HMI_Start").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 56, 27, 46, 16, "Stop", "CRUDE.HMI_Stop").putInt("C", RED);
        e(a, HmiConfig.LAMP, 6, 47, 96, 9, "Plant run", "CRUDE.Plant_Run").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 6, 58, 96, 9, "Unit at full rate", "CRUDE.Unit_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 6, 69, 96, 9, "Alarm", "CRUDE.Alarm").putInt("C", RED);
        e(a, HmiConfig.LABEL, 6, 82, 40, 8, "Step", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 50, 80, 52, 12, "", "CRUDE.Step");
        e(a, HmiConfig.LABEL, 6, 96, 40, 8, "Desalted", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 50, 94, 52, 12, "mB", "CRUDE.Crude_Total");
        // product tanks
        e(a, HmiConfig.LABEL, 6, 111, 100, 8, "Product tanks  %", "").putInt("C", GREY);
        String[] tanks = {"T_KERO", "T_HEAVY", "T_GASO", "T_SLUDGE", "T_DIESEL"};
        String[] short_ = {"KER", "HFO", "GAS", "SLG", "DSL"};
        for (int i = 0; i < 5; i++) {
            e(a, HmiConfig.BAR, 8 + i * 19, 121, 14, 44, "", tanks[i] + ".TANK_LVL").putInt("C", i == 4 ? ORANGE : BLUE);
            e(a, HmiConfig.LABEL, 7 + i * 19, 167, 18, 7, short_[i], "").putInt("C", INK);
        }
        // machines and the diesel trend
        String[] units = {"SEP", "FURNACE", "COLUMN", "GEN", "GEN_2"};
        for (int i = 0; i < units.length; i++) e(a, HmiConfig.UNIT, 112, 15 + i * 21, 138, 19, "", units[i]);
        e(a, HmiConfig.TREND, 112, 122, 138, 40, "Diesel day tank %", "T_DIESEL.TANK_LVL").putInt("C", ORANGE);
        e(a, HmiConfig.NAV, 112, 165, 66, 14, "Conversion", "").putInt("K", 1);
        e(a, HmiConfig.NAV, 184, 165, 66, 14, "Alarms", "").putInt("K", 2);
        // 2. conversion
        ListTag b = screen(screens, "Conversion");
        e(b, HmiConfig.LABEL, 6, 15, 120, 9, "CONVERSION  (PLC CONV)", "").putInt("C", INK);
        e(b, HmiConfig.LAMP, 6, 28, 100, 9, "Permit (crude)", "CONV.Permit").putInt("C", GREEN);
        e(b, HmiConfig.LAMP, 6, 39, 100, 9, "Running", "CONV.Running").putInt("C", GREEN);
        e(b, HmiConfig.LAMP, 6, 50, 100, 9, "Load shedding", "CONV.Load_Shed").putInt("C", ORANGE);
        e(b, HmiConfig.LABEL, 6, 64, 50, 8, "Diesel made", "").putInt("C", GREY);
        e(b, HmiConfig.VALUE, 58, 62, 48, 12, "mB", "CONV.Diesel_Made");
        e(b, HmiConfig.LABEL, 6, 78, 50, 8, "Gasoline", "").putInt("C", GREY);
        e(b, HmiConfig.VALUE, 58, 76, 48, 12, "mB", "CONV.Gasoline_Made");
        e(b, HmiConfig.LABEL, 6, 92, 50, 8, "Gen load", "").putInt("C", GREY);
        e(b, HmiConfig.VALUE, 58, 90, 48, 12, "%", "CONV.Gen_Load");
        e(b, HmiConfig.TREND, 6, 108, 100, 54, "Gen load %", "CONV.Gen_Load").putInt("C", GREEN);
        String[] conv = {"VAC", "COKER", "HDT", "REFORMER", "COMP", "CLAUS", "BLEND", "FCC"};
        for (int i = 0; i < conv.length; i++) e(b, HmiConfig.UNIT, 112 + (i % 2) * 70, 15 + (i / 2) * 26, 66, 23, "", conv[i]);
        e(b, HmiConfig.NAV, 112, 165, 66, 14, "Crude unit", "").putInt("K", 0);
        e(b, HmiConfig.NAV, 184, 165, 66, 14, "Alarms", "").putInt("K", 2);
        // 3. alarms
        ListTag c = screen(screens, "Alarms");
        e(c, HmiConfig.ALARMS, 6, 16, 244, 140, "Alarm log (both PLCs)", "");
        e(c, HmiConfig.NAV, 6, 165, 80, 14, "Crude unit", "").putInt("K", 0);
        e(c, HmiConfig.NAV, 92, 165, 80, 14, "Conversion", "").putInt("K", 1);
        CompoundTag t = new CompoundTag();
        t.put("Screens", screens);
        return HmiConfig.sanitize(t);
    }

    /** A local panel by the desalter, 2 x 2 panels (128 x 128 px). */
    static CompoundTag desalter() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Desalter SEP");
        e(a, HmiConfig.UNIT, 4, 15, 120, 20, "Desalter", "SEP");
        e(a, HmiConfig.BAR, 4, 40, 16, 60, "", "SEP.CRUDE_LVL").putInt("C", 0xFF8A6A3A);
        e(a, HmiConfig.LABEL, 2, 102, 22, 8, "Crude", "").putInt("C", INK);
        e(a, HmiConfig.LABEL, 26, 40, 40, 8, "Rate", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 64, 38, 60, 12, "mB/t", "SEP.RATE");
        e(a, HmiConfig.LAMP, 26, 54, 98, 9, "No crude", "CRUDE.AL_NoCrude").putInt("C", RED);
        e(a, HmiConfig.LAMP, 26, 65, 98, 9, "Motor trip", "CRUDE.AL_MotorTrip").putInt("C", RED);
        e(a, HmiConfig.TREND, 26, 78, 98, 36, "Crude %", "SEP.CRUDE_LVL").putInt("C", 0xFF8A6A3A);
        CompoundTag t = new CompoundTag();
        t.put("Screens", screens);
        return HmiConfig.sanitize(t);
    }

    private static CompoundTag finish(ListTag screens) {
        CompoundTag t = new CompoundTag();
        t.put("Screens", screens);
        return HmiConfig.sanitize(t);
    }

    /** Lesson 2 (counter), 3 x 2 panels: count, set point, lamps and the same three buttons as the real ones. */
    static CompoundTag counter() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Batch counter");
        e(a, HmiConfig.LABEL, 6, 15, 150, 9, "BATCH COUNTER  (block COUNT_BATCH)", "").putInt("C", INK);
        e(a, HmiConfig.LABEL, 6, 32, 40, 8, "Count", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 50, 30, 56, 12, "parts", "Count");
        CompoundTag t = e(a, HmiConfig.LABEL, 6, 48, 40, 8, "Target", "");
        t.putInt("C", GREY);
        CompoundTag sp = e(a, HmiConfig.SETPOINT, 50, 46, 56, 14, "parts", "Target");
        sp.putFloat("A", 1);
        sp.putFloat("B", 20);
        e(a, HmiConfig.LAMP, 6, 66, 100, 9, "Batch done", "Batch_Done").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 6, 77, 100, 9, "Filling", "Filling").putInt("C", RED);
        CompoundTag bar = e(a, HmiConfig.BAR, 150, 28, 16, 58, "", "Count");
        bar.putInt("C", BLUE);
        bar.putFloat("A", 0);
        bar.putFloat("B", 20);
        e(a, HmiConfig.LABEL, 130, 88, 56, 7, "0 .. 20 parts", "").putInt("C", GREY);
        e(a, HmiConfig.BUTTON, 6, 100, 56, 16, "+1 part", "HMI_Part").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 68, 100, 56, 16, "-1 part", "HMI_Remove").putInt("C", ORANGE);
        e(a, HmiConfig.BUTTON, 130, 100, 56, 16, "Reset", "HMI_Reset").putInt("C", RED);
        return finish(screens);
    }

    /** Lesson 4 (analog), 3 x 2 panels: the scaled level as a bar, a number, a trend and the alarm. */
    static CompoundTag analog() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Level monitor");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "LEVEL MONITOR  (block SCALE)", "").putInt("C", INK);
        e(a, HmiConfig.BAR, 6, 28, 18, 92, "", "Level_Pct").putInt("C", BLUE);
        e(a, HmiConfig.LABEL, 32, 30, 30, 8, "Level", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 66, 28, 58, 12, "%", "Level_Pct");
        e(a, HmiConfig.LABEL, 32, 45, 30, 8, "Raw", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 66, 43, 58, 12, "of 15", "Hopper_Raw");
        e(a, HmiConfig.LAMP, 32, 60, 150, 9, "High alarm  (above 80 %)", "High_Alarm").putInt("C", RED);
        e(a, HmiConfig.LAMP, 32, 71, 150, 9, "Source: daylight sensor", "Use_Sun").putInt("C", ORANGE);
        e(a, HmiConfig.TREND, 32, 84, 154, 38, "Level %", "Level_Pct").putInt("C", GREEN);
        return finish(screens);
    }

    /** Lesson 6 (drive on the NET card), 3 x 2 panels. */
    static CompoundTag drive() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Drive 1");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "DRIVE 1  (VF-2 on the NET card)", "").putInt("C", INK);
        e(a, HmiConfig.BUTTON, 6, 28, 44, 16, "Start", "HMI_Start").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 54, 28, 44, 16, "Stop", "HMI_Stop").putInt("C", RED);
        e(a, HmiConfig.BUTTON, 102, 28, 44, 16, "Reset", "HMI_Reset").putInt("C", ORANGE);
        CompoundTag rev = e(a, HmiConfig.BUTTON, 150, 28, 38, 16, "Rev", "HMI_Reverse");
        rev.putInt("C", BLUE);
        rev.putInt("M", HmiConfig.TOGGLE);
        e(a, HmiConfig.LABEL, 6, 52, 40, 8, "Preset", "").putInt("C", GREY);
        CompoundTag sp = e(a, HmiConfig.SETPOINT, 46, 50, 52, 14, "P", "HMI_Preset");
        sp.putFloat("A", 0);
        sp.putFloat("B", 15);
        e(a, HmiConfig.LABEL, 6, 70, 40, 8, "Speed", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 68, 52, 12, "rpm", "Speed_Rpm");
        e(a, HmiConfig.LAMP, 106, 50, 80, 9, "Running", "Drv_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 106, 61, 80, 9, "At speed", "At_Speed").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 106, 72, 80, 9, "Fault", "Drv_Fault").putInt("C", RED);
        e(a, HmiConfig.LAMP, 106, 83, 80, 9, "Braking", "Drv_Braking").putInt("C", ORANGE);
        e(a, HmiConfig.TREND, 6, 88, 94, 34, "Speed rpm", "Speed_Rpm").putInt("C", GREEN);
        return finish(screens);
    }

    /** Lesson 7 (robot on the NET card), 3 x 2 panels. */
    static CompoundTag robot() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Robot 1");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "ROBOT 1  (RA-6 on the NET card)", "").putInt("C", INK);
        e(a, HmiConfig.BUTTON, 6, 28, 44, 16, "Start", "HMI_Start").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 54, 28, 44, 16, "Stop", "HMI_Stop").putInt("C", RED);
        e(a, HmiConfig.BUTTON, 102, 28, 44, 16, "Reset", "HMI_Reset").putInt("C", ORANGE);
        e(a, HmiConfig.LABEL, 6, 52, 40, 8, "Step", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 50, 52, 12, "of 5", "Step_No");
        e(a, HmiConfig.LABEL, 6, 70, 40, 8, "Ingots", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 68, 52, 12, "done", "Parts");
        e(a, HmiConfig.LAMP, 106, 50, 80, 9, "Running", "Rob_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 106, 61, 80, 9, "Waiting", "Rob_Waiting").putInt("C", ORANGE);
        e(a, HmiConfig.LAMP, 106, 72, 80, 9, "Holding", "Rob_Holding").putInt("C", BLUE);
        e(a, HmiConfig.LAMP, 106, 83, 80, 9, "Fault", "Rob_Fault").putInt("C", RED);
        e(a, HmiConfig.TREND, 6, 88, 94, 34, "Ingots", "Parts").putInt("C", GREEN);
        return finish(screens);
    }
}
