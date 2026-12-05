package com.wrinklewars;
import com.wrinklewars.services.PasswordResetDispatcher;
import com.wrinklewars.services.PasswordResetMailer;
import com.wrinklewars.services.PasswordResetService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
/** Checks independent request and reset-attempt limits without contacting an email provider. */
class PasswordResetDispatcherTest {
    @Test void limitsRequestsIndependentlyOfAccountExistence() {
        var service=mock(PasswordResetService.class); var mail=mock(PasswordResetMailer.class);
        when(mail.configured()).thenReturn(true); when(service.issue(anyString())).thenReturn(Optional.empty());
        var dispatcher=new PasswordResetDispatcher(service,mail);
        try {
            for(int i=0;i<5;i++) dispatcher.request("unknown"+i+"@example.org","test-ip");
            var ex=assertThrows(ResponseStatusException.class,()->dispatcher.request("different@example.org","test-ip"));
            assertEquals(HttpStatus.TOO_MANY_REQUESTS,ex.getStatusCode());
            verify(service,timeout(5000).times(5)).issue(anyString()); verify(mail,never()).send(any());
        } finally {dispatcher.shutdown();}
    }
    @Test void limitsResetAttemptsWithoutBlockingOtherAddresses() {
        var dispatcher=new PasswordResetDispatcher(mock(PasswordResetService.class),mock(PasswordResetMailer.class));
        try {
            for(int i=0;i<20;i++) dispatcher.limitReset("first");
            assertEquals(HttpStatus.TOO_MANY_REQUESTS,assertThrows(ResponseStatusException.class,()->dispatcher.limitReset("first")).getStatusCode());
            assertDoesNotThrow(()->dispatcher.limitReset("second"));
        } finally {dispatcher.shutdown();}
    }
}
