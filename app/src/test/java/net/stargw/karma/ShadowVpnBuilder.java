package net.stargw.karma;

import android.net.VpnService;
import android.os.ParcelFileDescriptor;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.RealObject;

import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Records what the firewall asks Android for, instead of creating a real tunnel. */
@Implements(VpnService.Builder.class)
public class ShadowVpnBuilder {

    static final List<ShadowVpnBuilder> established = new ArrayList<>();
    static RuntimeException failure = null;

    /** Set to check if the previous tunnel is still up when the next one is established. */
    static ParcelFileDescriptor previous = null;
    static Boolean previousWasUp = null;

    final Set<String> allowed = new TreeSet<>();
    final List<String> addresses = new ArrayList<>();
    final List<String> dns = new ArrayList<>();

    @RealObject
    VpnService.Builder real;

    static void reset() {
        established.clear();
        failure = null;
        previous = null;
        previousWasUp = null;
    }

    static ShadowVpnBuilder last() {
        return established.get(established.size() - 1);
    }

    @Implementation
    protected void __constructor__(VpnService service) {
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
        return real;
    }

    @Implementation
    protected VpnService.Builder addRoute(InetAddress address, int prefix) {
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
        established.add(this);
        return ParcelFileDescriptor.createPipe()[0];
    }
}
