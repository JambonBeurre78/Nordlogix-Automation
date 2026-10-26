package com.jambonbeurre78.automation.security;

import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Who may run / stop / download to / edit a PLC. The owner is the player who placed the cabinet. A locked PLC obeys its
 * owner, the owner's team (scoreboard) and operators only; everybody else can still look at it. An unlocked PLC (the
 * default) is open to all, as it was before locks existed. Also a small per-player rate limit for the network payloads.
 */
public final class PlcAccess {
    private PlcAccess() {}

    /** Whether the player may command the PLC of this head cabinet. */
    public static boolean mayControl(SectionBlockEntity head, Player p) {
        if (!head.isLocked() || head.ownerId() == null) return true;
        if (head.ownerId().equals(p.getUUID())) return true;
        if (p.hasPermissions(2)) return true;
        var team = p.getTeam();
        if (team != null && p.getServer() != null) {
            var owner = p.getServer().getScoreboard().getPlayersTeam(head.ownerName());
            if (owner != null && owner.getName().equals(team.getName())) return true;
        }
        return false;
    }

    /** {@link #mayControl}, telling the player (action bar) why not. */
    public static boolean check(SectionBlockEntity head, Player p) {
        if (mayControl(head, p)) return true;
        p.displayClientMessage(Component.translatable("message.mcautomation.locked", head.ownerName()), true);
        return false;
    }

    private record Window(long start, int count) {}

    private static final Map<UUID, Map<String, Window>> WINDOWS = new HashMap<>();

    /** At most `limit` calls of `key` per player in `ticks` game ticks. */
    public static synchronized boolean rate(ServerPlayer p, String key, int limit, int ticks) {
        if (limit <= 0 || ticks <= 0) return true;
        long now = p.serverLevel().getGameTime();
        if (WINDOWS.size() > 512) WINDOWS.clear();
        Map<String, Window> m = WINDOWS.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        Window w = m.get(key);
        if (w == null || now - w.start >= ticks || now < w.start) {
            m.put(key, new Window(now, 1));
            return true;
        }
        if (w.count >= limit) return false;
        m.put(key, new Window(w.start, w.count + 1));
        return true;
    }

    /** Forgets the windows (tests). */
    public static synchronized void reset() {
        WINDOWS.clear();
    }
}
