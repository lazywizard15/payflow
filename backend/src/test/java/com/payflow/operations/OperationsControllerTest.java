package com.payflow.operations;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.payflow.account.Account;
import com.payflow.account.AccountRepository;
import com.payflow.account.CreateAccountRequest;
import com.payflow.payment.PaymentRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class OperationsControllerTest {
    private AccountRepository accounts;
    private OperationsController controller;

    @BeforeEach
    void setup() {
        accounts = mock(AccountRepository.class);
        controller = new OperationsController(mock(PaymentRepository.class), accounts);
    }

    @Test
    void createsMerchantScopedUsdDemoAccountWithSyntheticStartingBalance() {
        when(accounts.insert(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Account created = controller.createAccount("demo-shop",
                new CreateAccountRequest("declan", "USD", new BigDecimal("500.00")));

        assertEquals("demo-shop", created.merchantId());
        assertEquals("declan", created.accountNumber());
        assertEquals("USD", created.currency());
        assertEquals(new BigDecimal("500.00"), created.availableBalance());
        assertEquals(new BigDecimal("0.00"), created.heldBalance());
        assertNotNull(created.id());
        assertNotNull(created.updatedAt());
    }

    @Test
    void duplicateAccountReturnsConflict() {
        when(accounts.insert(any(Account.class))).thenThrow(new DuplicateKeyException("duplicate"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> controller.createAccount("demo-shop",
                        new CreateAccountRequest("declan", "USD", BigDecimal.ZERO)));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        ArgumentCaptor<Account> account = ArgumentCaptor.forClass(Account.class);
        verify(accounts).insert(account.capture());
        assertEquals("declan", account.getValue().accountNumber());
    }
}
