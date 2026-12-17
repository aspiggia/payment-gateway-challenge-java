# Glossary

- **Payment**: a merchant's request to charge a card, and its stored result.
- **Merchant**: the API client of the gateway.
- **Acquiring bank** (`Bank` in code): the downstream that authorises the payment; here the Mountebank simulator.
- **Payment status**: `Authorized` or `Declined`, set when the bank answered. These are the only statuses a Payment can have.
- **Rejected**: the outcome of a request the gateway refused because the input was invalid. The bank is not called and no Payment is created, so there is no id and nothing to retrieve.
- **Masked card**: only the last four digits of the card number ever leave the gateway.
- **Idempotency key**: a value the merchant sends in the `Idempotency-Key` header so that retrying the same request doesn't create a second payment.
