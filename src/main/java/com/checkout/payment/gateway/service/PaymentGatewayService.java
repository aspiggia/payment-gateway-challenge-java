package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.enums.PaymentStatus;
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
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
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
  // Random per process, never persisted or logged.
  private final byte[] fingerprintKey = new byte[32];

  public PaymentGatewayService(PaymentsRepository paymentsRepository, BankClient bankClient,
      PaymentRequestValidator validator, IdempotencyStore idempotencyStore) {
    this.idempotencyStore = idempotencyStore;
    new SecureRandom().nextBytes(fingerprintKey);
    this.paymentsRepository = paymentsRepository;
    this.bankClient = bankClient;
    this.validator = validator;
  }

  public Payment getPaymentById(UUID id) {
    LOG.debug("Requesting access to to payment with ID {}", id);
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
    BankPaymentResponse bankResponse = bankClient.authorize(toBankRequest(request));
    Payment payment = toPayment(request, bankResponse);
    paymentsRepository.add(payment);
    LOG.info("Payment {} {}", payment.id(), payment.status().getName());
    return payment;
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
    PaymentStatus status = bankResponse.authorized() ? PaymentStatus.AUTHORIZED : PaymentStatus.DECLINED;
    String authorizationCode = bankResponse.authorized() ? bankResponse.authorizationCode() : "";
    return new Payment(UUID.randomUUID(), status, lastFour, request.expiryMonth(),
        request.expiryYear(), request.currency(), request.amount(), authorizationCode);
  }
}
