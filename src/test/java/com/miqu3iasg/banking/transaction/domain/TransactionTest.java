package com.miqu3iasg.banking.transaction.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.miqu3iasg.banking.shared.domain.Money;
import com.miqu3iasg.banking.transaction.exception.SameAccountTransferException;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link Transaction} factory validation order. */
class TransactionTest {

    /** Amount used by transfer factory tests. */
    private static final Money AMOUNT = Money.of(new BigDecimal("10.00"), "BRL");

    /** Idempotency key used by transfer factory tests. */
    private static final String KEY = "key";

    /** Description used by transfer factory tests. */
    private static final String DESCRIPTION = "transfer";

    @Test
    void transferRejectsNullDestinationWithIllegalArgument() {
        UUID origin = UUID.randomUUID();

        assertThatThrownBy(() -> Transaction.transfer(origin, null, AMOUNT, DESCRIPTION, KEY))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("accountId");
    }

    @Test
    void transferRejectsNullOriginWithIllegalArgument() {
        UUID destination = UUID.randomUUID();

        assertThatThrownBy(() -> Transaction.transfer(null, destination, AMOUNT, DESCRIPTION, KEY))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("accountId");
    }

    @Test
    void transferRejectsSameAccountWithDomainException() {
        UUID account = UUID.randomUUID();

        assertThatThrownBy(() -> Transaction.transfer(account, account, AMOUNT, DESCRIPTION, KEY))
                .isInstanceOf(SameAccountTransferException.class);
    }

    @Test
    void transferCreatesSymmetricLegs() {
        UUID origin = UUID.randomUUID();
        UUID destination = UUID.randomUUID();

        var legs = Transaction.transfer(origin, destination, AMOUNT, DESCRIPTION, KEY);

        assertThat(legs).hasSize(2);
        assertThat(legs.get(0).getType()).isEqualTo(TransactionType.TRANSFER_DEBIT);
        assertThat(legs.get(1).getType()).isEqualTo(TransactionType.TRANSFER_CREDIT);
        assertThat(legs.get(0).getCounterpartAccountId()).isEqualTo(destination);
        assertThat(legs.get(1).getCounterpartAccountId()).isEqualTo(origin);
        assertThat(legs.get(0).getReferenceId()).isEqualTo(legs.get(1).getReferenceId());
    }
}
