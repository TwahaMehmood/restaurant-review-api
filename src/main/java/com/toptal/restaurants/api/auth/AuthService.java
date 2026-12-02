package com.toptal.restaurants.api.auth;

import com.toptal.restaurants.domain.AuditAction;
import com.toptal.restaurants.domain.UserAccount;
import com.toptal.restaurants.repository.UserAccountRepository;
import com.toptal.restaurants.security.AccessTokenService;
import com.toptal.restaurants.service.AuditService;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final AccessTokenService accessTokenService;
    private final AuditService auditService;

    public AuthService(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            AccessTokenService accessTokenService,
            AuditService auditService) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.accessTokenService = accessTokenService;
        this.auditService = auditService;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRegistrationException("Password must not exceed 72 UTF-8 bytes.");
        }
        if (userAccountRepository.existsByEmail(email)) {
            throw new DuplicateAccountException();
        }

        UserAccount user = new UserAccount(
                email,
                passwordEncoder.encode(request.password()),
                request.role());
        UserAccount savedUser;
        try {
            savedUser = userAccountRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateAccountException();
        }
        auditService.record(savedUser.getId(), AuditAction.ACCOUNT_REGISTERED, "USER", savedUser.getId());
        return UserResponse.from(savedUser);
    }

    public AccessTokenResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidCredentialsException();
        }

        try {
            authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, request.password()));
        } catch (AuthenticationException exception) {
            throw new InvalidCredentialsException();
        }

        UserAccount account = userAccountRepository.findByEmail(email)
                .orElseThrow(InvalidCredentialsException::new);
        return accessTokenService.issue(account);
    }
}
