package com.miqu3iasg.banking.account.service;

import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.shared.exception.AccountNumberGenerationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Generates unique eight-digit account numbers from the database sequence.
 *
 * <p>Each attempt pulls the next sequence value and checks {@code existsByAccountNumber}. The check
 * is advisory: a concurrent insert can claim the same number between the check and the save, so the
 * unique index on {@code account_number} is the real guarantee. This loop only avoids the common
 * case of a recycled sequence value.
 *
 * <p>After {@value #MAX_COLLISION_RETRIES} collisions the generator gives up with {@link
 * AccountNumberGenerationException} rather than looping indefinitely.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AccountNumberGenerator {

    /** Number of sequence values tried before giving up. */
    private static final int MAX_COLLISION_RETRIES = 3;

    /** Source of sequence values and existence checks. */
    private final AccountRepository accountRepository;

    /**
     * Generates a unique account number, retrying on collision.
     *
     * <p>Returns as soon as a candidate is not already present. A collision is logged at error
     * level and consumes one of the three attempts.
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
