import React, { useEffect, useState } from 'react';
import { ArrowLeftRight, CheckCircle2, RotateCw } from 'lucide-react';
import { BookCopySearchInput, MemberSearchInput } from './LookupSearchInput';
import {
  cancelReservation,
  extractErrorMessage,
  issueBook,
  listReservations,
  lookupCopy,
  lookupMember,
  placeReservation,
  renewBook,
  returnBook,
  searchOpacTitles,
  searchTransactions
} from './api';

export default function LibrarianDesk({ onNotify, onRefreshDashboard }) {
  const [memberCode, setMemberCode] = useState('');
  const [memberInfo, setMemberInfo] = useState(null);
  const [issueBookCode, setIssueBookCode] = useState('');
  const [returnBookCode, setReturnBookCode] = useState('');
  const [returnCondition, setReturnCondition] = useState('GOOD');
  const [damageFine, setDamageFine] = useState('');
  const [txns, setTxns] = useState([]);
  const [txnFilter, setTxnFilter] = useState('ISSUED');
  const [overdueOnly, setOverdueOnly] = useState(false);
  const [txnSearch, setTxnSearch] = useState('');
  const [reservations, setReservations] = useState([]);
  const [resStatus, setResStatus] = useState('QUEUED');
  const [resTitles, setResTitles] = useState([]);
  const [resTitleId, setResTitleId] = useState('');
  const [resMemberCode, setResMemberCode] = useState('');
  const [busy, setBusy] = useState(false);

  const loadDeskLists = async () => {
    try {
      const [tRes, rRes, titlesRes] = await Promise.all([
        searchTransactions({
          q: txnSearch || undefined,
          status: txnFilter === 'ALL' ? undefined : txnFilter,
          overdueOnly,
          page: 0,
          size: 30
        }),
        listReservations({ status: resStatus, page: 0, size: 30 }),
        searchOpacTitles({ page: 0, size: 100 })
      ]);
      setTxns(tRes.content || []);
      setReservations(rRes.content || []);
      setResTitles(titlesRes.content || []);
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to load circulation desk'));
    }
  };

  useEffect(() => {
    loadDeskLists();
  }, [txnFilter, overdueOnly, resStatus]);

  const handleLookupMember = async () => {
    if (!memberCode.trim()) return;
    try {
      const m = await lookupMember(memberCode.trim());
      setMemberInfo(m);
    } catch (e) {
      setMemberInfo(null);
      onNotify('error', extractErrorMessage(e, 'Member not found'));
    }
  };

  const handleIssue = async e => {
    e.preventDefault();
    if (!memberCode.trim() || !issueBookCode.trim()) return;
    setBusy(true);
    try {
      const res = await issueBook({
        memberCodeOrBarcode: memberCode.trim(),
        copyBarcodeOrAccession: issueBookCode.trim()
      });
      onNotify('success', `Issued ${res.accessionNo} (${res.bookTitle}) to ${res.memberName}. Due: ${res.dueDate}`);
      setIssueBookCode('');
      await handleLookupMember();
      await loadDeskLists();
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Issue failed'));
    } finally {
      setBusy(false);
    }
  };

  const handleReturn = async e => {
    e.preventDefault();
    if (!returnBookCode.trim()) return;
    setBusy(true);
    try {
      const res = await returnBook({
        copyBarcodeOrAccession: returnBookCode.trim(),
        conditionStatus: returnCondition,
        damageFineAmount: damageFine ? Number(damageFine) : undefined
      });
      let msg = `Returned ${res.transaction.accessionNo} from ${res.transaction.memberName}.`;
      if (res.fineGenerated) msg += ` Fine generated: Rs. ${res.fineGenerated.assessedAmount}.`;
      if (res.allocatedReservationMember) msg += ` Held for reserved student: ${res.allocatedReservationMember}.`;
      onNotify('success', msg);
      setReturnBookCode('');
      setDamageFine('');
      setReturnCondition('GOOD');
      await loadDeskLists();
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Return failed'));
    } finally {
      setBusy(false);
    }
  };

  const handleQuickLookupCopy = async code => {
    if (!code.trim()) return;
    try {
      const c = await lookupCopy(code.trim());
      onNotify('success', `${c.accessionNo}: ${c.title} — Status: ${c.status}, Rack: ${c.rackLocation || '-'}`);
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Copy lookup failed'));
    }
  };

  const handleRenew = async txnId => {
    setBusy(true);
    try {
      await renewBook(txnId);
      onNotify('success', 'Book renewed');
      await loadDeskLists();
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Renewal failed'));
    } finally {
      setBusy(false);
    }
  };

  const handleCancelRes = async id => {
    try {
      await cancelReservation(id);
      onNotify('success', 'Reservation cancelled');
      await loadDeskLists();
      onRefreshDashboard();
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to cancel reservation'));
    }
  };

  const handlePlaceReservation = async e => {
    e.preventDefault();
    if (!resTitleId || !resMemberCode.trim()) return;
    setBusy(true);
    try {
      const r = await placeReservation({
        titleId: Number(resTitleId),
        memberCodeOrBarcode: resMemberCode.trim()
      });
      onNotify('success', `Reservation queued for ${r.memberCode} — ${r.bookTitle}`);
      setResMemberCode('');
      await loadDeskLists();
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Failed to place reservation'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <div className="grid-2">
        <form className="card" onSubmit={handleIssue}>
          <h3 style={{ marginTop: 0 }}><ArrowLeftRight size={16} /> Issue Book (Name or Barcode)</h3>
          <div className="form-row">
            <div>
              <label>Student Name, Roll No, or Barcode</label>
              <div className="flex-gap">
                <MemberSearchInput
                  value={memberCode}
                  onChange={setMemberCode}
                  onSelectMember={m => setMemberInfo(m)}
                  placeholder="Type student name (e.g. Aarav) or scan Roll No..."
                />
                <button type="button" className="btn" onClick={handleLookupMember}>Check</button>
              </div>
            </div>
          </div>
          {memberInfo && (
            <div className={`alert ${memberInfo.subscriptionStatus === 'EXPIRED' || memberInfo.subscriptionStatus === 'NOT_SUBSCRIBED' ? 'alert-error' : 'alert-success'}`} style={{ fontSize: 12 }}>
              <strong>{memberInfo.fullName}</strong> ({memberInfo.categoryCode} · {memberInfo.department || '-'})
              <div>Loans: {memberInfo.activeLoans}/{memberInfo.maxBooks} · Unpaid Fines: Rs. {memberInfo.unpaidFines} · Deposit: Rs. {memberInfo.depositBalance}</div>
              <div>
                Subscription: <strong>{memberInfo.subscriptionStatus}</strong>
                {memberInfo.subscriptionValidTo ? ` (valid till ${memberInfo.subscriptionValidTo})` : ''}
              </div>
            </div>
          )}
          <div className="form-row">
            <div>
              <label>Book Title, Author, or Accession / Barcode</label>
              <div className="flex-gap">
                <BookCopySearchInput
                  value={issueBookCode}
                  onChange={setIssueBookCode}
                  circulationTypeFilter="LENDABLE"
                  placeholder="Type book name (e.g. Harrison) or scan barcode..."
                />
                <button type="button" className="btn" onClick={() => handleQuickLookupCopy(issueBookCode)}>Verify</button>
              </div>
            </div>
          </div>
          <button type="submit" className="btn btn-primary" disabled={busy}>
            <CheckCircle2 size={15} /> Issue Book
          </button>
        </form>

        <form className="card" onSubmit={handleReturn}>
          <h3 style={{ marginTop: 0 }}><RotateCw size={16} /> Return Book (Name or Barcode)</h3>
          <div className="form-row">
            <div>
              <label>Issued Book Title, Author, or Accession / Barcode</label>
              <BookCopySearchInput
                value={returnBookCode}
                onChange={setReturnBookCode}
                statusFilter="ISSUED"
                placeholder="Type issued book name or scan barcode..."
              />
            </div>
          </div>
          <div className="form-row">
            <div>
              <label>Condition on Return</label>
              <select value={returnCondition} onChange={e => setReturnCondition(e.target.value)}>
                <option value="GOOD">GOOD</option>
                <option value="FAIR">FAIR</option>
                <option value="DAMAGED">DAMAGED</option>
                <option value="LOST">LOST</option>
              </select>
            </div>
            <div>
              <label>Damage / Lost Fine (Rs., optional)</label>
              <input
                type="number"
                min="0"
                step="1"
                placeholder="0"
                value={damageFine}
                onChange={e => setDamageFine(e.target.value)}
              />
            </div>
          </div>
          <button type="submit" className="btn btn-accent" disabled={busy}>
            Accept Return &amp; Calculate Fine
          </button>
        </form>
      </div>

      <div className="card">
        <div className="flex-between" style={{ marginBottom: 10 }}>
          <h3 style={{ margin: 0 }}>Circulation Transactions</h3>
          <div className="flex-gap">
            <input
              style={{ width: 220 }}
              placeholder="Search txn, roll no, accession..."
              value={txnSearch}
              onChange={e => setTxnSearch(e.target.value)}
              onKeyDown={e => e.key === 'Enter' && loadDeskLists()}
            />
            <select style={{ width: 130 }} value={txnFilter} onChange={e => setTxnFilter(e.target.value)}>
              <option value="ISSUED">ISSUED</option>
              <option value="RETURNED">RETURNED</option>
              <option value="ALL">ALL</option>
            </select>
            <label style={{ display: 'inline-flex', alignItems: 'center', gap: 5, margin: 0 }}>
              <input type="checkbox" style={{ width: 'auto' }} checked={overdueOnly} onChange={e => setOverdueOnly(e.target.checked)} />
              Overdue Only
            </label>
            <button className="btn btn-primary btn-sm" onClick={loadDeskLists}>Filter</button>
          </div>
        </div>
        <table>
          <thead>
            <tr>
              <th>Txn No</th>
              <th>Member</th>
              <th>Accession &amp; Book</th>
              <th>Issued / Due</th>
              <th>Status</th>
              <th>Est. Fine</th>
              <th>Action</th>
            </tr>
          </thead>
          <tbody>
            {txns.map(t => (
              <tr key={t.id}>
                <td>{t.txnNo}</td>
                <td><strong>{t.memberCode}</strong><div style={{ fontSize: 12, color: '#475569' }}>{t.memberName}</div></td>
                <td><strong>{t.accessionNo}</strong><div style={{ fontSize: 12, color: '#475569' }}>{t.bookTitle}</div></td>
                <td>{new Date(t.issuedAt).toLocaleDateString()} → <strong>{t.dueDate}</strong></td>
                <td>
                  <span className={`badge ${t.status === 'ISSUED' ? (t.overdueDays > 0 ? 'badge-red' : 'badge-blue') : 'badge-green'}`}>
                    {t.status === 'ISSUED' && t.overdueDays > 0 ? `OVERDUE ${t.overdueDays}d` : t.status}
                  </span>
                </td>
                <td>{Number(t.estimatedFine) > 0 ? `Rs. ${t.estimatedFine}` : '-'}</td>
                <td>
                  {t.status === 'ISSUED' && (
                    <button className="btn btn-sm" onClick={() => handleRenew(t.id)} disabled={busy}>
                      Renew ({t.renewalCount}/{t.maxRenewals})
                    </button>
                  )}
                </td>
              </tr>
            ))}
            {txns.length === 0 && (
              <tr><td colSpan={7} style={{ textAlign: 'center', color: '#64748b' }}>No matching transactions.</td></tr>
            )}
          </tbody>
        </table>
      </div>

      <div className="card">
        <div className="flex-between" style={{ marginBottom: 12 }}>
          <div>
            <h3 style={{ margin: 0 }}>Book Reservations &amp; Holds ({reservations.length})</h3>
            <div style={{ fontSize: 12, color: '#475569' }}>
              Reserve a book when all lendable copies are checked out. Returning a copy automatically puts it on 48h hold (READY) for the first student in queue.
            </div>
          </div>
          <div className="flex-gap">
            <select style={{ width: 140 }} value={resStatus} onChange={e => setResStatus(e.target.value)}>
              <option value="QUEUED">QUEUED</option>
              <option value="READY">READY (On Hold)</option>
              <option value="FULFILLED">FULFILLED</option>
              <option value="CANCELLED">CANCELLED</option>
            </select>
          </div>
        </div>

        <form onSubmit={handlePlaceReservation} className="form-row" style={{ marginBottom: 12, alignItems: 'end' }}>
          <div>
            <label>Book Title (Lendable Copies Out)</label>
            <select required value={resTitleId} onChange={e => setResTitleId(e.target.value)}>
              <option value="">-- Select Book Title --</option>
              {resTitles.map(t => (
                <option key={t.id} value={t.id}>
                  {t.title} ({t.lendableAvailableCopies}/{t.lendableTotalCopies} lendable free)
                </option>
              ))}
            </select>
          </div>
          <div>
            <label>Student Name, Roll No, or Barcode</label>
            <MemberSearchInput
              required
              value={resMemberCode}
              onChange={setResMemberCode}
              placeholder="Type student name or Roll No..."
            />
          </div>
          <div>
            <button type="submit" className="btn btn-accent" disabled={busy}>
              Place Reservation
            </button>
          </div>
        </form>

        <table>
          <thead><tr><th>Book Title</th><th>Student</th><th>Requested</th><th>Allocated Copy / Hold Expires</th><th>Status</th><th>Action</th></tr></thead>
          <tbody>
            {reservations.map(r => (
              <tr key={r.id}>
                <td><strong>{r.bookTitle}</strong></td>
                <td>{r.memberCode} — {r.memberName}</td>
                <td>{new Date(r.requestedAt).toLocaleString()}</td>
                <td>{r.allocatedAccessionNo ? `${r.allocatedAccessionNo} (until ${new Date(r.holdExpiresAt).toLocaleString()})` : '-'}</td>
                <td><span className={`badge ${r.status === 'READY' ? 'badge-green' : r.status === 'QUEUED' ? 'badge-amber' : 'badge-slate'}`}>{r.status}</span></td>
                <td>
                  {(r.status === 'QUEUED' || r.status === 'READY') && (
                    <button className="btn btn-sm btn-danger" onClick={() => handleCancelRes(r.id)}>Cancel</button>
                  )}
                </td>
              </tr>
            ))}
            {reservations.length === 0 && (
              <tr><td colSpan={6} style={{ textAlign: 'center', color: '#64748b' }}>No {resStatus} reservations.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
