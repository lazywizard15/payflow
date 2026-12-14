package com.payflow.reporting;

import com.payflow.payment.Payment;
import com.payflow.payment.PaymentRepository;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
public class PaymentReportController {
    private final PaymentRepository payments;

    public PaymentReportController(PaymentRepository payments) {
        this.payments = payments;
    }

    @GetMapping(value = "/payments.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> paymentReport(@RequestHeader("X-Merchant-Id") String merchantId) throws Exception {
        List<Payment> records = payments.findByMerchantId(merchantId, PageRequest.of(0, 500,
                Sort.by(Sort.Direction.DESC, "createdAt"))).getContent();
        List<Map<String, ?>> rows = records.stream().map(p -> {
            Map<String, Object> row = new HashMap<>();
            row.put("paymentId", p.id());
            row.put("amount", p.amount().toPlainString());
            row.put("currency", p.currency());
            row.put("status", p.status());
            return (Map<String, ?>) row;
        }).collect(Collectors.toList());

        try (InputStream template = new ClassPathResource("reports/payments.jrxml").getInputStream()) {
            var compiled = JasperCompileManager.compileReport(template);
            var report = JasperFillManager.fillReport(compiled, new HashMap<>(),
                    new JRMapCollectionDataSource(rows));
            byte[] pdf = JasperExportManager.exportReportToPdf(report);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=payflow-payments.pdf")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(pdf);
        }
    }
}
