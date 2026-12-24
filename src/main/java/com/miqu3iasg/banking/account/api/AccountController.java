package com.miqu3iasg.banking.account.api;

import com.miqu3iasg.banking.account.api.dto.AccountResponse;
import com.miqu3iasg.banking.account.api.dto.CreateAccountRequest;
import com.miqu3iasg.banking.account.domain.AccountAction;
import com.miqu3iasg.banking.account.service.AccountService;
import com.miqu3iasg.banking.auth.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for account lifecycle operations.
 *
 * <p>Exposes five endpoints under {@code /accounts}: open ({@code POST}), lookup ({@code GET
 * /{accountId}}) and the three status actions {@code block}, {@code unblock} and {@code close}.
 *
 * <p>Authentication is required on every endpoint ({@code anyRequest().authenticated()}); both the
 * RS256 bearer JWT filter and the API-key filter are registered, so the class documentation should
 * not be read as JWT-only. The authenticated principal is always a {@link AuthenticatedUser}.
 *
 * <p>Every lookup and transition is scoped to the caller: an account created by another user is
 * reported as {@code 404}, the same as a missing one, so the API does not reveal that an account ID
 * exists.
 *
 * <p>Responses return the full document number, unmasked. Only the caller who owns the account can
 * reach these endpoints, but the value is still PII on the wire and in access logs.
 *
 * <p>These endpoints are not idempotency-protected: there is no {@code X-Idempotency-Key} handling
 * here, unlike the transaction and PIX endpoints. A repeated {@code POST /accounts} fails with
 * {@code 409}; repeated status actions fail with the transition error once the state has changed.
 *
 * <p>All error responses are {@code ErrorResponse}-shaped bodies ({@code code}, {@code message},
 * {@code status}, {@code timestamp}, {@code context}) rendered as {@code application/json} by
 * {@code GlobalExceptionHandler}. The Swagger annotations below declare {@link ProblemDetail} and
 * {@code application/problem+json} and are therefore illustrative, not generated from the real
 * handler. Bean-validation failures return {@code 422 VALIDATION_ERROR}; {@code 400
 * MALFORMED_REQUEST} is reserved for a missing or unparseable body.
 */
@RestController
@RequestMapping("/accounts")
@RequiredArgsConstructor
@Tag(
        name = "Accounts",
        description =
                """
    Account lifecycle operations: open, lookup, and status management (block, unblock, close).

    **Related resources**
    - Transaction operations: `POST /transactions/deposit`, `POST /transactions/withdrawal`, `POST /transactions/transfer`
    - Full transaction history: `GET /accounts/{accountId}/transactions`
    - Single transaction lookup: `GET /transactions/{transactionId}`
    """)
@SecurityRequirement(name = "bearerAuth")
public class AccountController {

    /**
     * Illustrative successful account payload used by the OpenAPI examples.
     *
     * <p>Written by hand; it does not match {@link AccountResponse} field-for-field (it shows
     * {@code accountId}/{@code _links}, omits {@code documentNumber} and uses a formatted account
     * number). Treat it as an example only.
     */
    private static final String EXAMPLE_ACCOUNT_RESPONSE =
            """
    {
      "accountId":     "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
      "accountNumber": "0001-2345-6789",
      "type":          "CHECKING",
      "holderName":    "Jane Doe",
      "email":         "jane.doe@example.com",
      "status":        "ACTIVE",
      "balance":       1500.00,
      "currency":      "USD",
      "createdAt":     "2024-06-15T09:00:00Z",
      "_links": {
        "self":         { "href": "/accounts/9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d" },
        "transactions": { "href": "/accounts/9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d/transactions" }
      }
    }
    """;

    /**
     * Example body documented for a validation failure.
     *
     * <p>Shown as RFC 7807, but the handler returns an {@code ErrorResponse} with {@code 422
     * VALIDATION_ERROR} for bean-validation failures.
     */
    private static final String EXAMPLE_400 =
            """
    {
      "type":     "https://banking.example.com/problems/validation-error",
      "title":    "Validation Failed",
      "status":   400,
      "detail":   "holderName: must not be blank",
      "instance": "/accounts"
    }
    """;

    /**
     * Example body documented for a missing or expired credential.
     *
     * <p>Shown as RFC 7807; the entry point writes its own JSON payload.
     */
    private static final String EXAMPLE_401 =
            """
    {
      "type":   "https://banking.example.com/problems/unauthorized",
      "title":  "Unauthorized",
      "status": 401,
      "detail": "Bearer token is missing or has expired."
    }
    """;

    /**
     * Example body documented for an unknown account.
     *
     * <p>Also the response when the account exists but belongs to another user; the real body is an
     * {@code ErrorResponse} with code {@code BANKING_ACC_001}.
     */
    private static final String EXAMPLE_404 =
            """
    {
      "type":     "https://banking.example.com/problems/account-not-found",
      "title":    "Account Not Found",
      "status":   404,
      "detail":   "No account exists with id '9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d'.",
      "instance": "/accounts/9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
    }
    """;

    /**
     * Example body documented for a duplicate document number.
     *
     * <p>The example masks the document, but the real message and context carry the full value.
     */
    private static final String EXAMPLE_409 =
            """
    {
      "type":     "https://banking.example.com/problems/account-already-exists",
      "title":    "Account Already Exists",
      "status":   409,
      "detail":   "An account for document '***456789' already exists.",
      "instance": "/accounts"
    }
    """;

    /**
     * Example body documented for an illegal status transition.
     *
     * <p>The {@code detail} names an action ({@code UNBLOCK}) that does not exist; the real action
     * names are {@code BLOCK_ACCOUNT_USAGE}, {@code UNBLOCK_ACCOUNT_USAGE} and {@code
     * CLOSE_ACCOUNT}.
     */
    private static final String EXAMPLE_422_TRANSITION =
            """
    {
      "type":     "https://banking.example.com/problems/invalid-status-transition",
      "title":    "Invalid Status Transition",
      "status":   422,
      "detail":   "Cannot apply action UNBLOCK to an account with status ACTIVE.",
      "instance": "/accounts/9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d/block"
    }
    """;

    /**
     * Example body documented for a closed account.
     *
     * <p>{@code account-not-operable} is not a real fault code: closing an already closed account
     * fails in {@code Account.requireActive()} with {@code BANKING_ACC_021} (HTTP 403), not 422.
     */
    private static final String EXAMPLE_422_CLOSED =
            """
    {
      "type":     "https://banking.example.com/problems/account-not-operable",
      "title":    "Account Not Operable",
      "status":   422,
      "detail":   "Account '9b1deb4d-...' is CLOSED and cannot be modified.",
      "instance": "/accounts/9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d/block"
    }
    """;

    /**
     * Service that owns account creation, lookup and status transitions; this controller only
     * resolves the caller and maps results to HTTP.
     */
    private final AccountService accountService;

    /**
     * Opens a new bank account owned by the authenticated user.
     *
     * <p>Delegates to {@link AccountService#openAccount(CreateAccountRequest, UUID)} and answers
     * {@code 201 Created} with {@code Location: /accounts/{id}}. The caller becomes the owner
     * ({@code createdBy}), which is what later authorises lookups and transitions.
     *
     * <p>Not idempotent: replaying the same body fails with {@code 409} because the document
     * already has an account.
     *
     * @param request the account creation request, checked by bean validation and again by its
     *     compact constructor
     * @param authenticatedUser the authenticated principal, never {@code null}
     * @return {@code 201 Created} with the account response and a {@code Location} header
     */
    @PostMapping
    @Operation(
            summary = "Open a new bank account",
            description =
                    """
      Creates a new bank account for a customer and records an initial ledger state.

      **Flow**
      1. The request payload is validated (holder name, email, document number, account type).
      2. Duplicate document numbers are rejected — one account per document.
      3. A unique account number is generated and the account is persisted in `ACTIVE` status.
      4. An `AccountResponse` is returned containing the new account ID and a self-link.

      **Related endpoints**
      - Retrieve this account later: `GET /accounts/{accountId}`
      - Make a first deposit:        `POST /transactions/deposit`
      """)
    @ApiResponses({
        @ApiResponse(
                responseCode = "201",
                description =
                        "Account opened successfully. "
                                + "The `Location` header points to the created account resource.",
                headers =
                        @Header(
                                name = "Location",
                                description =
                                        "URI of the newly created account, e.g. `/accounts/{accountId}`",
                                schema = @Schema(type = "string", format = "uri")),
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = AccountResponse.class),
                                examples =
                                        @ExampleObject(
                                                name = "Successful account opening",
                                                value = EXAMPLE_ACCOUNT_RESPONSE))),
        @ApiResponse(
                responseCode = "400",
                description =
                        """
        Validation failure. Common causes:
        - `holderName` is missing or blank
        - `email` is missing, blank, or not a valid e-mail address
        - `documentNumber` is missing, blank, or fails format validation
        - `type` is null or not a recognised account type
        """,
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Validation error",
                                                value = EXAMPLE_400))),
        @ApiResponse(
                responseCode = "401",
                description = "Missing or expired Bearer token.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Unauthorized",
                                                value = EXAMPLE_401))),
        @ApiResponse(
                responseCode = "409",
                description = "An account already exists for the supplied `documentNumber`.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Account already exists",
                                                value = EXAMPLE_409)))
    })
    public ResponseEntity<AccountResponse> openAccount(
            @Valid @RequestBody CreateAccountRequest request,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        UUID userId = authenticatedUser.getUserIdAsUUID();

        AccountResponse response = accountService.openAccount(request, userId);

        URI location = URI.create("/accounts/" + response.id());

        return ResponseEntity.created(location).body(response);
    }

    /**
     * Retrieves account details for the authenticated user.
     *
     * <p>The account is returned only to its creator. Any other caller receives the same {@code
     * 404} as for a missing account, so the endpoint does not disclose whether an ID exists.
     *
     * @param accountId the UUID of the account to retrieve
     * @param authenticatedUser the authenticated principal, never {@code null}
     * @return {@code 200 OK} with the account response
     */
    @GetMapping("/{accountId}")
    @Operation(
            summary = "Retrieve account details",
            description =
                    """
      Returns the current state of an account including its balance, status, holder
      information, and HATEOAS links.

      **Related endpoints**
      - Transaction history: `GET /accounts/{accountId}/transactions`
      - Deposit funds:       `POST /transactions/deposit`
      """)
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Account found and returned successfully.",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = AccountResponse.class),
                                examples =
                                        @ExampleObject(
                                                name = "Account details",
                                                value = EXAMPLE_ACCOUNT_RESPONSE))),
        @ApiResponse(
                responseCode = "401",
                description = "Missing or expired Bearer token.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Unauthorized",
                                                value = EXAMPLE_401))),
        @ApiResponse(
                responseCode = "404",
                description = "No account found for the supplied `accountId`.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Account not found",
                                                value = EXAMPLE_404)))
    })
    public ResponseEntity<AccountResponse> findById(
            @Parameter(
                            description = "UUID of the account to retrieve.",
                            required = true,
                            example = "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d")
                    @PathVariable
                    UUID accountId,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        UUID userId = authenticatedUser.getUserIdAsUUID();

        AccountResponse response = accountService.findById(accountId, userId);

        return ResponseEntity.ok(response);
    }

    /**
     * Blocks an account, transitioning it from {@code ACTIVE} to {@code BLOCKED}.
     *
     * <p>Delegates to {@link AccountService#applyStatusAction} with {@link
     * AccountAction#BLOCK_ACCOUNT_USAGE}. Optimistic-lock conflicts are retried, three attempts by
     * default with exponential backoff and jitter ({@code banking.retry.max-attempts}); no other
     * failure is retried.
     *
     * <p>Repeating the call after the account is blocked fails with {@code 403} ({@code
     * BANKING_ACC_021}), not {@code 422} as the response description below suggests.
     *
     * @param accountId the UUID of the account to block
     * @param authenticatedUser the authenticated principal, never {@code null}
     * @return {@code 200 OK} with the updated account response
     */
    @PostMapping("/{accountId}/block")
    @Operation(
            summary = "Block an account",
            description =
                    """
      Transitions the account to `BLOCKED` status, preventing any further deposits,
      withdrawals, or transfers until it is unblocked.

      **Flow**
      1. The account is looked up; `404` is returned if not found.
      2. The state transition `ACTIVE → BLOCKED` is validated.
      3. The status is persisted; optimistic-lock conflicts are retried automatically
         (up to 3 attempts with exponential back-off).

      **Related endpoints**
      - Unblock this account: `POST /accounts/{accountId}/unblock`
      - Close this account:   `POST /accounts/{accountId}/close`
      """)
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Account blocked successfully.",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = AccountResponse.class),
                                examples =
                                        @ExampleObject(
                                                name = "Blocked account",
                                                value =
                                                        """
            {
              "accountId":     "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
              "accountNumber": "0001-2345-6789",
              "type":          "CHECKING",
              "holderName":    "Jane Doe",
              "email":         "jane.doe@example.com",
              "status":        "BLOCKED",
              "balance":       1500.00,
              "currency":      "USD",
              "createdAt":     "2024-06-15T09:00:00Z",
              "_links": {
                "self":         { "href": "/accounts/9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d" },
                "transactions": { "href": "/accounts/9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d/transactions" }
              }
            }
            """))),
        @ApiResponse(
                responseCode = "401",
                description = "Missing or expired Bearer token.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Unauthorized",
                                                value = EXAMPLE_401))),
        @ApiResponse(
                responseCode = "404",
                description = "No account found for the supplied `accountId`.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Account not found",
                                                value = EXAMPLE_404))),
        @ApiResponse(
                responseCode = "422",
                description =
                        """
        Business rule violation. Possible reasons:
        - Account is already `BLOCKED`
        - Account is `CLOSED` — terminal state, no transitions allowed
        """,
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples = {
                                    @ExampleObject(
                                            name = "Invalid status transition",
                                            value = EXAMPLE_422_TRANSITION),
                                    @ExampleObject(
                                            name = "Account closed",
                                            value = EXAMPLE_422_CLOSED)
                                }))
    })
    public ResponseEntity<AccountResponse> blockAccount(
            @Parameter(
                            description = "UUID of the account to block.",
                            required = true,
                            example = "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d")
                    @PathVariable
                    UUID accountId,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        UUID userId = authenticatedUser.getUserIdAsUUID();
        AccountResponse response =
                accountService.applyStatusAction(
                        accountId, userId, AccountAction.BLOCK_ACCOUNT_USAGE);

        return ResponseEntity.ok(response);
    }

    /**
     * Unblocks an account, transitioning it from {@code BLOCKED} back to {@code ACTIVE}.
     *
     * <p>Delegates to {@link AccountService#applyStatusAction} with {@link
     * AccountAction#UNBLOCK_ACCOUNT_USAGE}. Any status other than {@code BLOCKED} — including
     * {@code CLOSED} — is rejected with {@code 422} ({@code BANKING_ACC_022}).
     *
     * @param accountId the UUID of the account to unblock
     * @param authenticatedUser the authenticated principal, never {@code null}
     * @return {@code 200 OK} with the updated account response
     */
    @PostMapping("/{accountId}/unblock")
    @Operation(
            summary = "Unblock an account",
            description =
                    """
      Transitions the account from `BLOCKED` back to `ACTIVE` status, restoring full
      transaction capabilities.

      **Flow**
      1. The account is looked up; `404` is returned if not found.
      2. The state transition `BLOCKED → ACTIVE` is validated.
      3. The status is persisted; optimistic-lock conflicts are retried automatically.

      **Related endpoints**
      - Block this account:  `POST /accounts/{accountId}/block`
      - Close this account:  `POST /accounts/{accountId}/close`
      """)
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Account unblocked successfully.",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = AccountResponse.class),
                                examples =
                                        @ExampleObject(
                                                name = "Unblocked account",
                                                value = EXAMPLE_ACCOUNT_RESPONSE))),
        @ApiResponse(
                responseCode = "401",
                description = "Missing or expired Bearer token.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Unauthorized",
                                                value = EXAMPLE_401))),
        @ApiResponse(
                responseCode = "404",
                description = "No account found for the supplied `accountId`.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Account not found",
                                                value = EXAMPLE_404))),
        @ApiResponse(
                responseCode = "422",
                description =
                        """
        Business rule violation. Possible reasons:
        - Account is already `ACTIVE` — it was never blocked
        - Account is `CLOSED` — terminal state, no transitions allowed
        """,
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples = {
                                    @ExampleObject(
                                            name = "Invalid status transition",
                                            value = EXAMPLE_422_TRANSITION),
                                    @ExampleObject(
                                            name = "Account closed",
                                            value = EXAMPLE_422_CLOSED)
                                }))
    })
    public ResponseEntity<AccountResponse> unblockAccount(
            @Parameter(
                            description = "UUID of the account to unblock.",
                            required = true,
                            example = "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d")
                    @PathVariable
                    UUID accountId,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        UUID userId = authenticatedUser.getUserIdAsUUID();
        AccountResponse response =
                accountService.applyStatusAction(
                        accountId, userId, AccountAction.UNBLOCK_ACCOUNT_USAGE);

        return ResponseEntity.ok(response);
    }

    /**
     * Closes an account, transitioning it to the terminal {@code CLOSED} status.
     *
     * <p>Delegates to {@link AccountService#applyStatusAction} with {@link
     * AccountAction#CLOSE_ACCOUNT}. Only an {@code ACTIVE} account with a zero balance can be
     * closed: a {@code BLOCKED} or {@code CLOSED} account fails with {@code 403} ({@code
     * BANKING_ACC_021}), and a positive balance fails with {@code 422} ({@code BANKING_ACC_031}).
     * The operation is irreversible.
     *
     * @param accountId the UUID of the account to close
     * @param authenticatedUser the authenticated principal, never {@code null}
     * @return {@code 200 OK} with the updated account response
     */
    @PostMapping("/{accountId}/close")
    @Operation(
            summary = "Close an account",
            description =
                    """
      Permanently transitions the account to `CLOSED` status. This is a terminal
      state — a closed account cannot be reopened, blocked, or unblocked.

      **Flow**
      1. The account is looked up; `404` is returned if not found.
      2. The state transition `ACTIVE | BLOCKED → CLOSED` is validated.
      3. The status is persisted; optimistic-lock conflicts are retried automatically.

      **Warning:** This action is irreversible. Ensure any remaining balance has
      been withdrawn before closing.

      **Related endpoints**
      - Retrieve account balance before closing: `GET /accounts/{accountId}`
      - Withdraw remaining balance:              `POST /transactions/withdrawal`
      """)
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Account closed successfully.",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = AccountResponse.class),
                                examples =
                                        @ExampleObject(
                                                name = "Closed account",
                                                value =
                                                        """
            {
              "accountId":     "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
              "accountNumber": "0001-2345-6789",
              "type":          "CHECKING",
              "holderName":    "Jane Doe",
              "email":         "jane.doe@example.com",
              "status":        "CLOSED",
              "balance":       0.00,
              "currency":      "USD",
              "createdAt":     "2024-06-15T09:00:00Z",
              "_links": {
                "self":         { "href": "/accounts/9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d" },
                "transactions": { "href": "/accounts/9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d/transactions" }
              }
            }
            """))),
        @ApiResponse(
                responseCode = "401",
                description = "Missing or expired Bearer token.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Unauthorized",
                                                value = EXAMPLE_401))),
        @ApiResponse(
                responseCode = "404",
                description = "No account found for the supplied `accountId`.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Account not found",
                                                value = EXAMPLE_404))),
        @ApiResponse(
                responseCode = "422",
                description = "Account is already `CLOSED` — it cannot be closed again.",
                content =
                        @Content(
                                mediaType = "application/problem+json",
                                schema = @Schema(implementation = ProblemDetail.class),
                                examples =
                                        @ExampleObject(
                                                name = "Account closed",
                                                value = EXAMPLE_422_CLOSED)))
    })
    public ResponseEntity<AccountResponse> closeAccount(
            @Parameter(
                            description = "UUID of the account to close.",
                            required = true,
                            example = "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d")
                    @PathVariable
                    UUID accountId,
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        UUID userId = authenticatedUser.getUserIdAsUUID();
        AccountResponse response =
                accountService.applyStatusAction(accountId, userId, AccountAction.CLOSE_ACCOUNT);

        return ResponseEntity.ok(response);
    }
}
