package com.workbookly.user;

import com.workbookly.common.ApiException;
import com.workbookly.common.ProblemCode;
import com.workbookly.user.dto.CreateUserRequest;
import com.workbookly.user.dto.UserResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class UserService {

    public static final String DEMO_USERNAME = "demo";

    private static final Logger log = LoggerFactory.getLogger(UserService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public UserService(AppUserRepository userRepository, PasswordEncoder passwordEncoder, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    public List<UserResponse> findAll() {
        return userRepository.findAllByOrderByCreatedAtAsc().stream()
                .map(UserResponse::from)
                .toList();
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        if (request.role() == Role.DEMO) {
            throw ApiException.validation("Cannot create additional DEMO accounts");
        }
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw ApiException.conflict(ProblemCode.USERNAME_TAKEN, "Username is already taken");
        }
        String encodedPassword = passwordEncoder.encode(request.password());
        AppUser user = new AppUser(UUID.randomUUID(), username, encodedPassword, request.role(), Instant.now(clock));
        AppUser saved = userRepository.save(user);
        log.atInfo()
                .addKeyValue("userId", saved.getId())
                .addKeyValue("role", saved.getRole())
                .log("User created");
        return UserResponse.from(saved);
    }

    @Transactional
    public AppUser ensureDemoUser() {
        return userRepository.findFirstByRole(Role.DEMO)
                .orElseGet(() -> {
                    byte[] randomBytes = new byte[32];
                    SECURE_RANDOM.nextBytes(randomBytes);
                    String unguessableHash = passwordEncoder.encode(Base64.getEncoder().encodeToString(randomBytes));
                    AppUser demoUser = new AppUser(
                            UUID.randomUUID(),
                            DEMO_USERNAME,
                            unguessableHash,
                            Role.DEMO,
                            Instant.now(clock)
                    );
                    AppUser saved = userRepository.save(demoUser);
                    log.atInfo().addKeyValue("userId", saved.getId()).log("Demo user initialized");
                    return saved;
                });
    }

    @Transactional
    public void bootstrapAdminIfConfigured(AdminProperties properties) {
        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        if (properties.username() == null || properties.username().isBlank()) {
            return;
        }
        String hash = resolveAdminPasswordHash(properties);
        if (hash == null) {
            return;
        }
        String username = properties.username().trim();
        if (userRepository.existsByUsername(username)) {
            return;
        }
        AppUser admin = new AppUser(UUID.randomUUID(), username, hash, Role.ADMIN, Instant.now(clock));
        userRepository.save(admin);
        log.atInfo().addKeyValue("username", username).log("Initial admin user bootstrapped");
    }

    @Transactional
    public void createDefaultUserIfConfigured(DefaultUserProperties properties) {
        if (properties.username() == null || properties.username().isBlank()
                || properties.password() == null || properties.password().isBlank()
                || userRepository.existsByUsername(properties.username())) {
            return;
        }
        createUser(new CreateUserRequest(properties.username(), properties.password(), Role.USER));
    }

    private String resolveAdminPasswordHash(AdminProperties properties) {
        if (properties.passwordHash() != null && !properties.passwordHash().isBlank()) {
            return properties.passwordHash().trim();
        }
        if (properties.password() != null && !properties.password().isBlank()) {
            return passwordEncoder.encode(properties.password());
        }
        return null;
    }
}
