package com.copymylife.copymylife.security;

import com.copymylife.copymylife.dto.LoginRequest;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.repository.UserRepository;
import com.copymylife.copymylife.service.CosmeticsService;
import com.copymylife.copymylife.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Security audit 2026-12-06: signing in with an address that has no account used to skip the
 * BCrypt check (about 16 ms against about 65 ms for a known address), so response time told an
 * attacker which e-mail addresses are registered. Every sign-in attempt must now cost one BCrypt
 * comparison. Needs no database.
 */
class LoginTimingUnitTest {

    private final UserRepository users = mock(UserRepository.class);
    private PasswordEncoder encoder;
    private UserService service;

    @BeforeEach
    void setUp() {
        encoder = spy(new BCryptPasswordEncoder(4));
        service = new UserService(users, encoder, mock(JdbcTemplate.class), mock(CosmeticsService.class));
    }

    private LoginRequest request(String email, String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword(password);
        return request;
    }

    @Test
    void anUnknownAddressStillCostsOnePasswordComparison() {
        when(users.findByLoginEmail("nobody@example.test")).thenReturn(Optional.empty());

        assertTrue(service.login(request("nobody@example.test", "Whatever#1")).isEmpty());

        verify(encoder, times(1)).matches(eq("Whatever#1"), anyString());
    }

    @Test
    void aKnownAddressWithAWrongPasswordCostsOneComparisonToo() {
        User user = new User();
        user.setPassword(encoder.encode("Right#12345"));
        user.setBanned(false);
        when(users.findByLoginEmail("known@example.test")).thenReturn(Optional.of(user));
        org.mockito.Mockito.clearInvocations(encoder);

        assertTrue(service.login(request("known@example.test", "Wrong#12345")).isEmpty());

        verify(encoder, times(1)).matches(anyString(), anyString());
    }

    @Test
    void theRightPasswordStillSignsIn() {
        User user = new User();
        user.setPassword(encoder.encode("Right#12345"));
        user.setBanned(false);
        when(users.findByLoginEmail("known@example.test")).thenReturn(Optional.of(user));

        assertTrue(service.login(request("known@example.test", "Right#12345")).isPresent());
    }

    @Test
    void aBannedMemberIsRefusedEvenWithTheRightPassword() {
        User user = new User();
        user.setPassword(encoder.encode("Right#12345"));
        user.setBanned(true);
        when(users.findByLoginEmail("banned@example.test")).thenReturn(Optional.of(user));

        assertTrue(service.login(request("banned@example.test", "Right#12345")).isEmpty());
    }
}
