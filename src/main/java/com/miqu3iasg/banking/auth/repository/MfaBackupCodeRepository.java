package com.miqu3iasg.banking.auth.repository;

import com.miqu3iasg.banking.auth.domain.MfaBackupCode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Interface MfaBackupCodeRepository. */
@Repository
public interface MfaBackupCodeRepository extends JpaRepository<MfaBackupCode, UUID> {

    List<MfaBackupCode> findByUserIdAndUsedFalse(UUID userId);

    Optional<MfaBackupCode> findByCodeHash(String codeHash);

    Optional<MfaBackupCode> findByCodeHashAndUsedFalse(String codeHash);

    int countByUserIdAndUsedFalse(UUID userId);

    int countByUserId(UUID userId);

    void deleteByUserId(UUID userId);
}
