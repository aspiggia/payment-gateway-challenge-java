package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.EventProcessingException;
import com.checkout.payment.gateway.model.BankPaymentRequest;
import com.checkout.payment.gateway.model.BankPaymentResponse;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PaymentGatewayService {

  private static final Logger LOG = LoggerFactory.getLogger(PaymentGatewayService.class);

  private final PaymentsRepository paymentsRepository;
  private final BankClient bankClient;

  public PaymentGatewayService(PaymentsRepository paymentsRepository, BankClient bankClient) {
    this.paymentsRepository = paymentsRepository;
    this.bankClient = bankClient;
  }

  public Payment getPaymentById(UUID id) {
    LOG.debug("Requesting access to to payment with ID {}", id);
    return paymentsRepository.get(id).orElseThrow(() -> new EventProcessingException("Invalid ID"));
  }

  public Payment processPayment(PostPaymentRequest request) {
    BankPaymentResponse bankResponse = bankClient.authorize(toBankRequest(request));
    Payment payment = toPayment(request, bankResponse);
    paymentsRepository.add(payment);
    LOG.info("Payment {} {}", payment.id(), payment.status().getName());
    return payment;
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
