package com.smarteye.wifi;

import com.smarteye.wifi.internal.WifiHelper;
import com.smarteye.wifi.model.WifiConnectConfig;
import com.smarteye.wifi.model.WifiConnectMode;
import com.smarteye.wifi.model.WifiErrorCode;
import com.smarteye.wifi.model.WifiSecurityType;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WifiHelperTest {

    @Test
    public void testStripAndQuoteSsid() {
        assertEquals("", WifiHelper.stripQuotes(null));
        assertEquals("MyWifi", WifiHelper.stripQuotes("\"MyWifi\""));
        assertEquals("MyWifi", WifiHelper.stripQuotes("MyWifi"));
        assertEquals("\"MyWifi\"", WifiHelper.quoteSsid("MyWifi"));
        assertEquals("\"MyWifi\"", WifiHelper.quoteSsid("\"MyWifi\""));
    }

    @Test
    public void testIsValidSsidAndBssid() {
        assertFalse(WifiHelper.isValidSsid(null));
        assertFalse(WifiHelper.isValidSsid(""));
        assertFalse(WifiHelper.isValidSsid("   "));
        assertFalse(WifiHelper.isValidSsid("<unknown ssid>"));
        assertFalse(WifiHelper.isValidSsid("\"<unknown ssid>\""));
        assertTrue(WifiHelper.isValidSsid("SmartEye_AP"));

        assertTrue(WifiHelper.isValidBssid("AA:BB:CC:DD:EE:FF"));
        assertTrue(WifiHelper.isValidBssid("00:1a:2b:3c:4d:5e"));
        assertFalse(WifiHelper.isValidBssid("AA-BB-CC-DD-EE-FF"));
        assertFalse(WifiHelper.isValidBssid("invalid"));
    }

    @Test
    public void testWepAndHexPsk() {
        assertTrue(WifiHelper.isValidWepKey("12345"));
        assertTrue(WifiHelper.isValidWepKey("1234567890123"));
        assertTrue(WifiHelper.isValidWepKey("0123456789"));
        assertTrue(WifiHelper.isHexWepKey("0123456789ABCDEF0123456789"));
        assertFalse(WifiHelper.isValidWepKey("1234"));
        assertFalse(WifiHelper.isHexWepKey("12345"));

        String psk64 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        assertTrue(WifiHelper.isHexPsk(psk64));
        assertFalse(WifiHelper.isHexPsk("short"));
    }

    @Test
    public void testIntToIpAndSignalLevel() {
        // 192.168.1.100 in little-endian int
        int ip = (192) | (168 << 8) | (1 << 16) | (100 << 24);
        assertEquals("192.168.1.100", WifiHelper.intToIp(ip));

        assertEquals(0, WifiHelper.calculateSignalLevel(-110, 5));
        assertEquals(0, WifiHelper.calculateSignalLevel(-100, 5));
        assertEquals(4, WifiHelper.calculateSignalLevel(-55, 5));
        assertEquals(4, WifiHelper.calculateSignalLevel(-30, 5));
        assertEquals(2, WifiHelper.calculateSignalLevel(-77, 5));
    }

    @Test
    public void testResolveEffectiveSecurityType() {
        WifiConnectConfig explicit = new WifiConnectConfig.Builder("Test")
                .securityType(WifiSecurityType.WPA3)
                .password("12345678")
                .build();
        assertEquals(WifiSecurityType.WPA3,
                WifiHelper.resolveEffectiveSecurityType(explicit, WifiSecurityType.WPA2));

        WifiConnectConfig autoWithScan = new WifiConnectConfig.Builder("Test")
                .password("12345678")
                .build();
        assertEquals(WifiSecurityType.WEP,
                WifiHelper.resolveEffectiveSecurityType(autoWithScan, WifiSecurityType.WEP));

        WifiConnectConfig openNoPass = new WifiConnectConfig.Builder("Test").build();
        assertEquals(WifiSecurityType.OPEN,
                WifiHelper.resolveEffectiveSecurityType(openNoPass, WifiSecurityType.UNKNOWN));

        WifiConnectConfig withPass = new WifiConnectConfig.Builder("Test")
                .password("12345678")
                .build();
        assertEquals(WifiSecurityType.WPA2,
                WifiHelper.resolveEffectiveSecurityType(withPass, null));
    }

    @Test
    public void testValidateConfig() {
        // Empty SSID
        WifiConnectConfig emptySsid = new WifiConnectConfig.Builder("").build();
        assertEquals(WifiErrorCode.ERR_INVALID_PARAM,
                WifiHelper.validateConfig(emptySsid, WifiSecurityType.OPEN, 29).getErrorCode());

        // Bad BSSID
        WifiConnectConfig badBssid = new WifiConnectConfig.Builder("AP")
                .bssid("11-22-33")
                .build();
        assertEquals(WifiErrorCode.ERR_INVALID_PARAM,
                WifiHelper.validateConfig(badBssid, WifiSecurityType.OPEN, 29).getErrorCode());

        // EAP unsupported
        WifiConnectConfig eap = new WifiConnectConfig.Builder("Corp").password("12345678").build();
        assertEquals(WifiErrorCode.ERR_UNSUPPORTED_SECURITY,
                WifiHelper.validateConfig(eap, WifiSecurityType.EAP, 29).getErrorCode());

        // WPA3 on API 28 unsupported
        WifiConnectConfig wpa3 = new WifiConnectConfig.Builder("Home").password("12345678").build();
        assertEquals(WifiErrorCode.ERR_UNSUPPORTED_SECURITY,
                WifiHelper.validateConfig(wpa3, WifiSecurityType.WPA3, 28).getErrorCode());
        assertTrue(WifiHelper.validateConfig(wpa3, WifiSecurityType.WPA3, 29).isValid());

        // WEP on API 29 Specifier/Suggestion unsupported, OK on API 28
        WifiConnectConfig wep = new WifiConnectConfig.Builder("Old")
                .password("12345")
                .connectMode(WifiConnectMode.SPECIFIER)
                .build();
        assertEquals(WifiErrorCode.ERR_UNSUPPORTED_SECURITY,
                WifiHelper.validateConfig(wep, WifiSecurityType.WEP, 29).getErrorCode());
        assertTrue(WifiHelper.validateConfig(wep, WifiSecurityType.WEP, 28).isValid());

        // Short WPA2 password
        WifiConnectConfig shortPwd = new WifiConnectConfig.Builder("AP").password("1234").build();
        assertEquals(WifiErrorCode.ERR_INVALID_PARAM,
                WifiHelper.validateConfig(shortPwd, WifiSecurityType.WPA2, 29).getErrorCode());

        // Valid WPA2
        WifiConnectConfig validWpa2 = new WifiConnectConfig.Builder("AP").password("12345678").build();
        assertTrue(WifiHelper.validateConfig(validWpa2, WifiSecurityType.WPA2, 29).isValid());
    }
}
