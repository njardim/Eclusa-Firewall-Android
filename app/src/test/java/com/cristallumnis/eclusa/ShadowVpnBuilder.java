package com.cristallumnis.eclusa;

import android.content.pm.PackageManager;
import android.net.IpPrefix;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;

import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.RealObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Records what the firewall asks Android for, instead of creating a real tunnel. */
@Implements(VpnService.Builder.class)
public class ShadowVpnBuilder {

    static final List<ShadowVpnBuilder> established = new ArrayList<>();
    static int prepared = 0; // also the ones that nobody established
    static RuntimeException failure = null;
    static boolean revoked = false;

    /** Set to check if the previous tunnel is still up when the next one is established. */
    static ParcelFileDescriptor previous = null;
    static Boolean previousWasUp = null;

    final List<String> allowed = new ArrayList<>();
    Set<Integer> uids;
    final List<String> addresses = new ArrayList<>();
    final List<String> dns = new ArrayList<>();
    final List<String> routes = new ArrayList<>();
    final List<String> excluded = new ArrayList<>();

    @RealObject
    VpnService.Builder real;

    static void reset() {
        established.clear();
        prepared = 0;
        failure = null;
        revoked = false;
        previous = null;
        previousWasUp = null;
    }

    static ShadowVpnBuilder last() {
        return established.get(established.size() - 1);
    }

    @Implementation
    protected void __constructor__(VpnService service) {
        prepared++;
    }

    @Implementation
    protected VpnService.Builder setSession(String session) {
        return real;
    }

    @Implementation
    protected VpnService.Builder addAddress(String address, int prefix) {
        addresses.add(address);
        return real;
    }

    @Implementation
    protected VpnService.Builder addRoute(String address, int prefix) {
        routes.add(address + "/" + prefix);
        return real;
    }

    @Implementation
    protected VpnService.Builder excludeRoute(IpPrefix prefix) {
        excluded.add(prefix.toString());
        return real;
    }

    @Implementation
    protected VpnService.Builder addDnsServer(String address) {
        dns.add(address);
        return real;
    }

    @Implementation
    protected VpnService.Builder addAllowedApplication(String packageName) {
        allowed.add(packageName);
        return real;
    }

    @Implementation
    protected ParcelFileDescriptor establish() throws IOException {
        if (previous != null) {
            previousWasUp = previous.getFileDescriptor().valid();
        }
        if (failure != null) {
            throw failure;
        }
        if (revoked) {
            return null;
        }
        // Android compares the names, so it does not see that an app was installed again
        if (!established.isEmpty() && last().allowed.equals(allowed)) {
            uids = last().uids;
        } else {
            uids = new TreeSet<>();
            for (String packageName : allowed) {
                try {
                    uids.add(RuntimeEnvironment.getApplication().getPackageManager().getPackageUid(packageName, 0));
                } catch (PackageManager.NameNotFoundException e) {
                    throw new AssertionError(e);
                }
            }
        }
        established.add(this);
        return ParcelFileDescriptor.createPipe()[0];
    }
}
