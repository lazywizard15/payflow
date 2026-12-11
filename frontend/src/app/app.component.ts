import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Payment, LedgerEntry, PaymentApiService } from './payment-api.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './app.component.html'
})
export class AppComponent implements OnInit {
  private readonly api = inject(PaymentApiService);
  readonly tabs = ['Dashboard', 'Create payment', 'Investigation'];
  activeTab = 'Dashboard';
  payments: Payment[] = [];
  selected: Payment | null = null;
  entries: LedgerEntry[] = [];
  status = '';
  error = '';
  busy = false;
  lookupId = '';
  merchant = 'demo-shop';
  key = '';
  draft = { sourceAccount: 'buyer-1', destinationAccount: 'merchant-1', amount: 42.50, currency: 'USD' };

  ngOnInit(): void { this.refresh(); }

  refresh(): void {
    this.api.list().subscribe({
      next: items => { this.payments = items; this.error = ''; },
      error: () => { this.error = 'The API is unavailable. Start Docker Compose to load live payment data.'; }
    });
  }

  submit(): void {
    this.busy = true;
    this.error = '';
    this.status = '';
    if (!this.key.trim()) this.key = this.newKey();
    this.api.create(this.draft, this.key, this.merchant).subscribe({
      next: payment => {
        this.busy = false;
        this.selected = payment;
        this.status = 'Payment recorded. Reusing this idempotency key with identical details returns the same record.';
        this.lookupId = payment.id;
        this.inspect(payment);
        this.refresh();
      },
      error: (err: HttpErrorResponse) => {
        this.busy = false;
        this.error = 'Payment failed (HTTP ' + err.status + '). ' + (err.error?.detail || err.error?.message || 'Check request and API logs.');
      }
    });
  }

  newKey(): string {
    return 'demo-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 10);
  }

  resetKey(): void { this.key = this.newKey(); }

  inspect(payment: Payment): void {
    this.selected = payment;
    this.lookupId = payment.id;
    this.api.entries(payment.id).subscribe({
      next: entries => { this.entries = entries; },
      error: () => { this.entries = []; this.error = 'Unable to load ledger entries.'; }
    });
  }

  findPayment(): void {
    if (!this.lookupId.trim()) return;
    this.api.lookup(this.lookupId.trim()).subscribe({
      next: payment => { this.error = ''; this.inspect(payment); },
      error: () => { this.error = 'No payment was found for that ID.'; }
    });
  }

  report(): void {
    this.api.downloadReport().subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = 'payflow-payments.pdf';
        anchor.click();
        URL.revokeObjectURL(url);
      },
      error: () => { this.error = 'The report service is unavailable.'; }
    });
  }

  get totalVolume(): number { return this.payments.reduce((sum, p) => sum + Number(p.amount), 0); }
  get successRate(): number {
    return this.payments.length ? this.payments.filter(p => p.status === 'COMPLETED').length / this.payments.length * 100 : 0;
  }
}
