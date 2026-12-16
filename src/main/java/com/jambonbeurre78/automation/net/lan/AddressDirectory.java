package com.jambonbeurre78.automation.net.lan;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The address book of one world: every networked device has an id (its MAC derives from it) and an address. By default the
 * address is automatic (taken from a pool, kept for ever); a player may set a fixed one. Two devices never share an address:
 * a fixed address wins over an automatic one (which moves), and a second fixed request for the same address is refused with
 * {@link Result#DUPLICATE}. A device that shows up already holding a fixed address somebody else has is flagged
 * ({@link Entry#conflict}) and can not be reached by address until one of them changes. Pure Java (no Minecraft), unit tested.
 */
public final class AddressDirectory {
    public enum Result { OK, INVALID, DUPLICATE }

    public static final class Entry {
        public final UUID id;
        public String kind;
        /** The address in use (automatic or fixed); null while {@link #conflict}. */
        @Nullable public Ip4 ip;
        public boolean fixed;
        /** The device whose fixed address this one asked for as well: this one has no usable address. */
        @Nullable public UUID conflict;
        /** The fixed address the device asked for (and could not have while {@link #conflict}). */
        @Nullable public Ip4 wanted;
        /** Where it last was (dimension id + block position): lets the directory forget devices that are gone. */
        public String dim = "";
        public long pos;
        /** Server tick of the last time the device itself vouched for this entry (not saved). */
        public long seen;

        Entry(UUID id, String kind) {
            this.id = id;
            this.kind = kind;
        }

        public long mac() {
            return Mac.of(id);
        }
    }

    private final Map<UUID, Entry> byId = new LinkedHashMap<>();
    private final Map<Ip4, UUID> byIp = new HashMap<>();
    private int cursor;

    public int size() {
        return byId.size();
    }

    @Nullable
    public Entry get(UUID id) {
        return byId.get(id);
    }

    /** The device that answers to this address (never one in conflict). */
    @Nullable
    public Entry byIp(Ip4 ip) {
        UUID id = byIp.get(ip);
        return id == null ? null : byId.get(id);
    }

    public List<Entry> all() {
        return new ArrayList<>(byId.values());
    }

    /** A device appears (or comes back): gets the entry it had, or a new one with an automatic address. */
    public Entry register(UUID id, String kind) {
        Entry e = byId.get(id);
        if (e != null) {
            e.kind = kind;
            return e;
        }
        e = new Entry(id, kind);
        byId.put(id, e);
        assignAuto(e);
        return e;
    }

    /** A device comes back from its own save holding a fixed address (or none). A fixed address already taken leaves it in conflict. */
    public Entry register(UUID id, String kind, @Nullable Ip4 fixed) {
        Entry e = register(id, kind);
        if (fixed != null && (!fixed.equals(e.ip) || !e.fixed)) {
            if (set(e, fixed) == Result.DUPLICATE) {
                release(e);
                e.fixed = true;
                e.wanted = fixed;
                e.conflict = byIp.get(fixed);
            }
        } else if (fixed == null && (e.fixed || e.conflict != null)) clearFixed(id);
        return e;
    }

    /** Fixes the address of a device (an edit). DUPLICATE (and nothing changes) if another device has it fixed already. */
    public Result setFixed(UUID id, Ip4 ip) {
        Entry e = byId.get(id);
        if (e == null) return Result.INVALID;
        Result r = set(e, ip);
        if (r == Result.OK) retryConflicts();   // the address this device left may be what another one waits for
        return r;
    }

    private Result set(Entry e, Ip4 ip) {
        if (!ip.usable()) return Result.INVALID;
        UUID holder = byIp.get(ip);
        Entry h = holder == null ? null : byId.get(holder);
        if (h != null && h != e && h.fixed) return Result.DUPLICATE;
        release(e);
        e.conflict = null;
        e.wanted = null;
        e.fixed = true;
        if (h != null && h != e) {   // an automatic address in the way moves out
            byIp.remove(ip);
            h.ip = null;
            assignAuto(h);
        }
        e.ip = ip;
        byIp.put(ip, e.id);
        return Result.OK;
    }

    /** Back to an automatic address. */
    public void clearFixed(UUID id) {
        Entry e = byId.get(id);
        if (e == null || !e.fixed && e.conflict == null) return;
        release(e);
        e.fixed = false;
        e.conflict = null;
        e.wanted = null;
        assignAuto(e);
        retryConflicts();
    }

    /** The device is gone for good. */
    public void remove(UUID id) {
        Entry e = byId.remove(id);
        if (e == null) return;
        release(e);
        retryConflicts();
    }

    /** A device that was in conflict gets its address as soon as the other one lets it go. */
    private void retryConflicts() {
        for (Entry o : byId.values())
            if (o.conflict != null && o.wanted != null && set(o, o.wanted) == Result.DUPLICATE) {
                o.conflict = byIp.get(o.wanted);
            }
    }

    private void release(Entry e) {
        if (e.ip != null && e.id.equals(byIp.get(e.ip))) byIp.remove(e.ip);
        e.ip = null;
    }

    private void assignAuto(Entry e) {
        for (int i = 0; i < Ip4.POOL_SIZE; i++) {
            Ip4 ip = Ip4.pool(cursor);
            cursor = (cursor + 1) % Ip4.POOL_SIZE;
            if (ip != null && !byIp.containsKey(ip)) {
                e.ip = ip;
                e.fixed = false;
                byIp.put(ip, e.id);
                return;
            }
        }
        e.ip = null;   // pool exhausted (65 000 devices): no address
    }

    /** Whether another device already uses this address (fixed or not). */
    public boolean taken(Ip4 ip, @Nullable UUID except) {
        UUID h = byIp.get(ip);
        return h != null && !h.equals(except);
    }

    // ---- save / load (the SavedData wrapper turns these into NBT)
    public int cursor() { return cursor; }

    public void setCursor(int c) { cursor = Math.floorMod(c, Ip4.POOL_SIZE); }

    /** Restores an entry as saved. */
    public void restore(UUID id, String kind, @Nullable Ip4 ip, boolean fixed, String dim, long pos) {
        Entry e = new Entry(id, kind);
        e.fixed = fixed;
        e.dim = dim;
        e.pos = pos;
        byId.put(id, e);
        if (ip != null && !byIp.containsKey(ip)) {
            e.ip = ip;
            byIp.put(ip, id);
        } else if (ip != null) {
            e.fixed = false;
            assignAuto(e);
        } else assignAuto(e);
    }
}
