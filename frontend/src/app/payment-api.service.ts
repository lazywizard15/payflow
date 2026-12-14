import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface Payment {
  id: string;
  merchantId: string;
  idempotencyKey: string;
  sourceAccount: string;
  destinationAccount: string;
  amount: number;
  currency: string;
  status: string;
  createdAt: string;
  updatedAt: string;
  authorizedAt: string | null;
  capturedAt: string | null;
  settledAt: string | null;
}

export interface CreatePayment {
  sourceAccount: string;
  destinationAccount: string;
  amount: number;
  currency: string;
}

export interface CreateAccount {
  accountNumber: string;
  currency: string;
  initialBalance: number;
}

export interface AccountBalance {
  id: string;
  merchantId: string;
  accountNumber: string;
  currency: string;
  availableBalance: number;
  heldBalance: number;
  updatedAt: string;
}

export interface LedgerEntry {
  id: string;
  paymentId: string;
  accountId: string;
  direction: 'DEBIT' | 'CREDIT';
  amount: number;
  currency: string;
}

@Injectable({ providedIn: 'root' })
export class PaymentApiService {
  private readonly http = inject(HttpClient);

  create(payment: CreatePayment, key: string, merchant: string): Observable<Payment> {
    return this.http.post<Payment>('/api/v1/payments', payment, {
      headers: new HttpHeaders({ 'Idempotency-Key': key, 'X-Merchant-Id': merchant })
    });
  }

  lookup(id: string, merchant: string): Observable<Payment> {
    return this.http.get<Payment>('/api/v1/payments/' + encodeURIComponent(id), {
      headers: new HttpHeaders({ 'X-Merchant-Id': merchant })
    });
  }

  entries(id: string, merchant: string): Observable<LedgerEntry[]> {
    return this.http.get<LedgerEntry[]>('/api/v1/payments/' + encodeURIComponent(id) + '/ledger', {
      headers: new HttpHeaders({ 'X-Merchant-Id': merchant })
    });
  }

  list(merchant: string): Observable<Payment[]> {
    return this.http.get<Payment[]>('/api/v1/operations/payments', {
      headers: new HttpHeaders({ 'X-Merchant-Id': merchant })
    });
  }

  accounts(merchant: string): Observable<AccountBalance[]> {
    return this.http.get<AccountBalance[]>('/api/v1/operations/accounts', {
      headers: new HttpHeaders({ 'X-Merchant-Id': merchant })
    });
  }

  createAccount(account: CreateAccount, merchant: string): Observable<AccountBalance> {
    return this.http.post<AccountBalance>('/api/v1/operations/accounts', account, {
      headers: new HttpHeaders({ 'X-Merchant-Id': merchant })
    });
  }

  transition(id: string, action: 'authorize' | 'capture' | 'settle' | 'cancel' | 'fail', merchant: string): Observable<Payment> {
    return this.http.post<Payment>('/api/v1/payments/' + encodeURIComponent(id) + '/' + action, null, {
      headers: new HttpHeaders({ 'X-Merchant-Id': merchant })
    });
  }

  downloadReport(merchant: string): Observable<Blob> {
    return this.http.get('/api/v1/reports/payments.pdf', {
      headers: new HttpHeaders({ 'X-Merchant-Id': merchant }), responseType: 'blob'
    });
  }
}
