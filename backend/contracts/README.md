# Event contracts

`wallet.transfer-completed.v1.json` is the one example of the Kafka payload that wallet-core
publishes (outbox) and notification-service consumes. Both services have a test against it:

- wallet-core `TransferConcurrencyTest` — the real outbox payload has exactly these keys.
- notification-service `TransferCompletedEventContractTest` — the consumer record has exactly these fields.

Changing the payload means changing this file, the producer and the consumer together
(or adding a `v2` topic and fixture).
