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
 * REST controller for querying transaction history.
 *
 * <p>Exposes a paginated endpoint for retrieving transactions belonging to an account, with
 * optional date range and type filters. Access is scoped to accounts owned by the authenticated
 * user.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Transaction History", description = "Query transaction history for an account")
@SecurityRequirement(name = "bearerAuth")
public class TransactionHistoryController {

    /** The Example 404. */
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

    /** The Transaction History Service. */
    private final TransactionHistoryService transactionHistoryService;

    /**
     * Lists account transaction history.
     *
     * <p>Returns a paginated list of transactions for the specified account, ordered by creation
     * date descending.
     *
     * @param accountId the UUID of the account
     * @param from the start of the date range (ISO-8601 instant, inclusive)
     * @param to the end of the date range (ISO-8601 instant, inclusive)
     * @param type the transaction type filter
     * @param pageable the pagination and sorting specification
     * @param authenticatedUser the authenticated principal
     * @return a page of {@link TransactionResponse} entries
     */
    @GetMapping("/accounts/{accountId}/transactions")
    @Operation(
            summary = "List account transaction history",
            description =
                    """
      Returns a paginated list of transactions for the specified account,
      ordered by creation date descending.

      **Filtering**
      - `from` / `to` — ISO-8601 instant date range (inclusive)
      - `type` — filter by transaction type (CREDIT, DEBIT, TRANSFER_DEBIT, TRANSFER_CREDIT)

      **Pagination**
      - `page` — zero-based page number (default 0)
      - `size` — page size (default 20, max 100)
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
