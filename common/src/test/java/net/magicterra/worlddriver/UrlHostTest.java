package net.magicterra.worlddriver;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The address a client is told to connect to, for each kind of address a server may be bound to. */
class UrlHostTest {

    @Test
    void wildcardsAndBlankAreReachedOnIpv4Loopback() {
        assertEquals("127.0.0.1", WorldDriverCommon.urlHost("0.0.0.0"));
        assertEquals("127.0.0.1", WorldDriverCommon.urlHost("::"));
        assertEquals("127.0.0.1", WorldDriverCommon.urlHost(""));
    }

    @Test
    void oneInterfaceIsReachedAtItsOwnAddress() {
        assertEquals("192.168.1.5", WorldDriverCommon.urlHost("192.168.1.5"));
        assertEquals("[fd00:0:0:0:0:0:0:5]", WorldDriverCommon.urlHost("fd00::5"));
    }
}
