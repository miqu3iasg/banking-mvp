package com.miqu3iasg.banking.compliance.mapper;

import com.miqu3iasg.banking.compliance.api.dto.CnpjResponse;
import com.miqu3iasg.banking.compliance.gateway.dto.BrasilApiCnpjResponse;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Maps BrasilAPI CNPJ responses to the application's {@link CnpjResponse} DTO.
 *
 * <p>The DTO is a curated subset of the upstream record: coding fields that the API does not need
 * (for example {@code identificadorMatrizFilial}, {@code situacaoCadastral}, {@code
 * regimeTributario} and the international-address fields) are dropped, and only the human-readable
 * descriptions are kept where both exist.
 *
 * <p>Nullable lists are normalised to empty lists, so the DTO never carries {@code null} for {@code
 * secondaryActivities} or {@code partners}. Missing scalar values stay {@code null}.
 */
@Component
public class CnpjResponseMapper {

    /**
     * Maps a raw BrasilAPI response to a {@link CnpjResponse}.
     *
     * <p>This is a field-by-field copy; no value is transformed or defaulted except the two lists.
     *
     * @param raw the raw BrasilAPI response, never {@code null}
     * @return a mapped {@link CnpjResponse}
     */
    public CnpjResponse toResponse(BrasilApiCnpjResponse raw) {
        return new CnpjResponse(
                raw.cnpj(),
                raw.descricaoIdentificadorMatrizFilial(),
                raw.razaoSocial(),
                raw.nomeFantasia(),
                raw.descricaoSituacaoCadastral(),
                raw.dataSituacaoCadastral(),
                raw.descricaoMotivoSituacaoCadastral(),
                raw.codigoNaturezaJuridica(),
                raw.naturezaJuridica(),
                raw.dataInicioAtividade(),
                raw.cnaeFiscal(),
                raw.cnaeFiscalDescricao(),
                mapSecondaryActivities(raw.cnaesSecundarios()),
                mapAddress(raw),
                raw.dddTelefone1(),
                raw.dddTelefone2(),
                raw.dddFax(),
                raw.capitalSocial(),
                raw.porte(),
                raw.opcaoPeloSimples(),
                raw.opcaoPeloMei(),
                raw.email(),
                mapPartners(raw.qsa()));
    }

    /**
     * Maps the secondary CNAE list, treating {@code null} as empty.
     *
     * @param cnaes the raw list, possibly {@code null}
     * @return a non-null list in the same order
     */
    private List<CnpjResponse.SecondaryActivity> mapSecondaryActivities(
            List<BrasilApiCnpjResponse.CnaeSecundario> cnaes) {
        if (cnaes == null) {
            return Collections.emptyList();
        }
        return cnaes.stream()
                .map(c -> new CnpjResponse.SecondaryActivity(c.codigo(), c.descricao()))
                .toList();
    }

    /**
     * Copies the address fields into the nested DTO.
     *
     * <p>Fields absent from the upstream payload remain {@code null}; nothing is defaulted.
     *
     * @param raw the raw response
     * @return the address DTO
     */
    private CnpjResponse.Address mapAddress(BrasilApiCnpjResponse raw) {
        return new CnpjResponse.Address(
                raw.logradouro(),
                raw.numero(),
                raw.complemento(),
                raw.bairro(),
                raw.cep(),
                raw.uf(),
                raw.municipio(),
                raw.codigoMunicipioIbge());
    }

    /**
     * Maps the QSA entries, treating {@code null} as empty.
     *
     * <p>Only the partner fields exposed by {@link CnpjResponse.Partner} are copied; the country
     * and some representative coding fields are dropped.
     *
     * @param socios the raw partner list, possibly {@code null}
     * @return a non-null list in the same order
     */
    private List<CnpjResponse.Partner> mapPartners(List<BrasilApiCnpjResponse.Socio> socios) {
        if (socios == null) {
            return Collections.emptyList();
        }
        return socios.stream()
                .map(
                        s ->
                                new CnpjResponse.Partner(
                                        s.identificadorDeSocio(),
                                        s.nomeSocio(),
                                        s.cnpjCpfDoSocio(),
                                        s.codigoQualificacaoSocio(),
                                        s.qualificacaoSocio(),
                                        s.dataEntradaSociedade(),
                                        s.faixaEtaria(),
                                        s.nomeRepresentanteLegal(),
                                        s.cpfRepresentanteLegal()))
                .toList();
    }
}
