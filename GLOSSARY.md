# Glossary

- **Payment**: a merchant's request to charge a card, and its stored result.
- **Merchant**: the API client of the gateway.
- **Acquiring bank** (`Bank` in code): the downstream that authorises the payment; here the Mountebank simulator.
- **Payment status**: `Authorized` or `Declined` when the bank answered; `Rejected` when the gateway refused invalid input without calling the bank.
- **Masked card**: only the last four digits of the card number ever leave the gateway.
- **Idempotency key**: a value the merchant sends in the `Idempotency-Key` header so that retrying the same request doesn't create a second payment.
