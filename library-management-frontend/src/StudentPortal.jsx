import React, { useEffect, useState } from 'react';
import { BookOpen, CalendarClock, IndianRupee, Search, Wallet } from 'lucide-react';
import {
  cancelReservation,
  extractErrorMessage,
  getStudentFinancials,
  getStudentFines,
  getStudentLoans,
  getStudentProfile,
  getStudentReservations,
  placeReservation,
  renewBook,
  searchOpacTitles
} from './api';

export default function StudentPortal({ onNotify }) {
  const [tab, setTab] = useState('opac');
  const [profile, setProfile] = useState(null);
  const [financials, setFinancials] = useState(null);
  const [query, setQuery] = useState('');
  const [titles, setTitles] = useState([]);
  const [loans, setLoans] = useState([]);
  const [reservations, setReservations] = useState([]);
  const [fines, setFines] = useState([]);
  const [busy, setBusy] = useState(false);

  const loadStudentData = async () => {
    try {
      const [p, l, r, f, fin] = await Promise.all([
        getStudentProfile(),
        getStudentLoans({ page: 0, size: 50 }),
        getStudentReservations(),
        getStudentFines(),
        getStudentFinancials()
      ]);
      setProfile(p);
      setLoans(l.content || []);
      setReservations(r || []);
      setFines(f || []);
      setFinancials(fin);
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to load student library profile'));
    }
  };

  const loadOpac = async (qText = query) => {
    try {
      const res = await searchOpacTitles({ q: qText || undefined, page: 0, size: 40 });
      setTitles(res.content || []);
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to search catalog'));
    }
  };

  useEffect(() => {
    loadStudentData();
    loadOpac('');
  }, []);

  const handleRenew = async txnId => {
    setBusy(true);
    try {
      await renewBook(txnId);
      onNotify('success', 'Book renewed successfully');
      await loadStudentData();
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Renewal failed'));
    } finally {
      setBusy(false);
    }
  };

  const handleReserve = async titleId => {
    setBusy(true);
    try {
      await placeReservation({ titleId });
      onNotify('success', 'Reservation placed — you will be allocated the next returned copy');
      await loadStudentData();
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Reservation failed'));
    } finally {
      setBusy(false);
    }
  };

  const handleCancelRes = async id => {
    setBusy(true);
    try {
      await cancelReservation(id);
      onNotify('success', 'Reservation cancelled');
      await loadStudentData();
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to cancel reservation'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      {profile && (
        <div className="kpi-grid">
          <div className="kpi-card">
            <div className="kpi-label">Member Code / Roll No</div>
            <div className="kpi-val" style={{ fontSize: 18 }}>{profile.memberCode}</div>
            <div className="kpi-label">{profile.department || '-'} · {profile.batchYear || '-'}</div>
          </div>
          <div className="kpi-card">
            <div className="kpi-label">Active Borrowed Books</div>
            <div className="kpi-val">{profile.activeLoans} / {profile.maxBooks}</div>
            <div className="kpi-label">Loan Duration: {profile.loanDays} days</div>
          </div>
          <div className="kpi-card">
            <div className="kpi-label">Active Reservations</div>
            <div className="kpi-val">{reservations.filter(r => r.status === 'QUEUED' || r.status === 'READY').length}</div>
          </div>
          <div className="kpi-card">
            <div className="kpi-label">Unpaid Fines</div>
            <div className="kpi-val" style={{ color: Number(profile.unpaidFines) > 0 ? '#dc2626' : '#16a34a' }}>
              Rs. {profile.unpaidFines}
            </div>
          </div>
          <div className="kpi-card">
            <div className="kpi-label">Caution Deposit</div>
            <div className="kpi-val">Rs. {profile.depositBalance}</div>
          </div>
          <div className="kpi-card">
            <div className="kpi-label">Subscription</div>
            <div className="kpi-val" style={{ fontSize: 16, color: profile.subscriptionStatus === 'ACTIVE' || profile.subscriptionStatus === 'NOT_REQUIRED' ? '#16a34a' : '#dc2626' }}>
              {profile.subscriptionStatus}
            </div>
            <div className="kpi-label">{profile.subscriptionValidTo ? `Valid till ${profile.subscriptionValidTo}` : ''}</div>
          </div>
        </div>
      )}

      <div className="flex-gap" style={{ marginBottom: 14 }}>
        <button className={`tab-btn ${tab === 'opac' ? 'active' : ''}`} onClick={() => setTab('opac')}>
          <Search size={15} /> Search Books (OPAC)
        </button>
        <button className={`tab-btn ${tab === 'loans' ? 'active' : ''}`} onClick={() => setTab('loans')}>
          <BookOpen size={15} /> My Borrowed Books ({loans.filter(l => l.status === 'ISSUED').length})
        </button>
        <button className={`tab-btn ${tab === 'res' ? 'active' : ''}`} onClick={() => setTab('res')}>
          <CalendarClock size={15} /> My Reservations
        </button>
        <button className={`tab-btn ${tab === 'fines' ? 'active' : ''}`} onClick={() => setTab('fines')}>
          <IndianRupee size={15} /> My Fines
        </button>
        <button className={`tab-btn ${tab === 'financials' ? 'active' : ''}`} onClick={() => setTab('financials')}>
          <Wallet size={15} /> Deposits &amp; Subscriptions
        </button>
      </div>

      {tab === 'opac' && (
        <div className="card">
          <div className="flex-between" style={{ marginBottom: 12 }}>
            <h3 style={{ margin: 0 }}>Library Catalog Search</h3>
            <div className="flex-gap">
              <input
                style={{ width: 280 }}
                placeholder="Search title, author, ISBN, subject..."
                value={query}
                onChange={e => setQuery(e.target.value)}
                onKeyDown={e => e.key === 'Enter' && loadOpac(query)}
              />
              <button className="btn btn-primary" onClick={() => loadOpac(query)}>Search</button>
            </div>
          </div>
          <table>
            <thead>
              <tr>
                <th>Title &amp; Authors</th>
                <th>Dept / Subject</th>
                <th>Call No / Rack</th>
                <th>Availability</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {titles.map(t => (
                <tr key={t.id}>
                  <td>
                    <strong>{t.title}</strong>
                    <div style={{ fontSize: 12, color: '#475569' }}>{t.authors} {t.edition ? `· ${t.edition} Ed.` : ''}</div>
                  </td>
                  <td>{t.department || '-'}<div style={{ fontSize: 12, color: '#475569' }}>{t.subject || ''}</div></td>
                  <td>{t.callNumber || '-'}<div style={{ fontSize: 12, color: '#475569' }}>{t.primaryRack || '-'}</div></td>
                  <td>
                    <span className={`badge ${t.lendableAvailableCopies > 0 ? 'badge-green' : 'badge-amber'}`}>
                      {t.lendableAvailableCopies} / {t.lendableTotalCopies} Lendable
                    </span>
                    {t.totalCopies > t.lendableTotalCopies && (
                      <div style={{ fontSize: 11, color: '#64748b' }}>+{t.totalCopies - t.lendableTotalCopies} Reference</div>
                    )}
                  </td>
                  <td>
                    {t.lendableTotalCopies === 0 ? (
                      <span style={{ fontSize: 12, color: '#64748b' }}>Reference Only</span>
                    ) : t.lendableAvailableCopies === 0 ? (
                      <button className="btn btn-sm btn-accent" disabled={busy} onClick={() => handleReserve(t.id)}>
                        Reserve
                      </button>
                    ) : (
                      <span style={{ fontSize: 12, color: '#64748b' }}>Borrow at Desk</span>
                    )}
                  </td>
                </tr>
              ))}
              {titles.length === 0 && (
                <tr><td colSpan={5} style={{ textAlign: 'center', color: '#64748b' }}>No books matched.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'loans' && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>My Borrowing History</h3>
          <table>
            <thead>
              <tr>
                <th>Accession</th>
                <th>Book Title</th>
                <th>Issued</th>
                <th>Due Date</th>
                <th>Status</th>
                <th>Est. Fine</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {loans.map(l => (
                <tr key={l.id}>
                  <td>{l.accessionNo}</td>
                  <td><strong>{l.bookTitle}</strong></td>
                  <td>{new Date(l.issuedAt).toLocaleDateString()}</td>
                  <td>{l.dueDate}</td>
                  <td>
                    <span className={`badge ${l.status === 'ISSUED' ? (l.overdueDays > 0 ? 'badge-red' : 'badge-blue') : 'badge-green'}`}>
                      {l.overdueDays > 0 && l.status === 'ISSUED' ? `OVERDUE (${l.overdueDays}d)` : l.status}
                    </span>
                  </td>
                  <td>{Number(l.estimatedFine) > 0 ? `Rs. ${l.estimatedFine}` : '-'}</td>
                  <td>
                    {l.status === 'ISSUED' && l.renewalCount < l.maxRenewals && l.overdueDays === 0 ? (
                      <button className="btn btn-sm btn-primary" disabled={busy} onClick={() => handleRenew(l.id)}>
                        Renew ({l.renewalCount}/{l.maxRenewals})
                      </button>
                    ) : '-'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'res' && (
        <div className="card">
          <div className="flex-between" style={{ marginBottom: 10 }}>
            <div>
              <h3 style={{ margin: 0 }}>My Book Reservations</h3>
              <div style={{ fontSize: 12, color: '#475569' }}>
                When all lendable copies of a book are checked out, click <strong>Reserve</strong> in Search Books (OPAC) to join the queue.
              </div>
            </div>
            <button className="btn btn-sm btn-primary" onClick={() => setTab('opac')}>
              <Search size={14} /> Browse Books to Reserve
            </button>
          </div>
          <table>
            <thead>
              <tr><th>Book Title</th><th>Requested</th><th>Allocated Copy</th><th>Hold Expires</th><th>Status</th><th>Action</th></tr>
            </thead>
            <tbody>
              {reservations.map(r => (
                <tr key={r.id}>
                  <td><strong>{r.bookTitle}</strong></td>
                  <td>{new Date(r.requestedAt).toLocaleString()}</td>
                  <td>{r.allocatedAccessionNo || '-'}</td>
                  <td>{r.holdExpiresAt ? new Date(r.holdExpiresAt).toLocaleString() : '-'}</td>
                  <td><span className={`badge ${r.status === 'READY' ? 'badge-green' : 'badge-slate'}`}>{r.status}</span></td>
                  <td>
                    {(r.status === 'QUEUED' || r.status === 'READY') && (
                      <button className="btn btn-sm btn-danger" disabled={busy} onClick={() => handleCancelRes(r.id)}>Cancel</button>
                    )}
                  </td>
                </tr>
              ))}
              {reservations.length === 0 && (
                <tr>
                  <td colSpan={6} style={{ textAlign: 'center', color: '#64748b' }}>
                    No reservations yet. Go to <strong>Search Books (OPAC)</strong> to reserve a checked-out book.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'fines' && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>My Fine Ledger</h3>
          <table>
            <thead>
              <tr><th>Fine No</th><th>Book</th><th>Type</th><th>Assessed</th><th>Paid</th><th>Waived</th><th>Balance</th><th>Status</th></tr>
            </thead>
            <tbody>
              {fines.map(f => (
                <tr key={f.id}>
                  <td>{f.fineNo}</td>
                  <td>{f.accessionNo} — {f.bookTitle}</td>
                  <td>{f.fineType}</td>
                  <td>Rs. {f.assessedAmount}</td>
                  <td>Rs. {f.paidAmount}</td>
                  <td>Rs. {f.waivedAmount}</td>
                  <td><strong>Rs. {f.balanceAmount}</strong></td>
                  <td><span className={`badge ${f.status === 'PAID' || f.status === 'WAIVED' ? 'badge-green' : 'badge-red'}`}>{f.status}</span></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'financials' && financials && (
        <div className="grid-2">
          <div className="card">
            <h3 style={{ marginTop: 0 }}>Caution Deposit / Advance Ledger (Balance: Rs. {financials.depositBalance})</h3>
            <table>
              <thead><tr><th>Date</th><th>Type</th><th>Amount</th><th>Balance</th><th>Receipt</th></tr></thead>
              <tbody>
                {(financials.depositLedger || []).map(d => (
                  <tr key={d.id}>
                    <td>{new Date(d.createdAt).toLocaleDateString()}</td>
                    <td>{d.entryType}</td>
                    <td>Rs. {d.amount}</td>
                    <td><strong>Rs. {d.balanceAfter}</strong></td>
                    <td>{d.receiptNo || '-'}</td>
                  </tr>
                ))}
                {(financials.depositLedger || []).length === 0 && (
                  <tr><td colSpan={5} style={{ textAlign: 'center', color: '#64748b' }}>No deposit records.</td></tr>
                )}
              </tbody>
            </table>
          </div>
          <div className="card">
            <h3 style={{ marginTop: 0 }}>Library Subscriptions ({financials.subscriptionStatus})</h3>
            <table>
              <thead><tr><th>Plan</th><th>Valid From → To</th><th>Amount</th><th>Status</th><th>Receipt</th></tr></thead>
              <tbody>
                {(financials.subscriptions || []).map(s => (
                  <tr key={s.id}>
                    <td>{s.planName}</td>
                    <td>{s.validFrom} → {s.validTo}</td>
                    <td>Rs. {s.amountPaid}</td>
                    <td><span className={`badge ${s.status === 'ACTIVE' ? 'badge-green' : 'badge-slate'}`}>{s.status}</span></td>
                    <td>{s.receiptNo}</td>
                  </tr>
                ))}
                {(financials.subscriptions || []).length === 0 && (
                  <tr><td colSpan={5} style={{ textAlign: 'center', color: '#64748b' }}>No subscription records.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
