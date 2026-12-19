package com.checkout.payment.gateway.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.repository.IdempotencyStore.Entry;
import com.checkout.payment.gateway.repository.IdempotencyStore.Outcome;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class IdempotencyStoreTest {

  private final IdempotencyStore store = new IdempotencyStore();
  private final Payment payment = new Payment(UUID.randomUUID(), PaymentStatus.AUTHORIZED, "8877",
      4, 2030, "GBP", 100, "abc");

  @Test
  void reservingAnUnknownKeyReturnsNull() {
    assertThat(store.reserve("k1", "fp")).isNull();
  }

  @Test
  void reservingAKeyTwiceReturnsTheInProgressEntry() {
    store.reserve("k1", "fp");

    Entry existing = store.reserve("k1", "other");

    assertThat(existing.fingerprint()).isEqualTo("fp");
    assertThat(existing.outcome()).isNull();
  }

  @Test
  void completedKeyReplaysThePayment() {
    store.reserve("k1", "fp");
    store.complete("k1", Outcome.success(payment));

    Entry existing = store.reserve("k1", "fp");

    assertThat(existing.outcome().payment()).isEqualTo(payment);
    assertThat(existing.outcome().failure()).isNull();
  }

  @Test
  void completedKeyReplaysTheSameFailure() {
    RuntimeException failure = new BankUnavailableException("down");
    store.reserve("k1", "fp");
    store.complete("k1", Outcome.failure(failure));

    Entry existing = store.reserve("k1", "fp");

    assertThat(existing.outcome().failure()).isSameAs(failure);
    assertThat(existing.outcome().payment()).isNull();
  }

  @Test
  void differentKeysDoNotInterfere() {
    store.reserve("k1", "fp");

    assertThat(store.reserve("k2", "fp")).isNull();
  }

  @Test
  void onlyOneOfManyConcurrentReservationsOfTheSameKeyWins() throws Exception {
    int threads = 16;
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Entry>> results = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      Callable<Entry> task = () -> {
        start.await();
        return store.reserve("same", "fp");
      };
      results.add(pool.submit(task));
    }
    start.countDown();

    int winners = 0;
    for (Future<Entry> result : results) {
      if (result.get() == null) {
        winners++;
      }
    }
    pool.shutdown();

    assertThat(winners).isEqualTo(1);
  }
}
