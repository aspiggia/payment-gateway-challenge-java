package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.BankOutcomeUnknownException;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.exception.IdempotencyConflictException;
import com.checkout.payment.gateway.exception.IdempotencyRequestInProgressException;
import com.checkout.payment.gateway.exception.InvalidPaymentRequestException;
import com.checkout.payment.gateway.exception.PaymentNotFoundException;
import com.checkout.payment.gateway.model.BankPaymentRequest;
import com.checkout.payment.gateway.model.BankPaymentResponse;
import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.repository.IdempotencyStore;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PaymentGatewayService {

  private static final Logger LOG = LoggerFactory.getLogger(PaymentGatewayService.class);

  private static final String HMAC_ALGORITHM = "HmacSHA256";

  private final PaymentsRepository paymentsRepository;
  private final BankClient bankClient;
  private final PaymentRequestValidator validator;
  private final IdempotencyStore idempotencyStore;
  private final MeterRegistry meterRegistry;
  private final Timer bankTimer;
  // Random per process, never persisted or logged.
  private final byte[] fingerprintKey = new byte[32];

  public PaymentGatewayService(PaymentsRepository paymentsRepository, BankClient bankClient,
      PaymentRequestValidator validator, IdempotencyStore idempotencyStore,
      MeterRegistry meterRegistry) {
    this.meterRegistry = meterRegistry;
    this.bankTimer = meterRegistry.timer("bank.call.duration");
    this.idempotencyStore = idempotencyStore;
    new SecureRandom().nextBytes(fingerprintKey);
    this.paymentsRepository = paymentsRepository;
    this.bankClient = bankClient;
    this.validator = validator;
  }

  public Payment getPaymentById(UUID id) {
    return paymentsRepository.get(id).orElseThrow(() -> new PaymentNotFoundException(id));
  }

  public Payment processPayment(PostPaymentRequest request, String idempotencyKey) {
    validate(request, idempotencyKey);
    if (idempotencyKey == null) {
      return authorizeAndStore(request);
    }
    String fingerprint = fingerprint(request);
    IdempotencyStore.Entry existing = idempotencyStore.reserve(idempotencyKey, fingerprint);
    if (existing != null) {
      return replay(existing, fingerprint);
    }
    try {
      Payment payment = authorizeAndStore(request);
      idempotencyStore.complete(idempotencyKey, IdempotencyStore.Outcome.success(payment));
      return payment;
    } catch (RuntimeException e) {
      // Stored so the key is never left in progress; the merchant must use a new key to retry.
      idempotencyStore.complete(idempotencyKey, IdempotencyStore.Outcome.failure(e));
      throw e;
    }
  }

  private void validate(PostPaymentRequest request, String idempotencyKey) {
    List<ErrorResponse.FieldError> errors = new ArrayList<>(validator.validate(request));
    errors.addAll(validator.validateIdempotencyKey(idempotencyKey));
    if (!errors.isEmpty()) {
      countOutcome("rejected");
      LOG.info("Payment outcome=Rejected errors={}", errors.size());
      throw new InvalidPaymentRequestException(errors);
    }
  }

  private Payment replay(IdempotencyStore.Entry existing, String fingerprint) {
    if (!existing.fingerprint().equals(fingerprint)) {
      throw new IdempotencyConflictException();
    }
    IdempotencyStore.Outcome outcome = existing.outcome();
    if (outcome == null) {
      throw new IdempotencyRequestInProgressException();
    }
    if (outcome.failure() != null) {
      throw outcome.failure();
    }
    return outcome.payment();
  }

  private Payment authorizeAndStore(PostPaymentRequest request) {
    long start = System.nanoTime();
    BankPaymentResponse bankResponse;
    try {
      bankResponse = bankClient.authorize(toBankRequest(request));
    } catch (BankUnavailableException e) {
      countOutcome("bank_unavailable");
      throw e;
    } catch (BankOutcomeUnknownException e) {
      countOutcome("bank_outcome_unknown");
      throw e;
    } finally {
      bankTimer.record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
    }
    long latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    Payment payment = toPayment(request, bankResponse);
    paymentsRepository.add(payment);
    countOutcome(payment.status().getName().toLowerCase(Locale.ROOT));
    LOG.info("Payment outcome={} payment_id={} bank_latency_ms={}", payment.status().getName(),
        payment.id(), latencyMs);
    return payment;
  }

  private void countOutcome(String outcome) {
    meterRegistry.counter("payments", "outcome", outcome).increment();
  }

  // HMAC, not a plain hash: card number and CVV are low-entropy and could be brute-forced from a hash.
  private String fingerprint(PostPaymentRequest request) {
    String data = String.join("|", request.cardNumber(), request.cvv(),
        String.valueOf(request.expiryMonth()), String.valueOf(request.expiryYear()),
        request.currency(), String.valueOf(request.amount()));
    try {
      Mac mac = Mac.getInstance(HMAC_ALGORITHM);
      mac.init(new SecretKeySpec(fingerprintKey, HMAC_ALGORITHM));
      return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HMAC-SHA256 is not available", e);
    }
  }

  private BankPaymentRequest toBankRequest(PostPaymentRequest request) {
    String expiryDate = String.format("%02d/%d", request.expiryMonth(), request.expiryYear());
    return new BankPaymentRequest(request.cardNumber(), expiryDate, request.currency(),
        request.amount(), request.cvv());
  }

  private Payment toPayment(PostPaymentRequest request, BankPaymentResponse bankResponse) {
    String cardNumber = request.cardNumber();
    String lastFour = cardNumber.substring(cardNumber.length() - 4);
    PaymentStatus status =
        bankResponse.authorized() ? PaymentStatus.AUTHORIZED : PaymentStatus.DECLINED;
    String authorizationCode = bankResponse.authorized() ? bankResponse.authorizationCode() : "";
    return new Payment(UUID.randomUUID(), status, lastFour, request.expiryMonth(),
        request.expiryYear(), request.currency(), request.amount(), authorizationCode);
  }
}
