package com.jambonbeurre78.automation.net;

import com.jambonbeurre78.automation.net.lan.AddressDirectory;
import com.jambonbeurre78.automation.net.lan.AddressDirectory.Result;
import com.jambonbeurre78.automation.net.lan.Ip4;
import com.jambonbeurre78.automation.net.lan.Mac;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AddressDirectoryTest {
    private static UUID id(int n) { return new UUID(0x1234L, n); }

    @Test
    void ipParsing() {
        assertEquals("10.77.0.5", Ip4.parse("10.77.0.5").toString());
        assertEquals("192.168.1.20", Ip4.parse(" 192.168.1.20 ").toString());
        for (String bad : new String[]{null, "", "1.2.3", "1.2.3.4.5", "256.1.1.1", "1.2.3.0", "1.2.3.255", "0.1.2.3", "127.0.0.1", "224.0.0.1", "a.b.c.d", "1.2.3.-4", "1..2.3", "+1.2.3.4", "1.2.3.4444"})
            assertNull(Ip4.parse(bad), "should be refused: " + bad);
        assertEquals("IP_10_77_0_3", Ip4.parse("10.77.0.3").unit());
        assertEquals(Ip4.parse("10.77.0.3"), Ip4.parseUnit("ip_10_77_0_3"));
        assertNull(Ip4.parseUnit("PLC_1"));
        assertNull(Ip4.parseUnit("IP_10_77_0"));
    }

    @Test
    void poolIsUsableAndUnique() {
        Set<Ip4> seen = new HashSet<>();
        for (int i = 0; i < Ip4.POOL_SIZE; i++) {
            Ip4 ip = Ip4.pool(i);
            assertTrue(ip.usable(), ip.toString());
            assertTrue(seen.add(ip), "duplicate " + ip);
        }
        assertEquals("10.77.0.1", Ip4.pool(0).toString());
        assertEquals("10.77.1.1", Ip4.pool(254).toString());
        assertEquals("10.77.255.254", Ip4.pool(Ip4.POOL_SIZE - 1).toString());
        assertNull(Ip4.pool(Ip4.POOL_SIZE));
    }

    @Test
    void macIsStableAndWellFormed() {
        UUID a = UUID.randomUUID();
        assertEquals(Mac.of(a), Mac.of(a));
        long m = Mac.of(a);
        assertEquals(0, m >>> 48, "48 bits only");
        assertEquals(2, (m >> 40) & 3, "locally administered, unicast");
        assertTrue(Mac.format(m).matches("[0-9A-F]{2}(:[0-9A-F]{2}){5}"), Mac.format(m));
        assertNotEquals(Mac.of(id(1)), Mac.of(id(2)));
    }

    @Test
    void automaticAddressesAreUniqueAndStay() {
        var d = new AddressDirectory();
        Ip4 first = d.register(id(1), "plc").ip;
        Ip4 second = d.register(id(2), "plc").ip;
        assertNotEquals(first, second);
        assertEquals(first, d.register(id(1), "plc").ip, "registering again keeps the address");
        assertEquals(id(2), d.byIp(second).id);
        assertFalse(d.get(id(1)).fixed);
    }

    @Test
    void fixedAddressAndDuplicateError() {
        var d = new AddressDirectory();
        d.register(id(1), "plc");
        d.register(id(2), "plc");
        Ip4 want = Ip4.parse("192.168.5.7");
        assertEquals(Result.OK, d.setFixed(id(1), want));
        assertTrue(d.get(id(1)).fixed);
        assertEquals(Result.DUPLICATE, d.setFixed(id(2), want), "a second device may not take it");
        assertFalse(d.get(id(2)).fixed, "the refused device is unchanged");
        assertEquals(id(1), d.byIp(want).id);
        assertEquals(Result.INVALID, d.setFixed(id(2), new Ip4(0)));
        assertEquals(Result.INVALID, d.setFixed(id(99), want), "unknown device");
        // back to automatic frees the address
        d.clearFixed(id(1));
        assertNull(d.byIp(want));
        assertNotNull(d.get(id(1)).ip);
        assertEquals(Result.OK, d.setFixed(id(2), want));
    }

    @Test
    void fixedAddressTakesTheAutomaticOnesPlace() {
        var d = new AddressDirectory();
        var a = d.register(id(1), "plc");
        Ip4 taken = a.ip;
        d.register(id(2), "plc");
        assertEquals(Result.OK, d.setFixed(id(2), taken));
        assertEquals(id(2), d.byIp(taken).id);
        assertNotNull(a.ip, "the automatic device moved to another address");
        assertNotEquals(taken, a.ip);
        assertEquals(id(1), d.byIp(a.ip).id);
    }

    @Test
    void loadedDuplicateIsFlaggedAndFixesItself() {
        var d = new AddressDirectory();
        Ip4 shared = Ip4.parse("172.16.0.9");
        var a = d.register(id(1), "plc", shared);
        var b = d.register(id(2), "plc", shared);
        assertNull(d.get(id(1)).conflict);
        assertNotNull(b.conflict, "the second one is in conflict");
        assertEquals(id(1), b.conflict);
        assertNull(b.ip, "no address while in conflict");
        assertEquals(id(1), d.byIp(shared).id, "the address answers for the first");
        assertEquals(shared, a.ip);
        // the first one goes: the second gets what it wanted
        d.remove(id(1));
        assertNull(b.conflict);
        assertEquals(shared, b.ip);
        assertEquals(id(2), d.byIp(shared).id);
    }

    @Test
    void conflictEndsWhenTheOtherChangesAddress() {
        var d = new AddressDirectory();
        Ip4 shared = Ip4.parse("172.16.0.9");
        d.register(id(1), "plc", shared);
        var b = d.register(id(2), "plc", shared);
        assertNotNull(b.conflict);
        d.setFixed(id(1), Ip4.parse("172.16.0.10"));
        assertNull(b.conflict, "the address is free again");
        assertEquals(shared, b.ip);
    }

    @Test
    void restoreKeepsAddressesAndNeverDuplicates() {
        var d = new AddressDirectory();
        Ip4 x = Ip4.pool(10);
        d.restore(id(1), "plc", x, false, "minecraft:overworld", 5L);
        d.restore(id(2), "patch", x, false, "minecraft:overworld", 6L);   // a damaged save: same address twice
        assertEquals(x, d.get(id(1)).ip);
        assertNotEquals(x, d.get(id(2)).ip);
        assertNotNull(d.get(id(2)).ip);
        assertEquals("minecraft:overworld", d.get(id(1)).dim);
        assertEquals(5L, d.get(id(1)).pos);
    }

    @Test
    void manyDevicesStayUnique() {
        var d = new AddressDirectory();
        Set<Ip4> seen = new HashSet<>();
        for (int i = 0; i < 2000; i++) assertTrue(seen.add(d.register(id(i), "plc").ip));
        for (int i = 0; i < 2000; i += 3) d.remove(id(i));
        for (int i = 3000; i < 3500; i++) {
            Ip4 ip = d.register(id(i), "plc").ip;
            assertNotNull(ip);
            assertEquals(id(i), d.byIp(ip).id);
        }
    }
}
