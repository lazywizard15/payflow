package com.payflow.operations;

import com.payflow.payment.Payment;
import com.payflow.payment.PaymentRepository;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/operations")
public class OperationsController {
    private final PaymentRepository payments;

    public OperationsController(PaymentRepository payments) {
        this.payments = payments;
    }

    @GetMapping("/payments")
    public List<Payment> payments() {
        return payments.findAll(PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent();
    }
}
