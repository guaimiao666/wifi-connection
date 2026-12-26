package com.smarteye.wifi;

import com.smarteye.wifi.model.WifiConnectConfig;
import com.smarteye.wifi.model.WifiConnectMode;
import com.smarteye.wifi.model.WifiSecurityType;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WifiConnectConfigTest {

    @Test
    public void testDefaultsAndClamping() {
        WifiConnectConfig config = new WifiConnectConfig.Builder("\"DemoAP\"")
                .password("secret123")
                .timeoutMs(1_000L)
                .build();

        assertEquals("DemoAP", config.getSsid());
        assertEquals("secret123", config.getPassword());
        assertEquals(WifiConnectConfig.MIN_TIMEOUT_MS, config.getTimeoutMs());
        assertEquals(WifiConnectMode.AUTO, config.getConnectMode());
        assertTrue(config.isBindProcessToNetwork());
        assertTrue(config.isRemovePreviousSuggestion());
        assertFalse(config.isHiddenSsid());
        assertFalse(config.isAppInteractionRequired());
    }

    @Test
    public void testToStringMasksPassword() {
        WifiConnectConfig config = new WifiConnectConfig.Builder("DemoAP")
                .password("SuperSecretPwd")
                .securityType(WifiSecurityType.WPA2)
                .build();
        String str = config.toString();
        assertFalse(str.contains("SuperSecretPwd"));
        assertTrue(str.contains("******"));
    }
}
