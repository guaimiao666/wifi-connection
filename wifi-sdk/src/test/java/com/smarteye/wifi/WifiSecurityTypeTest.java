package com.smarteye.wifi;

import com.smarteye.wifi.model.WifiSecurityType;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WifiSecurityTypeTest {

    @Test
    public void testFromCapabilities() {
        assertEquals(WifiSecurityType.OPEN, WifiSecurityType.fromCapabilities(null));
        assertEquals(WifiSecurityType.OPEN, WifiSecurityType.fromCapabilities(""));
        assertEquals(WifiSecurityType.OPEN, WifiSecurityType.fromCapabilities("[ESS]"));
        assertEquals(WifiSecurityType.WEP, WifiSecurityType.fromCapabilities("[WEP][ESS]"));
        assertEquals(WifiSecurityType.WPA, WifiSecurityType.fromCapabilities("[WPA-PSK-TKIP][ESS]"));
        assertEquals(WifiSecurityType.WPA2, WifiSecurityType.fromCapabilities("[WPA2-PSK-CCMP][ESS]"));
        assertEquals(WifiSecurityType.WPA2, WifiSecurityType.fromCapabilities("[RSN-PSK-CCMP][ESS]"));
        assertEquals(WifiSecurityType.WPA_WPA2,
                WifiSecurityType.fromCapabilities("[WPA-PSK-CCMP+TKIP][WPA2-PSK-CCMP+TKIP][ESS]"));
        assertEquals(WifiSecurityType.WPA3,
                WifiSecurityType.fromCapabilities("[WPA2-PSK-CCMP][RSN-SAE-CCMP][ESS]"));
        assertEquals(WifiSecurityType.EAP,
                WifiSecurityType.fromCapabilities("[WPA2-EAP-CCMP][ESS]"));
    }

    @Test
    public void testIsPasswordRequired() {
        assertFalse(WifiSecurityType.OPEN.isPasswordRequired());
        assertTrue(WifiSecurityType.WEP.isPasswordRequired());
        assertTrue(WifiSecurityType.WPA.isPasswordRequired());
        assertTrue(WifiSecurityType.WPA2.isPasswordRequired());
        assertTrue(WifiSecurityType.WPA3.isPasswordRequired());
        assertTrue(WifiSecurityType.WPA_WPA2.isPasswordRequired());
        assertTrue(WifiSecurityType.EAP.isPasswordRequired());
    }
}
