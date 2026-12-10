package com.novabank.wallet.error;

/**
 * The idempotency reservation this request held no longer belongs to it: another request reclaimed
 * the key while this one was in flight. Thrown inside the money transaction so that transaction
 * rolls back whole — it is the fence that makes a reclaimed key impossible to complete twice.
 */
public class FenceLostException extends IllegalStateException {

    public FenceLostException(String message) {
        super(message);
    }
}
