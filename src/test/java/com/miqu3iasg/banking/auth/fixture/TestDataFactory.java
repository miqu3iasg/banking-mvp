package com.miqu3iasg.banking.auth.fixture;

import com.miqu3iasg.banking.auth.domain.AccountStatus;
import com.miqu3iasg.banking.auth.domain.MfaBackupCode;
import com.miqu3iasg.banking.auth.domain.RefreshToken;
import com.miqu3iasg.banking.auth.domain.User;
import java.time.Instant;
import java.util.UUID;

/** Simple test data builders for authentication domain objects. */
public class TestDataFactory {

    public static UserBuilder user() {
        return new UserBuilder();
    }

    public static RefreshTokenBuilder refreshToken() {
        return new RefreshTokenBuilder();
    }

    public static MfaBackupCodeBuilder mfaBackupCode() {
        return new MfaBackupCodeBuilder();
    }

    // ---- Builders -------------------------------------------------------
    public static class UserBuilder {
        /** The id. */
        private UUID id = UUID.randomUUID();

        /** The email. */
        private String email = "user@example.com";

        /** The passwordHash. */
        private String passwordHash = "hash"; // assume already hashed

        /** The status. */
        private AccountStatus status = AccountStatus.ACTIVE;

        public UserBuilder idValue(UUID idValue) {
            this.id = idValue;
            return this;
        }

        public UserBuilder emailValue(String emailValue) {
            this.email = emailValue;
            return this;
        }

        public UserBuilder passwordHash(String hash) {
            this.passwordHash = hash;
            return this;
        }

        public UserBuilder statusValue(AccountStatus statusValue) {
            this.status = statusValue;
            return this;
        }

        public User build() {
            User user = new User();
            user.setId(id);
            user.setEmail(email);
            user.setPasswordHash(passwordHash);
            user.setStatus(status);
            return user;
        }
    }

    public static class RefreshTokenBuilder {
        /** The id. */
        private UUID id = UUID.randomUUID();

        /** The userId. */
        private UUID userId = UUID.randomUUID();

        /** The tokenHash. */
        private String tokenHash = java.util.UUID.randomUUID().toString();

        /** The expiresAt. */
        private Instant expiresAt = Instant.now().plusSeconds(3600);

        public RefreshTokenBuilder idValue(UUID idValue) {
            this.id = idValue;
            return this;
        }

        public RefreshTokenBuilder userIdValue(UUID userIdValue) {
            this.userId = userIdValue;
            return this;
        }

        public RefreshTokenBuilder tokenHashValue(String tokenHashValue) {
            this.tokenHash = tokenHashValue;
            return this;
        }

        public RefreshTokenBuilder expiresAtValue(Instant expiresAtValue) {
            this.expiresAt = expiresAtValue;
            return this;
        }

        public RefreshToken build() {
            RefreshToken rt = new RefreshToken();
            rt.setId(id);
            rt.setUserId(userId);
            rt.setTokenHash(tokenHash);
            rt.setExpiresAt(expiresAt);
            return rt;
        }
    }

    public static class MfaBackupCodeBuilder {
        /** The id. */
        private UUID id = UUID.randomUUID();

        /** The userId. */
        private UUID userId = UUID.randomUUID();

        /** The codeHash. */
        private String codeHash = java.util.UUID.randomUUID().toString();

        /** The used. */
        private boolean used = false;

        public MfaBackupCodeBuilder idValue(UUID idValue) {
            this.id = idValue;
            return this;
        }

        public MfaBackupCodeBuilder userIdValue(UUID userIdValue) {
            this.userId = userIdValue;
            return this;
        }

        public MfaBackupCodeBuilder codeHashValue(String codeHashValue) {
            this.codeHash = codeHashValue;
            return this;
        }

        public MfaBackupCodeBuilder usedValue(boolean usedValue) {
            this.used = usedValue;
            return this;
        }

        public MfaBackupCode build() {
            MfaBackupCode backup = new MfaBackupCode();
            backup.setId(id);
            backup.setUserId(userId);
            backup.setCodeHash(codeHash);
            backup.setUsed(used);
            return backup;
        }
    }
}
