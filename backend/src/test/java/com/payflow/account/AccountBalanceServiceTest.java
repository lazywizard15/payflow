package com.payflow.account;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AccountBalanceServiceTest {
    private MongoTemplate mongo;
    private AccountRepository accounts;
    private AccountBalanceService service;

    @BeforeEach
    void setup() {
        mongo = mock(MongoTemplate.class);
        accounts = mock(AccountRepository.class);
        service = new AccountBalanceService(mongo, accounts);
    }

    @Test
    void holdIsScopedToMerchantAccountCurrencyAndSufficientAvailableFunds() {
        Account account = account("buyer-1", "957.50", "42.50");
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Account.class)))
                .thenReturn(account);

        Account result = service.hold("demo-shop", "buyer-1", "USD", new BigDecimal("42.50"));

        assertSame(account, result);
        ArgumentCaptor<Query> queryCaptor = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<Update> updateCaptor = ArgumentCaptor.forClass(Update.class);
        verify(mongo).findAndModify(queryCaptor.capture(), updateCaptor.capture(),
                any(FindAndModifyOptions.class), eq(Account.class));
        Document query = queryCaptor.getValue().getQueryObject();
        assertEquals("demo-shop", query.getString("merchantId"));
        assertEquals("buyer-1", query.getString("accountNumber"));
        assertEquals("USD", query.getString("currency"));
        Document availableCondition = (Document) query.get("availableBalance");
        assertEquals(new BigDecimal("42.50"), availableCondition.get("$gte"));
        Document increments = (Document) updateCaptor.getValue().getUpdateObject().get("$inc");
        assertEquals(new BigDecimal("-42.50"), increments.get("availableBalance"));
        assertEquals(new BigDecimal("42.50"), increments.get("heldBalance"));
        verifyNoInteractions(accounts);
    }

    @Test
    void insufficientFundsDoNotUpdateAndReturnConflict() {
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Account.class)))
                .thenReturn(null);
        when(accounts.findByMerchantIdAndAccountNumberAndCurrency("demo-shop", "buyer-1", "USD"))
                .thenReturn(Optional.of(account("buyer-1", "10.00", "0.00")));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.hold("demo-shop", "buyer-1", "USD", new BigDecimal("42.50")));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(mongo).findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Account.class));
    }

    @Test
    void missingAccountReturnsNotFound() {
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Account.class)))
                .thenReturn(null);
        when(accounts.findByMerchantIdAndAccountNumberAndCurrency("other-merchant", "buyer-1", "USD"))
                .thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.hold("other-merchant", "buyer-1", "USD", new BigDecimal("5.00")));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void captureMovesSourceHoldToDestinationHoldUntilSettlement() {
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Account.class)))
                .thenReturn(account("buyer-1", "957.50", "0.00"))
                .thenReturn(account("merchant-1", "0.00", "42.50"));

        service.capture("demo-shop", "buyer-1", "merchant-1", "USD", new BigDecimal("42.50"));

        ArgumentCaptor<Update> updateCaptor = ArgumentCaptor.forClass(Update.class);
        verify(mongo, times(2)).findAndModify(any(Query.class), updateCaptor.capture(),
                any(FindAndModifyOptions.class), eq(Account.class));
        Document sourceIncrements = (Document) updateCaptor.getAllValues().get(0).getUpdateObject().get("$inc");
        assertEquals(new BigDecimal("-42.50"), sourceIncrements.get("heldBalance"));
        assertEquals(BigDecimal.ZERO, sourceIncrements.get("availableBalance"));
        Document destinationIncrements = (Document) updateCaptor.getAllValues().get(1).getUpdateObject().get("$inc");
        assertEquals(new BigDecimal("42.50"), destinationIncrements.get("heldBalance"));
        assertEquals(BigDecimal.ZERO, destinationIncrements.get("availableBalance"));
    }

    private Account account(String number, String available, String held) {
        return new Account("id-" + number, "demo-shop", number, "USD",
                new BigDecimal(available), new BigDecimal(held), Instant.parse("2026-01-01T00:00:00Z"));
    }
}
