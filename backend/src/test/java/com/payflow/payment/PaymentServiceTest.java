package com.payflow.payment;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.payflow.account.AccountBalanceService;
import com.payflow.ledger.LedgerEntry;
import com.payflow.ledger.LedgerRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.web.server.ResponseStatusException;

class PaymentServiceTest {
    private PaymentRepository payments;
    private LedgerRepository ledger;
    private AccountBalanceService accounts;
    private MongoTemplate mongo;
    private PaymentService service;
    private final CreatePaymentRequest request =
            new CreatePaymentRequest("buyer-1", "merchant-1", new BigDecimal("42.50"), "USD");

    @BeforeEach
    void setup() {
        payments = mock(PaymentRepository.class);
        ledger = mock(LedgerRepository.class);
        accounts = mock(AccountBalanceService.class);
        mongo = mock(MongoTemplate.class);
        service = new PaymentService(payments, ledger, accounts, mongo);
        when(payments.insert(any(Payment.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void createsPaymentWithoutPostingUntilCapture() {
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.empty());

        Payment created = service.create("demo", "key", request);

        assertEquals("CREATED", created.status());
        assertEquals(new BigDecimal("42.50"), created.amount());
        assertNotNull(created.requestFingerprint());
        verify(ledger, never()).insert(anyList());
    }

    @Test
    void identicalRetryReturnsSameRecordWithoutNewLedgerRows() {
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.empty());
        Payment previous = service.create("demo", "key", request);
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.of(previous));

        Payment replay = service.create("demo", "key", new CreatePaymentRequest(
                "buyer-1", "merchant-1", new BigDecimal("42.5"), "USD"));

        assertEquals(previous.id(), replay.id());
        verify(payments, times(1)).insert(any(Payment.class));
        verifyNoInteractions(ledger);
    }

    @Test
    void changedPayloadOnSameKeyIsRejected() {
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.empty());
        Payment previous = service.create("demo", "key", request);
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.of(previous));

        assertThrows(ResponseStatusException.class, () -> service.create("demo", "key",
                new CreatePaymentRequest("buyer-1", "merchant-2", new BigDecimal("42.50"), "USD")));
    }

    @Test
    void delimiterInAccountNamesCannotMakeDifferentRequestsReplayAsEqual() {
        CreatePaymentRequest first = new CreatePaymentRequest("buyer|account", "merchant",
                new BigDecimal("42.50"), "USD");
        CreatePaymentRequest different = new CreatePaymentRequest("buyer", "account|merchant",
                new BigDecimal("42.50"), "USD");
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.empty());
        Payment previous = service.create("demo", "key", first);
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.of(previous));

        assertThrows(ResponseStatusException.class, () -> service.create("demo", "key", different));
    }

    @Test
    void selfTransferIsRejected() {
        assertThrows(ResponseStatusException.class, () -> service.create("demo", "key",
                new CreatePaymentRequest("buyer-1", "buyer-1", new BigDecimal("42.50"), "USD")));
        verifyNoInteractions(payments, ledger, accounts, mongo);
    }

    @Test
    void authorizationPlacesOneSourceHold() {
        Payment created = payment("CREATED");
        Payment authorized = payment("AUTHORIZED");
        when(payments.findByIdAndMerchantId("payment-1", "demo")).thenReturn(Optional.of(created));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Payment.class)))
                .thenReturn(authorized);

        Payment result = service.authorize("demo", "payment-1");

        assertEquals("AUTHORIZED", result.status());
        verify(accounts).hold("demo", "buyer-1", "USD", new BigDecimal("42.50"));
        verifyNoInteractions(ledger);
    }

    @Test
    void captureConsumesHoldAndWritesBalancedJournal() {
        Payment authorized = payment("AUTHORIZED");
        Payment captured = payment("CAPTURED");
        when(payments.findByIdAndMerchantId("payment-1", "demo")).thenReturn(Optional.of(authorized));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Payment.class)))
                .thenReturn(captured);

        Payment result = service.capture("demo", "payment-1");

        assertEquals("CAPTURED", result.status());
        verify(accounts).capture("demo", "buyer-1", "merchant-1", "USD", new BigDecimal("42.50"));
        ArgumentCaptor<List<LedgerEntry>> captor = ArgumentCaptor.forClass(List.class);
        verify(ledger).insert(captor.capture());
        List<LedgerEntry> entries = captor.getValue();
        assertEquals(2, entries.size());
        assertEquals("DEBIT", entries.get(0).direction());
        assertEquals("CREDIT", entries.get(1).direction());
        assertEquals(entries.get(0).amount(), entries.get(1).amount());
        assertEquals("payment-1", entries.get(0).paymentId());
        assertEquals("payment-1", entries.get(1).paymentId());
    }

    @Test
    void settlementReleasesDestinationHold() {
        Payment captured = payment("CAPTURED");
        Payment settled = payment("SETTLED");
        when(payments.findByIdAndMerchantId("payment-1", "demo")).thenReturn(Optional.of(captured));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Payment.class)))
                .thenReturn(settled);

        Payment result = service.settle("demo", "payment-1");

        assertEquals("SETTLED", result.status());
        verify(accounts).settle("demo", "merchant-1", "USD", new BigDecimal("42.50"));
        verifyNoInteractions(ledger);
    }

    @Test
    void cancellationReleasesAnAuthorizationHold() {
        Payment authorized = payment("AUTHORIZED");
        Payment cancelled = payment("CANCELLED");
        when(payments.findByIdAndMerchantId("payment-1", "demo")).thenReturn(Optional.of(authorized));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Payment.class)))
                .thenReturn(cancelled);

        Payment result = service.cancel("demo", "payment-1");

        assertEquals("CANCELLED", result.status());
        verify(accounts).releaseHold("demo", "buyer-1", "USD", new BigDecimal("42.50"));
    }

    @Test
    void cannotCaptureBeforeAuthorization() {
        when(payments.findByIdAndMerchantId("payment-1", "demo")).thenReturn(Optional.of(payment("CREATED")));

        assertThrows(ResponseStatusException.class, () -> service.capture("demo", "payment-1"));

        verifyNoInteractions(accounts, ledger, mongo);
    }

    private Payment payment(String status) {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        return new Payment("payment-1", "demo", "key", "fingerprint", "buyer-1", "merchant-1",
                new BigDecimal("42.50"), "USD", status, now, now, null, null, null);
    }
}
