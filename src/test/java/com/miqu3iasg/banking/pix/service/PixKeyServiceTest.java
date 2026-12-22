package com.miqu3iasg.banking.pix.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.miqu3iasg.banking.pix.api.dto.RegisterPixKeyRequest;
import com.miqu3iasg.banking.pix.domain.PixKeyStatus;
import com.miqu3iasg.banking.pix.exception.PixKeyAlreadyExistsException;
import com.miqu3iasg.banking.pix.gateway.EfiEvpGateway;
import com.miqu3iasg.banking.pix.repository.PixKeyRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link PixKeyService}. */
class PixKeyServiceTest {

    @Test
    void duplicateCheckUsesNormalisedValue() {
        PixKeyRepository repository = mock(PixKeyRepository.class);
        EfiEvpGateway gateway = mock(EfiEvpGateway.class);
        PixKeyService service = new PixKeyService(repository, gateway);
        when(repository.existsByValueAndStatus("user@example.com", PixKeyStatus.ACTIVE))
                .thenReturn(true);

        assertThatThrownBy(
                        () ->
                                service.registerKey(
                                        UUID.randomUUID(),
                                        new RegisterPixKeyRequest("EMAIL", " User@Example.com ")))
                .isInstanceOf(PixKeyAlreadyExistsException.class);

        verify(repository).existsByValueAndStatus("user@example.com", PixKeyStatus.ACTIVE);
        verify(repository, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
