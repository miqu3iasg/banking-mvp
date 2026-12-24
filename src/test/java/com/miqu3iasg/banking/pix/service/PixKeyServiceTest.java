package com.miqu3iasg.banking.pix.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.domain.AccountStatus;
import com.miqu3iasg.banking.account.domain.AccountType;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.pix.api.dto.RegisterPixKeyRequest;
import com.miqu3iasg.banking.pix.domain.PixKeyStatus;
import com.miqu3iasg.banking.pix.exception.PixKeyAlreadyExistsException;
import com.miqu3iasg.banking.pix.gateway.EfiEvpGateway;
import com.miqu3iasg.banking.pix.repository.PixKeyRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link PixKeyService}. */
class PixKeyServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID ACCOUNT_ID = UUID.randomUUID();

    @Test
    void duplicateCheckUsesNormalisedValue() {
        PixKeyRepository repository = mock(PixKeyRepository.class);
        AccountRepository accountRepository = mock(AccountRepository.class);
        EfiEvpGateway gateway = mock(EfiEvpGateway.class);
        PixKeyService service = new PixKeyService(repository, accountRepository, gateway);

        Account account = Account.open("00000001", AccountType.CHECKING, "Holder", "12345678901", "holder@example.com");
        account.setCreatedBy(USER_ID);

        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(repository.existsByValueAndStatus("user@example.com", PixKeyStatus.ACTIVE))
                .thenReturn(true);

        assertThatThrownBy(
                        () ->
                                service.registerKey(
                                        ACCOUNT_ID,
                                        USER_ID,
                                        new RegisterPixKeyRequest("EMAIL", " User@Example.com ")))
                .isInstanceOf(PixKeyAlreadyExistsException.class);

        verify(repository).existsByValueAndStatus("user@example.com", PixKeyStatus.ACTIVE);
        verify(repository, never()).save(any());
    }

    @Test
    void registerKeyRejectsNonOwnedAccount() {
        PixKeyRepository repository = mock(PixKeyRepository.class);
        AccountRepository accountRepository = mock(AccountRepository.class);
        EfiEvpGateway gateway = mock(EfiEvpGateway.class);
        PixKeyService service = new PixKeyService(repository, accountRepository, gateway);

        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(
                        () ->
                                service.registerKey(
                                        ACCOUNT_ID,
                                        USER_ID,
                                        new RegisterPixKeyRequest("RANDOM", null)))
                .isInstanceOf(com.miqu3iasg.banking.pix.exception.PixKeyNotFoundException.class);

        verify(repository, never()).save(any());
    }
}
