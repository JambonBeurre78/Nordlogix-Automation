package com.jambonbeurre78.automation.client;

import net.minecraft.network.chat.Component;

/** Translated text as a plain string, for the screens that draw strings: ui.mcautomation.&lt;key&gt; in the lang files. */
final class Tx {
    private Tx() {}

    static String t(String key, Object... args) {
        return Component.translatable("ui.mcautomation." + key, args).getString();
    }

    /** An ST error as the player reads it: "line 3:5: ..." with the message in the game language. */
    static String st(com.jambonbeurre78.automation.iec.StError e) {
        return (e.line > 0 ? t("st.line", e.line, e.col) : "") + stMsg(e.key, e.args);
    }

    /** The runtime fault saved in a controller's block state (Plc.saveState): translated, else the English text. */
    static String stFault(net.minecraft.nbt.CompoundTag c) {
        if (!c.contains("FaultKey")) return c.getString("Fault");
        var list = c.getList("FaultArgs", net.minecraft.nbt.Tag.TAG_STRING);
        Object[] a = new Object[list.size()];
        for (int i = 0; i < a.length; i++) a[i] = list.getString(i);
        return (c.getInt("FaultLine") > 0 ? t("st.line", c.getInt("FaultLine"), c.getInt("FaultCol")) : "") + stMsg(c.getString("FaultKey"), a);
    }

    private static String stMsg(String key, Object[] args) {
        Object[] a = new Object[args.length];
        for (int i = 0; i < a.length; i++)
            a[i] = args[i] instanceof com.jambonbeurre78.automation.iec.StError.Msg m ? stMsg(m.key(), m.args()) : args[i];
        return Component.translatable("st.mcautomation." + key, a).getString();
    }
}
