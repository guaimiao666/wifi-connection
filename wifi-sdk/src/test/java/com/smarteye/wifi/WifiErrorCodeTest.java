package com.smarteye.wifi;

import com.smarteye.wifi.model.WifiErrorCode;

import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class WifiErrorCodeTest {

    @Test
    public void testMessagesNotEmpty() {
        int[] codes = {
                WifiErrorCode.ERR_INVALID_PARAM,
                WifiErrorCode.ERR_WIFI_DISABLED,
                WifiErrorCode.ERR_PERMISSION_DENIED,
                WifiErrorCode.ERR_LOCATION_DISABLED,
                WifiErrorCode.ERR_SCAN_FAILED,
                WifiErrorCode.ERR_ADD_NETWORK_FAILED,
                WifiErrorCode.ERR_ENABLE_NETWORK_FAILED,
                WifiErrorCode.ERR_AUTH_FAILED,
                WifiErrorCode.ERR_TIMEOUT,
                WifiErrorCode.ERR_USER_REJECTED_OR_UNAVAILABLE,
                WifiErrorCode.ERR_SUGGESTION_FAILED,
                WifiErrorCode.ERR_CANCELLED,
                WifiErrorCode.ERR_UNSUPPORTED_SECURITY,
                WifiErrorCode.ERR_INTERNAL
        };
        for (int code : codes) {
            String msg = WifiErrorCode.getMessage(code);
            assertNotNull(msg);
            assertTrue(msg.length() > 0);
        }
    }
}
