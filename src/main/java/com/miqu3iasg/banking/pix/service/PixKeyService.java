package com.miqu3iasg.banking.pix.service;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.pix.api.dto.PixKeyResponse;
import com.miqu3iasg.banking.pix.api.dto.RegisterPixKeyRequest;
import com.miqu3iasg.banking.pix.domain.PixKey;
import com.miqu3iasg.banking.pix.domain.PixKeyStatus;
import com.miqu3iasg.banking.pix.domain.PixKeyType;
import com.miqu3iasg.banking.pix.exception.PixKeyAlreadyExistsException;
import com.miqu3iasg.banking.pix.exception.PixKeyNotFoundException;
import com.miqu3iasg.banking.pix.gateway.EfiEvpGateway;
import com.miqu3iasg.banking.pix.repository.PixKeyRepository;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service for PIX key management: registration, listing, and deletion.
 *
 * <p>EVP (random) keys are created via {@link EfiEvpGateway} at Efí Bank/BACEN DICT. Other key
 * types (CPF, CNPJ, email, phone) must be registered in the Efí Bank dashboard first.
 */
@Slf4j
@Service
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Transactional
public class PixKeyService {

    /** The Key Repository. */
    private final PixKeyRepository keyRepository;

    /** The Account Repository. */
    private final AccountRepository accountRepository;

    /** The Efi Evp Gateway. */
    private final EfiEvpGateway efiEvpGateway;

    /**
     * Registers a new PIX key for the given account.
     *
     * <p>For RANDOM key type, a new EVP key is created via Efí Bank. For other types, the caller
     * must have already registered the key in the Efí Bank dashboard.
     *
     * @param accountId the account identifier
     * @param userId the authenticated user identifier, used to verify account ownership
     * @param req the key registration request, never {@code null}
     * @return the registered key response
     * @throws PixKeyAlreadyExistsException if an active key with the same value exists
     */
    public PixKeyResponse registerKey(UUID accountId, UUID userId, RegisterPixKeyRequest req) {
        Account account =
                accountRepository
                        .findById(accountId)
                        .filter(
                                a ->
                                        a.getCreatedBy() != null
                                                && a.getCreatedBy().equals(userId))
                        .orElseThrow(
                                () ->
                                        new PixKeyNotFoundException(
                                                "Account not found or not owned by user: %s"
                                                        .formatted(accountId)));

        PixKeyType type = PixKeyType.fromString(req.keyType().toUpperCase(Locale.ROOT));

        if (type != PixKeyType.RANDOM && (req.keyValue() == null || req.keyValue().isBlank())) {
            throw new IllegalArgumentException(
                    "keyValue is required for key type %s. Register it in the Efí Bank dashboard first."
                            .formatted(type));
        }

        String keyValue = type == PixKeyType.RANDOM ? efiEvpGateway.createEvpKey() : req.keyValue();
        String normalizedValue = PixKey.normalize(type, keyValue);

        if (keyRepository.existsByValueAndStatus(normalizedValue, PixKeyStatus.ACTIVE)) {
            throw new PixKeyAlreadyExistsException(normalizedValue);
        }

        PixKey key = PixKey.register(accountId, type, normalizedValue);

        PixKey saved = keyRepository.save(key);

        log.info(
                "PIX key registered: accountId={} type={} value={} userId={}",
                accountId,
                type,
                key.getValue(),
                userId);

        return PixKeyResponse.from(saved);
    }

    /**
     * Lists all active PIX keys for the given account.
     *
     * @param accountId the account identifier
     * @param userId the authenticated user identifier, used to verify account ownership
     * @return a list of key responses, never {@code null}
     */
    @Transactional(readOnly = true)
    public List<PixKeyResponse> listKeys(UUID accountId, UUID userId) {
        Account account =
                accountRepository
                        .findById(accountId)
                        .filter(
                                a ->
                                        a.getCreatedBy() != null
                                                && a.getCreatedBy().equals(userId))
                        .orElseThrow(
                                () ->
                                        new PixKeyNotFoundException(
                                                "Account not found or not owned by user: %s"
                                                        .formatted(accountId)));

        return keyRepository.findByAccountIdAndStatus(accountId, PixKeyStatus.ACTIVE).stream()
                .map(PixKeyResponse::from)
                .toList();
    }

    /**
     * Deletes a PIX key by marking it as DELETED.
     *
     * <p>For RANDOM (EVP) keys, the key is also deleted at Efí Bank/BACEN DICT, which is
     * irreversible.
     *
     * @param accountId the account identifier
     * @param userId the authenticated user identifier, used to verify account ownership
     * @param keyId the key identifier
     * @throws PixKeyNotFoundException if the key is not found, not owned by the account, or not
     *     active
     */
    public void deleteKey(UUID accountId, UUID userId, UUID keyId) {
        Account account =
                accountRepository
                        .findById(accountId)
                        .filter(
                                a ->
                                        a.getCreatedBy() != null
                                                && a.getCreatedBy().equals(userId))
                        .orElseThrow(
                                () ->
                                        new PixKeyNotFoundException(
                                                "Account not found or not owned by user: %s"
                                                        .formatted(accountId)));

        var key =
                keyRepository
                        .findById(keyId)
                        .filter(k -> k.getAccountId().equals(accountId))
                        .filter(PixKey::isActive)
                        .orElseThrow(() -> new PixKeyNotFoundException(keyId.toString()));

        if (key.getType() == PixKeyType.RANDOM) {
            efiEvpGateway.deleteEvpKey(key.getValue());

            log.warn(
                    "EVP key permanently deleted from Efí Bank/BACEN DICT: accountId={} keyId={} chave={}",
                    accountId,
                    keyId,
                    key.getValue());
        }

        key.delete();

        log.info(
                "PIX key soft-deleted: accountId={} keyId={} type={} userId={}",
                accountId,
                keyId,
                key.getType(),
                userId);
    }
}
