package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.model.Payment;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

/** In-memory record of Idempotency-Key requests. Keys never expire and are not scoped per merchant. */
@Repository
public class IdempotencyStore {

  /** What ended the request: a Payment, or the exception thrown. Exactly one is set. */
  public record Outcome(Payment payment, RuntimeException failure) {

    public static Outcome success(Payment payment) {
      return new Outcome(payment, null);
    }

    public static Outcome failure(RuntimeException failure) {
      return new Outcome(null, failure);
    }
  }

  /** The outcome is null while the first request is still in progress. */
  public record Entry(String fingerprint, Outcome outcome) {
  }

  private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

  /** Returns the existing entry, or null if this call reserved the key. */
  public Entry reserve(String key, String fingerprint) {
    return entries.putIfAbsent(key, new Entry(fingerprint, null));
  }

  public void complete(String key, Outcome outcome) {
    entries.computeIfPresent(key, (k, entry) -> new Entry(entry.fingerprint(), outcome));
  }
}
