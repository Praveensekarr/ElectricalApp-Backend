package com.balajielectricals.store.service;

import com.balajielectricals.store.domain.AdminUser;
import com.balajielectricals.store.dto.LoginRequest;
import com.balajielectricals.store.dto.LoginResponse;
import com.balajielectricals.store.exception.InvalidCredentialsException;
import com.balajielectricals.store.repository.AdminUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final AdminUserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwtService;
    /** Compared against when the username is unknown, so response time does not reveal which usernames exist. */
    private final String decoyHash;

    public AuthService(AdminUserRepository users, PasswordEncoder encoder, JwtService jwtService) {
        this.users = users;
        this.encoder = encoder;
        this.jwtService = jwtService;
        this.decoyHash = encoder.encode("decoy-password-for-timing-equalisation");
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String username = request.username().trim().toLowerCase(Locale.ROOT);
        AdminUser user = users.findByUsername(username).filter(AdminUser::isEnabled).orElse(null);

        boolean passwordMatches = encoder.matches(request.password(),
                user != null ? user.getPasswordHash() : decoyHash);
        if (user == null || !passwordMatches) {
            throw new InvalidCredentialsException();
        }

        JwtService.IssuedToken token = jwtService.issue(user);
        return new LoginResponse(token.value(), "Bearer", token.expiresInSeconds(), user.getUsername(), token.roles());
    }
}
