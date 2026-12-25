package com.reviewalert.auth;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Signup and login. Passwords are only ever hashed with BCrypt. The log has owner ids and the client
 * address, never an email, a password, a hash or a token.
 */
@Service
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int MAX_PASSWORD_BYTES = 72;

    private final OwnerAccounts accounts;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final LoginAttemptLimiter limiter;
    /** Checked when the email is unknown, so an unknown email takes as long as a wrong password. */
    private final String dummyHash;

    public AuthService(OwnerAccounts accounts, PasswordEncoder encoder, JwtService jwt, LoginAttemptLimiter limiter) {
        this.accounts = accounts;
        this.encoder = encoder;
        this.jwt = jwt;
        this.limiter = limiter;
        this.dummyHash = encoder.encode("not-a-real-password-only-for-timing");
    }

    /**
     * @throws EmailAlreadyRegisteredException when the email is taken
     */
    public JwtService.IssuedToken signup(SignupRequest request) {
        OwnerAccount account = accounts.create(request.email(), encoder.encode(request.password()));
        log.info("Owner signed up: ownerId={}", account.id());
        return jwt.issue(account.id());
    }

    /**
     * @throws LoginBlockedException       when this email and address failed too often (the password is not checked)
     * @throws InvalidCredentialsException for an unknown email and for a wrong password, with no difference
     */
    public JwtService.IssuedToken login(LoginRequest request, String clientAddress) {
        String email = request.email();
        if (limiter.isBlocked(email, clientAddress)) {
            log.warn("Login blocked, too many failures: address={}", clientAddress);
            throw new LoginBlockedException(limiter.retryAfter(email, clientAddress));
        }
        OwnerAccount account = accounts.findByEmail(email).orElse(null);
        boolean passwordCorrect = passwordMatches(request.password(), account == null ? dummyHash : account.passwordHash());
        if (account == null || !passwordCorrect) {
            limiter.recordFailure(email, clientAddress);
            log.warn("Failed login: address={}", clientAddress);
            throw new InvalidCredentialsException();
        }
        limiter.recordSuccess(email, clientAddress);
        log.info("Owner logged in: ownerId={}", account.id());
        return jwt.issue(account.id());
    }

    /** BCrypt only looks at the first 72 bytes, so a longer password is simply not a match. */
    private boolean passwordMatches(String password, String hash) {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            return false;
        }
        return encoder.matches(password, hash);
    }
}
