package com.payflow.payment;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.payflow.ledger.LedgerEntry;
import com.payflow.ledger.LedgerRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class PaymentServiceTest {
    private PaymentRepository payments;
    private LedgerRepository ledger;
    private PaymentService service;
    private final CreatePaymentRequest request =
            new CreatePaymentRequest("buyer-1", "merchant-1", new BigDecimal("42.50"), "USD");

    @BeforeEach
    void setup() {
        payments = mock(PaymentRepository.class);
        ledger = mock(LedgerRepository.class);
        service = new PaymentService(payments, ledger);
    }

    @Test
    void createsBalancedJournal() {
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.empty());
        Payment created = service.create("demo", "key", request);
        assertEquals("COMPLETED", created.status());
        ArgumentCaptor<List<LedgerEntry>> captor = ArgumentCaptor.forClass(List.class);
        verify(ledger).insert(captor.capture());
        var entries = captor.getValue();
        assertEquals(2, entries.size());
        assertEquals("DEBIT", entries.get(0).direction());
        assertEquals("CREDIT", entries.get(1).direction());
        assertEquals(entries.get(0).amount(), entries.get(1).amount());
        assertEquals(created.id(), entries.get(0).paymentId());
        assertEquals(created.id(), entries.get(1).paymentId());
    }

    @Test
    void identicalRetryReturnsSameRecordWithoutNewLedgerRows() {
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.empty());
        Payment previous = service.create("demo", "key", request);
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.of(previous));
        Payment replay = service.create("demo", "key", request);
        assertEquals(previous.id(), replay.id());
        verify(ledger, times(1)).insert(anyList());
    }

    @Test
    void changedPayloadOnSameKeyIsRejected() {
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.empty());
        Payment previous = service.create("demo", "key", request);
        when(payments.findByMerchantIdAndIdempotencyKey("demo", "key")).thenReturn(Optional.of(previous));
        assertThrows(ResponseStatusException.class, () ->
            service.create("demo", "key", new CreatePaymentRequest(
                    "buyer-1", "merchant-2", new BigDecimal("42.50"), "USD")));
    }

    @Test
    void selfTransferIsRejected() {
        assertThrows(ResponseStatusException.class, () ->
            service.create("demo", "key", new CreatePaymentRequest(
                    "buyer-1", "buyer-1", new BigDecimal("42.50"), "USD")));
        verifyNoInteractions(payments, ledger);
    }
}
