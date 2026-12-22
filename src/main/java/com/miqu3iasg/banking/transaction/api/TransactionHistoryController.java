package com.miqu3iasg.banking.transaction.api;

import com.miqu3iasg.banking.auth.security.AuthenticatedUser;
import com.miqu3iasg.banking.transaction.api.dto.TransactionResponse;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import com.miqu3iasg.banking.transaction.service.TransactionHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only REST adapter for one account's statement.
 *
 * <p>Resolves the caller and delegates to {@code TransactionHistoryService}, which verifies
 * ownership (a missing account and an account owned by somebody else both fail with {@code 404})
 * and reads in a read-only transaction. The controller applies no filter and no ordering of its
 * own.
 *
 * <p>Pagination comes entirely from the {@code page}, {@code size} and {@code sort} query
 * parameters: {@code page} is zero-based with a default of 0, {@code size} defaults to 20, and no
 * maximum is configured here, so Spring Boot's default cap of 2000 applies. With no {@code sort}
 * parameter the query carries no {@code ORDER BY}; the "newest first" ordering promised by the
 * OpenAPI description is not applied by the repository.
 *
 * <p>The response is Spring's {@code Page} envelope ({@code content}, {@code totalElements}, {@code
 * size}, {@code number}, ...), not a bare array.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Transaction History", description = "Query transaction history for an account")
@SecurityRequirement(name = "bearerAuth")
public class TransactionHistoryController {

    /** Sample 404 problem document for an account the caller does not own. */
    private static final String EXAMPLE_404 =
            """
    {
      "type": "https://banking.example.com/problems/account-not-found",
      "title": "Account Not Found",
      "status": 404,
      "detail": "No account exists with id '9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d'.",
      "instance": "/accounts/9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d/transactions"
    }
    """;

    /** Applies the ownership check and the filters; this class only maps HTTP. */
    private final TransactionHistoryService transactionHistoryService;

    /**
     * Lists one page of an account's statement.
     *
     * <p>The date bounds are inclusive and independent: {@code null} means unbounded, and {@code
     * from} later than {@code to} yields an empty page rather than an error. {@code type} accepts
     * any {@code TransactionType} name, but rows exist only for {@code DEBIT}, {@code CREDIT} and
     * the two transfer types, so filtering on the PIX or boleto values always returns nothing.
     *
     * <p>Ordering is whatever the caller sends in {@code sort}; with no sort the database's natural
     * order is returned. An account that does not exist and one owned by another user both answer
     * {@code 404}, so the endpoint does not reveal which ids exist.
     *
     * @param accountId the account whose rows are listed
     * @param from the inclusive lower creation bound, or {@code null}
     * @param to the inclusive upper creation bound, or {@code null}
     * @param type the movement type filter, or {@code null} for all
     * @param pageable the page, size and optional sort supplied by Spring
     * @param authenticatedUser the authenticated principal whose id scopes the ownership check
     * @return {@code 200 OK} with one page of {@link TransactionResponse} entries
     */
    @GetMapping("/accounts/{accountId}/transactions")
    @Operation(
            summary = "List account transaction history",
            description =
                    """
      Returns a paginated list of transactions for the specified account.
      No implicit ordering is applied; pass `sort` (for example
      `sort=createdAt,desc`) to choose the order.

      **Filtering**
      - `from` / `to` — ISO-8601 instant date range (inclusive)
      - `type` — filter by transaction type (CREDIT, DEBIT, TRANSFER_DEBIT, TRANSFER_CREDIT)

      **Pagination**
      - `page` — zero-based page number (default 0)
      - `size` — page size (default 20, capped at 2000)
      """)
    @ApiResponses(
            value = {
                @ApiResponse(
                        responseCode = "200",
                        description = "Paginated transaction list returned successfully."),
                @ApiResponse(
                        responseCode = "404",
                        description = "No account found for the supplied accountId.",
                        content =
                                @Content(
                                        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                        schema = @Schema(implementation = ProblemDetail.class),
                                        examples =
                                                @ExampleObject(
                                                        name = "Account not found",
                                                        value = EXAMPLE_404)))
            })
    public ResponseEntity<Page<TransactionResponse>> getTransactionHistory(
            @Parameter(
                            description = "UUID of the account",
                            required = true,
                            example = "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d")
                    @PathVariable
                    UUID accountId,
            @Parameter(description = "Start of date range (ISO-8601 instant, inclusive)")
                    @RequestParam(required = false)
                    Instant from,
            @Parameter(description = "End of date range (ISO-8601 instant, inclusive)")
                    @RequestParam(required = false)
                    Instant to,
            @Parameter(description = "Filter by transaction type") @RequestParam(required = false)
                    TransactionType type,
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        UUID userId = authenticatedUser.getUserIdAsUUID();
        Page<TransactionResponse> page =
                transactionHistoryService.findTransactions(
                        accountId, userId, from, to, type, pageable);
        return ResponseEntity.ok(page);
    }
}
