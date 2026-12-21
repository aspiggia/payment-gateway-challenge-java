# Starter skeleton review

Issues found in the provided skeleton before implementation started (commit `78be4c6`). Each one is fixed as part of the solution, unless stated otherwise.

## Request and response models

| Where | Issue | Why it matters |
|---|---|---|
| `model/PostPaymentRequest` | Has `cardNumberLastFour` (`int`) instead of the full card number | The gateway can't validate the card or forward it to the bank |
| `model/PostPaymentRequest` | `cvv` is an `int` | Leading zeros are lost (`"012"` becomes `12`), and the 3-4 character check is impossible |
| `model/PostPaymentRequest` | `getExpiryDate()` formats with `%d/%d` | Produces `4/2025` instead of the bank's `04/2025` |
| `model/PostPaymentRequest` | `toString()` prints the CVV | Card data would end up in logs (PCI) |
| `model/PostPaymentRequest` | Primitive `int` fields | A missing field deserialises to `0`, so "required" can't be told apart from "zero" |
| `model/PostPaymentResponse`, `GetPaymentResponse` | `cardNumberLastFour` is an `int` | Leading zeros are lost (`"0123"` becomes `123`) |
| `model/PostPaymentResponse` | `toString()` says `GetPaymentResponse` | Copy-paste error, misleading in logs |
| `model/*` | Mutable classes with setters, two near-identical response classes | Records are simpler; the duplication invites drift |

## Controller and error handling

| Where | Issue | Why it matters |
|---|---|---|
| `controller/PaymentGatewayController` | `@RestController("api")` sets the bean name, not a path | There is no `/api` prefix despite what it looks like |
| `controller/PaymentGatewayController` | Path is `/payment/{id}` (singular); no POST endpoint | Inconsistent REST naming; the main requirement is missing |
| `controller/PaymentGatewayController` | GET returns `PostPaymentResponse` while `GetPaymentResponse` is unused | Wrong type for the endpoint |
| `exception/CommonExceptionHandler` | Every `EventProcessingException` becomes `404 "Page not found"` | Validation errors, bank failures and unknown ids can't be told apart |
| `exception/EventProcessingException` | Single generic exception, thrown for "Invalid ID" | Name doesn't describe the failure |

## Service, repository and configuration

| Where | Issue | Why it matters |
|---|---|---|
| `service/PaymentGatewayService` | `processPayment` only returns a random UUID | No validation, no bank call, nothing stored |
| `repository/PaymentsRepository` | Plain `HashMap` in a singleton bean | Not thread-safe under concurrent requests (`ConcurrentHashMap` needed) |
| `repository/PaymentsRepository` | Stores the API response DTO | Couples storage to the API contract |
| `configuration/ApplicationConfiguration` | 10 s connect and read timeouts on `RestTemplate` | Too long for a payment call; to be tuned and made configurable |
| `build.gradle` | Spring Boot 3.1.5 | Out of OSS support; `RestClient` needs 3.2+ |

## Tests

| Where | Issue | Why it matters |
|---|---|---|
| `PaymentGatewayControllerTest` | Uses expiry year 2024 | Fine for a stored payment, but would fail validation in a POST test |
| `PaymentGatewayControllerTest` | Asserts the `"Page not found"` message | Locks in the catch-all 404 behaviour above |

## Bank simulator (not to be changed, but the client must handle it)

- The two 400 responses use different keys: `errorMessage` (default response) and `error_message` (missing fields).
- The 503 response (card number ending in `0`) has an empty body `{}`.
- The simulator only checks that fields are present and looks at the last digit of the card number: it doesn't validate formats or dates, so all validation belongs to the gateway.
- `docker-compose.yml` uses the obsolete `version` key, and the brief says `docker-compose up` (Compose v1); `docker compose up` is the current command.
