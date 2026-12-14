import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AccountBalance, CreateAccount, Payment, LedgerEntry, PaymentApiService } from './payment-api.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './app.component.html'
})
export class AppComponent implements OnInit {
  private readonly api = inject(PaymentApiService);
  readonly tabs = ['Dashboard', 'Create payment', 'Accounts', 'Investigation'];
  activeTab = 'Dashboard';
  payments: Payment[] = [];
  accounts: AccountBalance[] = [];
  selected: Payment | null = null;
  entries: LedgerEntry[] = [];
  status = '';
  error = '';
  busy = false;
  lookupId = '';
  readonly merchant = 'demo-shop';
  key = this.newKey();
  draft = { sourceAccount: 'buyer-1', destinationAccount: 'merchant-1', amount: 42.50, currency: 'USD' };
  accountDraft: CreateAccount = { accountNumber: '', currency: 'USD', initialBalance: 0 };

  ngOnInit(): void { this.refresh(); }

  refresh(): void {
    this.api.list(this.merchant).subscribe({
      next: items => { this.payments = items; this.error = ''; },
      error: () => { this.error = 'The API is unavailable. Start Docker Compose to load live payment data.'; }
    });
    this.api.accounts(this.merchant).subscribe({
      next: items => { this.accounts = items; },
      error: () => { this.accounts = []; }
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
        this.status = 'Payment created. Authorize it to place a hold, then capture it to post the transfer.';
        this.lookupId = payment.id;
        this.inspect(payment);
        this.key = this.newKey();
        this.refresh();
      },
      error: (err: HttpErrorResponse) => {
        this.busy = false;
        this.error = this.explainError(err, 'create');
      }
    });
  }

  newKey(): string {
    return 'demo-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 10);
  }

  resetKey(): void { this.key = this.newKey(); }

  paymentDetailsChanged(): void { this.resetKey(); }

  addAccount(): void {
    this.busy = true;
    this.error = '';
    this.status = '';
    this.accountDraft.accountNumber = this.accountDraft.accountNumber.trim();
    this.api.createAccount(this.accountDraft, this.merchant).subscribe({
      next: account => {
        this.busy = false;
        this.status = 'Account ' + account.accountNumber + ' is ready for demo payments.';
        this.accountDraft = { accountNumber: '', currency: 'USD', initialBalance: 0 };
        this.refresh();
      },
      error: (err: HttpErrorResponse) => {
        this.busy = false;
        this.error = err.status === 409
          ? 'That account already exists for this demo shop and currency.'
          : err.status === 400
            ? 'Check the account ID and starting balance. Use letters, numbers, periods, underscores, or hyphens.'
            : 'Could not create the demo account (HTTP ' + err.status + ').';
      }
    });
  }

  accountFor(accountNumber: string): AccountBalance | undefined {
    return this.accounts.find(account => account.accountNumber === accountNumber && account.currency === this.draft.currency);
  }

  explainError(err: HttpErrorResponse, action: 'create' | 'authorize' | 'other'): string {
    if (action === 'create' && err.status === 409) {
      this.resetKey();
      return 'This request key was already used with different payment details. A fresh key is ready; review the request and retry.';
    }
    if (action === 'authorize' && err.status === 404 && this.selected) {
      return 'Source account “' + this.selected.sourceAccount + '” was not found. Add it under Accounts, then retry authorization.';
    }
    if (action === 'authorize' && err.status === 409) {
      return 'Authorization could not reserve the funds. Check the source account’s available balance and try again.';
    }
    if (err.status === 404) return 'That record or account was not found. Check the ID and demo shop.';
    if (err.status === 409) return 'The request conflicts with the current payment state. Refresh the payment before retrying.';
    return (action === 'create' ? 'Payment could not be created' : 'Request failed') + ' (HTTP ' + err.status + '). Try again or review the payment details.';
  }

  inspect(payment: Payment): void {
    this.selected = payment;
    this.lookupId = payment.id;
    this.api.entries(payment.id, this.merchant).subscribe({
      next: entries => { this.entries = entries; },
      error: () => { this.entries = []; this.error = 'Unable to load ledger entries.'; }
    });
  }

  findPayment(): void {
    if (!this.lookupId.trim()) return;
    this.api.lookup(this.lookupId.trim(), this.merchant).subscribe({
      next: payment => { this.error = ''; this.inspect(payment); },
      error: (err: HttpErrorResponse) => { this.error = err.status === 404 ? 'No payment was found for that ID in this demo shop.' : this.explainError(err, 'other'); }
    });
  }

  report(): void {
    this.api.downloadReport(this.merchant).subscribe({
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

  transition(action: 'authorize' | 'capture' | 'settle' | 'cancel' | 'fail'): void {
    if (!this.selected) return;
    this.busy = true;
    this.error = '';
    this.api.transition(this.selected.id, action, this.merchant).subscribe({
      next: payment => {
        this.busy = false;
        this.selected = payment;
        const labels: Record<typeof action, string> = {
          authorize: 'authorized', capture: 'captured', settle: 'settled', cancel: 'cancelled', fail: 'marked failed'
        };
        this.status = 'Payment ' + labels[action] + '. Current state: ' + payment.status + '.';
        this.inspect(payment);
        this.refresh();
      },
      error: (err: HttpErrorResponse) => {
        this.busy = false;
        this.error = action === 'authorize'
          ? this.explainError(err, 'authorize')
          : 'Unable to ' + action + ' this payment (HTTP ' + err.status + '). ' + this.explainError(err, 'other');
      }
    });
  }

  get totalVolume(): number {
    return this.payments
      .filter(p => ['CAPTURED', 'SETTLED', 'COMPLETED'].includes(p.status))
      .reduce((sum, p) => sum + Number(p.amount), 0);
  }
  get successRate(): number {
    return this.payments.length ? this.payments.filter(p => ['CAPTURED', 'SETTLED', 'COMPLETED'].includes(p.status)).length / this.payments.length * 100 : 0;
  }

  get heldVolume(): number {
    return this.accounts.reduce((sum, account) => sum + Number(account.heldBalance), 0);
  }

  get availableVolume(): number {
    return this.accounts.reduce((sum, account) => sum + Number(account.availableBalance), 0);
  }
}
