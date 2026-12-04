package com.miqu3iasg.banking.shared.config;

import com.miqu3iasg.banking.pix.config.EfiPixProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// The mTLS enforcement happens at the infrastructure layer (ALB or Nginx)
/**
 * Supplies the reference data and the IP allowlist used for Efí Bank webhooks.
 *
 * <p>mTLS for inbound webhooks is enforced at the infrastructure layer (ALB or Nginx), not in this
 * application. The certificate-chain URLs below are the values an operator downloads and installs
 * there. As an application-level control, this configuration exposes a {@link WebhookIpAllowlist}
 * built from {@code webhook.efi.ips}, defaulting to Efí's documented delivery IP.
 *
 * <p>Created unless {@code efi.webclient.enabled=false}.
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(EfiPixProperties.class)
public class WebhookMtlsConfig {

    /**
     * Certificate chain URL for the sandbox webhook mTLS. Reference value for the infrastructure
     * configuration; not fetched by the application.
     */
    public static final String CERT_SANDBOX_URL =
            "https://certificados.efipay.com.br/webhooks/certificate-chain-homolog.crt";

    /**
     * Certificate chain URL for the production webhook mTLS. Reference value for the infrastructure
     * configuration; not fetched by the application.
     */
    public static final String CERT_PRODUCTION_URL =
            "https://certificados.efipay.com.br/webhooks/certificate-chain-prod.crt";

    /**
     * Efí Bank's documented webhook delivery IP, used as the allowlist default when {@code
     * webhook.efi.ips} is not set.
     */
    public static final String EFI_WEBHOOK_IP = "34.193.116.226";

    /**
     * Builds the allowlist of IPs permitted to deliver PIX/Boleto webhooks.
     *
     * <p>Configured via {@code webhook.efi.ips} (comma-separated IPs or CIDR prefixes). When unset,
     * only {@link #EFI_WEBHOOK_IP} is allowed; an explicitly empty value allows no one.
     *
     * @param allowedIps comma-separated IPs or CIDR prefixes
     * @return a configured WebhookIpAllowlist bean
     */
    @Bean
    public WebhookIpAllowlist webhookIpAllowlist(
            @Value("${webhook.efi.ips:34.193.116.226}") String allowedIps) {
        return new WebhookIpAllowlist(allowedIps);
    }
}
