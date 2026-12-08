package com.wrinklewars;

import com.wrinklewars.controllers.PasswordResetController;
import com.wrinklewars.security.RecoveryClientAddress;
import com.wrinklewars.services.PasswordResetDispatcher;
import com.wrinklewars.services.PasswordResetService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Numeric IP normalization, exact proxy trust, and both recovery controller call sites. */
class RecoveryClientAddressTest {
    private static final String PROXY="172.30.98.2", CLIENT="192.0.2.10";
    private final RecoveryClientAddress resolver=new RecoveryClientAddress(PROXY);
    private MockHttpServletRequest request(String peer, String... values) {
        var req=new MockHttpServletRequest();req.setRemoteAddr(peer);
        for (String value:values) req.addHeader(RecoveryClientAddress.HEADER,value);
        req.addHeader("X-Forwarded-For","198.51.100.1");
        req.addHeader("X-Real-IP","198.51.100.2");
        req.addHeader("Forwarded","for=198.51.100.3");
        return req;
    }
    private void bad(MockHttpServletRequest req) {
        assertEquals(400,assertThrows(ResponseStatusException.class,()->resolver.resolve(req)).getStatusCode().value());
    }
    @Test void defaultDoesNotTrustHeaders() {
        assertEquals(PROXY,new RecoveryClientAddress("").resolve(request(PROXY,CLIENT)));
    }
    @Test void exactTrustedProxySeparatesClients() {
        assertEquals(CLIENT,resolver.resolve(request(PROXY,CLIENT)));
        assertEquals("192.0.2.11",resolver.resolve(request(PROXY,"192.0.2.11")));
    }
    @Test void otherPeerCannotSpoofEvenOnSameSubnet() {
        assertEquals("172.30.98.3",resolver.resolve(request("172.30.98.3",CLIENT,"invalid")));
    }
    @Test void invalidTrustedHeadersAreRejected() {
        for(String v:new String[]{"", "localhost", "127.1", "192.0.2.001", "999.1.1.1", "192.0.2.10:80", "[::1]", "fe80::1%eth0", "192.0.2.10, 192.0.2.11", " 192.0.2.10", "garbage"}) bad(request(PROXY,v));
    }
    @Test void missingTrustedHeaderIsRejected() {bad(request(PROXY));}
    @Test void duplicateTrustedHeadersAreRejected() {bad(request(PROXY,CLIENT,CLIENT));}
    @Test void ipv6AndMappedIpv4AreCanonicalized() {
        var ipv6=new RecoveryClientAddress("2001:db8::1");
        assertEquals("2001:db8:0:0:0:0:0:2",ipv6.resolve(request("2001:0db8:0:0:0:0:0:1","2001:0db8::2")));
        assertEquals(CLIENT,resolver.resolve(request("::ffff:172.30.98.2","::ffff:192.0.2.10")));
        assertEquals(CLIENT,resolver.resolve(request("::ffff:192.0.2.10","198.51.100.1")));
    }
    @Test void invalidProxyConfigurationIsRejected() {
        for(String v:new String[]{"localhost","172.30.98.0/28","172.30.98.2,172.30.98.3","172.30.98.999","fe80::1%eth0"})
            assertThrows(IllegalArgumentException.class,()->new RecoveryClientAddress(v));
    }
    @Test void forgotUsesResolvedAddress() {
        var dispatcher=mock(PasswordResetDispatcher.class);var resets=mock(PasswordResetService.class);
        var controller=new PasswordResetController(dispatcher,resets,resolver);
        controller.forgot(new PasswordResetController.ForgotRequest("fixture@example.org"),request(PROXY,CLIENT));
        verify(dispatcher).request("fixture@example.org",CLIENT);verifyNoInteractions(resets);
    }
    @Test void resetUsesResolvedAddressBeforeConsumingToken() {
        var dispatcher=mock(PasswordResetDispatcher.class);var resets=mock(PasswordResetService.class);
        var controller=new PasswordResetController(dispatcher,resets,resolver);String token="A".repeat(43);
        controller.reset(new PasswordResetController.ResetRequest(token,"Synthetic123!"),request(PROXY,CLIENT));
        var order=inOrder(dispatcher,resets);order.verify(dispatcher).limitReset(CLIENT);order.verify(resets).reset(token,"Synthetic123!");
        assertThrows(ResponseStatusException.class,()->controller.reset(new PasswordResetController.ResetRequest(token,"Synthetic123!"),request(PROXY,"invalid")));
        verifyNoMoreInteractions(dispatcher,resets);
    }
}
