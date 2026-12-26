package com.cristallumnis.eclusa;

import android.net.VpnService;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowVpnService;

/** Has the choice that only the user can make, in the settings of Android. */
@Implements(VpnService.class)
public class ShadowFirewall extends ShadowVpnService {

    static boolean alwaysOn = false;

    @Implementation
    protected boolean isAlwaysOn() {
        return alwaysOn;
    }
}
