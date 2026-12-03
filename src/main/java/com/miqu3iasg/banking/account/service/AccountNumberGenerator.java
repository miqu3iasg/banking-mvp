package com.miqu3iasg.banking.account.service;

import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.shared.exception.AccountNumberGenerationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Class AccountNumberGenerator. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AccountNumberGenerator {

    /** The Max Collision Retries. */
    private static final int MAX_COLLISION_RETRIES = 3;

    /** The Account Repository. */
    private final AccountRepository accountRepository;

    /**
     * Generates a unique account number, retrying on collision.
     *
     * @return a unique account number string
     * @throws AccountNumberGenerationException if a unique number cannot be generated within the
     *     retry limit
     */
    public String generate() {
        for (int attempt = 1; attempt <= MAX_COLLISION_RETRIES; attempt++) {
            String candidate = accountRepository.generateAccountNumber();

            if (!accountRepository.existsByAccountNumber(candidate)) {
                log.debug(
                        "Generated account number {} [attempt={}/{}]",
                        candidate,
                        attempt,
                        MAX_COLLISION_RETRIES);

                return candidate;
            }

            log.error(
                    "Account number collision detected [candidate={}, attempt={}/{} severity=HIGH].",
                    candidate,
                    attempt,
                    MAX_COLLISION_RETRIES);
        }

        throw new AccountNumberGenerationException(MAX_COLLISION_RETRIES);
    }
}
