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
}

export interface CreatePayment {
  sourceAccount: string;
  destinationAccount: string;
  amount: number;
  currency: string;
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

  lookup(id: string): Observable<Payment> {
    return this.http.get<Payment>('/api/v1/payments/' + encodeURIComponent(id));
  }

  entries(id: string): Observable<LedgerEntry[]> {
    return this.http.get<LedgerEntry[]>('/api/v1/payments/' + encodeURIComponent(id) + '/ledger');
  }

  list(): Observable<Payment[]> {
    return this.http.get<Payment[]>('/api/v1/operations/payments');
  }

  downloadReport(): Observable<Blob> {
    return this.http.get('/api/v1/reports/payments.pdf', { responseType: 'blob' });
  }
}
