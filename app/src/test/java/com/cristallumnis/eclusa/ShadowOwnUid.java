package com.cristallumnis.eclusa;

import android.os.Process;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowProcess;

/**
 * Gives us a UID that no app in a test has, as on a phone. Robolectric would choose one at random,
 * from 10000 to 19999, and once in a while that was the UID of the app that a test installs.
 */
@Implements(Process.class)
public class ShadowOwnUid extends ShadowProcess {

    @Implementation
    protected static int myUid() {
        return Process.FIRST_APPLICATION_UID;
    }
}
