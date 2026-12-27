import React, { useEffect, useState } from 'react';
import { DoorOpen, FileCheck2, IndianRupee, KeyRound, Printer, Upload, Users, Wallet } from 'lucide-react';
import { MemberSearchInput } from './LookupSearchInput';
import {
  checkClearance,
  collectDeposit,
  collectSubscription,
  createMember,
  extractErrorMessage,
  getFeeSummary,
  importMembersCsv,
  issueClearance,
  listCategories,
  listDeposits,
  listFeePlans,
  listGateLogs,
  listSubscriptions,
  payFine,
  promoteBatch,
  provisionMemberLogin,
  resetUserPassword,
  scanGate,
  searchFines,
  searchMembers,
  settleAllFinesFromDeposit,
  unlockUser,
  upsertFeePlan,
  waiveFine
} from './api';
import { printFineReceiptPdf, printNoDuesPdf } from './pdfUtils';

export default function MembersAndClearancePanel({ onNotify, onRefreshDashboard }) {
  const [subTab, setSubTab] = useState('members');
  const [categories, setCategories] = useState([]);
  const [members, setMembers] = useState([]);
  const [q, setQ] = useState('');
  const [form, setForm] = useState({
    memberCode: '', fullName: '', categoryCode: 'UG_STUDENT', department: '',
    batchYear: '2026', semesterOrYear: 'Year 1', mobile: '', email: '',
    createLogin: true, initialPassword: ''
  });
  const [csvText, setCsvText] = useState('');
  const [csvCreateLogins, setCsvCreateLogins] = useState(true);
  const [csvDefaultPwd, setCsvDefaultPwd] = useState('Student@123');
  const [batchForm, setBatchForm] = useState({
    currentBatchYear: '2026', newBatchYear: '2026', newSemesterOrYear: 'Year 2', markGraduated: false
  });

  // Fines & No-Dues
  const [fines, setFines] = useState([]);
  const [clearanceCode, setClearanceCode] = useState('');
  const [clearance, setClearance] = useState(null);

  // Reading Room Gate
  const [gateCode, setGateCode] = useState('');
  const [gateLogs, setGateLogs] = useState([]);

  // Caution Deposits & Subscriptions
  const [feePlans, setFeePlans] = useState([]);
  const [feeSummary, setFeeSummary] = useState(null);
  const [deposits, setDeposits] = useState([]);
  const [subscriptions, setSubscriptions] = useState([]);
  const [depForm, setDepForm] = useState({
    memberCodeOrBarcode: '', amount: '2000', entryType: 'DEPOSIT_COLLECTED', paymentMode: 'CASH', referenceNo: '', remarks: ''
  });
  const [subForm, setSubForm] = useState({
    memberCodeOrBarcode: '', planId: '', paymentMode: 'CASH', referenceNo: '', amountPaid: ''
  });
  const [planForm, setPlanForm] = useState({
    code: '', name: '', feeType: 'SUBSCRIPTION', categoryCode: 'UG_STUDENT', amount: '1000', durationDays: '365', refundable: false, blocksCirculation: true, active: true
  });

  const loadMembers = async (search = q) => {
    try {
      const [cats, mRes] = await Promise.all([
        listCategories(),
        searchMembers({ q: search || undefined, page: 0, size: 50 })
      ]);
      setCategories(cats || []);
      setMembers(mRes.content || []);
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to load members'));
    }
  };

  const loadFines = async () => {
    try {
      const res = await searchFines({ page: 0, size: 40 });
      setFines(res.content || []);
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to load fines'));
    }
  };

  const loadGate = async () => {
    try {
      const res = await listGateLogs({ page: 0, size: 30 });
      setGateLogs(res.content || []);
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to load gate logs'));
    }
  };

  const loadFees = async () => {
    try {
      const [plans, summary, depRes, subRes] = await Promise.all([
        listFeePlans(false),
        getFeeSummary(),
        listDeposits({ page: 0, size: 25 }),
        listSubscriptions({ page: 0, size: 25 })
      ]);
      setFeePlans(plans || []);
      setFeeSummary(summary);
      setDeposits(depRes.content || []);
      setSubscriptions(subRes.content || []);
      const firstSub = (plans || []).find(p => p.active && (p.feeType === 'SUBSCRIPTION' || p.feeType === 'BOOK_BANK'));
      if (firstSub && !subForm.planId) {
        setSubForm(prev => ({ ...prev, planId: String(firstSub.id) }));
      }
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to load deposits and subscriptions'));
    }
  };

  useEffect(() => {
    loadMembers('');
    loadFines();
    loadGate();
    loadFees();
  }, []);

  const handleCreateMember = async e => {
    e.preventDefault();
    try {
      await createMember(form);
      onNotify('success', `Member ${form.memberCode} created${form.createLogin ? ' with individual login' : ''}`);
      setForm({ ...form, memberCode: '', fullName: '', mobile: '', email: '', initialPassword: '' });
      await loadMembers();
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Failed to create member'));
    }
  };

  const handleImportCsv = async () => {
    try {
      const res = await importMembersCsv({
        csv: csvText,
        createLogins: csvCreateLogins,
        defaultPassword: csvDefaultPwd
      });
      onNotify('success', `Imported ${res.importedCount}/${res.totalRows} members (Logins created: ${res.loginsCreated}, Skipped: ${res.skippedCount})`);
      setCsvText('');
      await loadMembers();
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Member CSV import failed'));
    }
  };

  const handlePromoteBatch = async e => {
    e.preventDefault();
    try {
      const res = await promoteBatch(batchForm);
      onNotify('success', `Updated ${res.updatedCount} members in batch ${batchForm.currentBatchYear}`);
      await loadMembers();
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Batch update failed'));
    }
  };

  const handleUnlock = async userId => {
    try {
      await unlockUser(userId);
      onNotify('success', 'Student login unlocked');
      await loadMembers();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Unlock failed'));
    }
  };

  const handleResetPwd = async (userId, code) => {
    const pwd = window.prompt(`Enter new temporary password for ${code} (min 6 chars):`, 'Student@123');
    if (!pwd) return;
    try {
      await resetUserPassword(userId, pwd);
      onNotify('success', `Password reset for ${code}`);
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Password reset failed'));
    }
  };

  const handlePayFine = async (f, mode = 'CASH') => {
    try {
      const paid = await payFine(f.id, f.balanceAmount, mode);
      onNotify('success', `Fine ${paid.fineNo} settled via ${paid.paymentMode} (Receipt ${paid.receiptNo})`);
      await Promise.all([loadFines(), loadFees(), loadMembers()]);
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Payment failed'));
    }
  };

  const handleSettleAllFromDeposit = async () => {
    if (!clearance) return;
    try {
      const settled = await settleAllFinesFromDeposit(clearance.memberCode);
      onNotify('success', `Settled ${settled.length} fine(s) from Caution Deposit`);
      setClearance(await checkClearance(clearance.memberCode));
      await Promise.all([loadFines(), loadFees(), loadMembers()]);
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Could not settle fines from deposit'));
    }
  };

  const handleWaiveFine = async f => {
    const reason = window.prompt('Reason for waiving fine:', 'Approved by Librarian');
    if (!reason) return;
    try {
      await waiveFine(f.id, { reason });
      onNotify('success', `Fine ${f.fineNo} waived`);
      await loadFines();
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Waive failed'));
    }
  };

  const handleCheckClearance = async e => {
    e.preventDefault();
    if (!clearanceCode.trim()) return;
    try {
      setClearance(await checkClearance(clearanceCode.trim()));
    } catch (err) {
      setClearance(null);
      onNotify('error', extractErrorMessage(err, 'Member not found'));
    }
  };

  const handleIssueNoDues = async (refundDepositFlag = false) => {
    if (!clearance) return;
    try {
      const cert = await issueClearance(clearance.memberCode, {
        remarks: refundDepositFlag ? 'Cleared + Caution Deposit Refunded' : 'Cleared for Exam / Graduation',
        refundDeposit: refundDepositFlag,
        refundMode: 'CASH'
      });
      printNoDuesPdf(cert, clearance);
      onNotify('success', `Issued No-Dues Certificate ${cert.certificateNo}${Number(cert.refundedDepositAmount) > 0 ? ` (Refunded Rs. ${cert.refundedDepositAmount})` : ''}`);
      setClearance(await checkClearance(clearance.memberCode));
      await Promise.all([loadFees(), loadMembers()]);
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Cannot issue No-Dues'));
    }
  };

  const handleCollectDeposit = async e => {
    e.preventDefault();
    try {
      const d = await collectDeposit({
        ...depForm,
        amount: Number(depForm.amount)
      });
      onNotify('success', `Collected Rs. ${d.amount} (${d.entryType}) for ${d.memberCode}. New Balance: Rs. ${d.balanceAfter}`);
      setDepForm({ ...depForm, memberCodeOrBarcode: '', referenceNo: '', remarks: '' });
      await Promise.all([loadFees(), loadMembers()]);
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Failed to collect deposit'));
    }
  };

  const handleCollectSub = async e => {
    e.preventDefault();
    try {
      const s = await collectSubscription({
        ...subForm,
        planId: Number(subForm.planId),
        amountPaid: subForm.amountPaid ? Number(subForm.amountPaid) : undefined
      });
      onNotify('success', `Subscription ${s.receiptNo} active for ${s.memberCode} (${s.validFrom} to ${s.validTo})`);
      setSubForm({ ...subForm, memberCodeOrBarcode: '', referenceNo: '', amountPaid: '' });
      await Promise.all([loadFees(), loadMembers()]);
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Failed to collect subscription'));
    }
  };

  const handleSavePlan = async e => {
    e.preventDefault();
    try {
      const p = await upsertFeePlan({
        ...planForm,
        amount: Number(planForm.amount),
        durationDays: planForm.durationDays ? Number(planForm.durationDays) : null
      });
      onNotify('success', `Saved fee plan: ${p.code}`);
      setPlanForm({ ...planForm, code: '', name: '' });
      await loadFees();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Failed to save fee plan'));
    }
  };

  const handleGateScan = async e => {
    e.preventDefault();
    if (!gateCode.trim()) return;
    try {
      const log = await scanGate({ memberCodeOrBarcode: gateCode.trim(), deviceLabel: 'Main Reading Room' });
      onNotify('success', `${log.memberName}: ${log.exitAt ? 'Checked OUT' : 'Checked IN'}`);
      setGateCode('');
      await loadGate();
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Gate scan failed'));
    }
  };

  return (
    <div>
      <div className="flex-gap" style={{ marginBottom: 14 }}>
        <button className={`tab-btn ${subTab === 'members' ? 'active' : ''}`} onClick={() => setSubTab('members')}>
          <Users size={15} /> Members &amp; Logins
        </button>
        <button className={`tab-btn ${subTab === 'csv' ? 'active' : ''}`} onClick={() => setSubTab('csv')}>
          <Upload size={15} /> Bulk 500+ Student CSV Import
        </button>
        <button className={`tab-btn ${subTab === 'fees' ? 'active' : ''}`} onClick={() => setSubTab('fees')}>
          <Wallet size={15} /> Caution Deposits &amp; Subscriptions
        </button>
        <button className={`tab-btn ${subTab === 'fines' ? 'active' : ''}`} onClick={() => setSubTab('fines')}>
          <IndianRupee size={15} /> Fines &amp; No-Dues Clearance
        </button>
        <button className={`tab-btn ${subTab === 'gate' ? 'active' : ''}`} onClick={() => setSubTab('gate')}>
          <DoorOpen size={15} /> Reading Room Gate Log
        </button>
      </div>

      {subTab === 'members' && (
        <div className="grid-2">
          <div>
            <form className="card" onSubmit={handleCreateMember}>
              <h3 style={{ marginTop: 0 }}>Register Student / Faculty Member</h3>
              <div className="form-row">
                <div><label>Roll No / Member Code *</label><input required value={form.memberCode} onChange={e => setForm({ ...form, memberCode: e.target.value })} /></div>
                <div><label>Full Name *</label><input required value={form.fullName} onChange={e => setForm({ ...form, fullName: e.target.value })} /></div>
              </div>
              <div className="form-row">
                <div>
                  <label>Category</label>
                  <select value={form.categoryCode} onChange={e => setForm({ ...form, categoryCode: e.target.value })}>
                    {categories.map(c => <option key={c.code} value={c.code}>{c.name} ({c.maxBooks} books)</option>)}
                  </select>
                </div>
                <div><label>Department</label><input value={form.department} onChange={e => setForm({ ...form, department: e.target.value })} /></div>
                <div><label>Batch Year</label><input value={form.batchYear} onChange={e => setForm({ ...form, batchYear: e.target.value })} /></div>
              </div>
              <div className="form-row">
                <div><label>Mobile</label><input value={form.mobile} onChange={e => setForm({ ...form, mobile: e.target.value })} /></div>
                <div><label>Email</label><input value={form.email} onChange={e => setForm({ ...form, email: e.target.value })} /></div>
                <div><label>Initial Password (if login)</label><input placeholder="Default: Roll No" value={form.initialPassword} onChange={e => setForm({ ...form, initialPassword: e.target.value })} /></div>
              </div>
              <label style={{ display: 'inline-flex', alignItems: 'center', gap: 6, marginBottom: 10 }}>
                <input type="checkbox" style={{ width: 'auto' }} checked={form.createLogin} onChange={e => setForm({ ...form, createLogin: e.target.checked })} />
                Create Individual Student Login (Username = Roll No)
              </label>
              <div><button type="submit" className="btn btn-primary">Create Member</button></div>
            </form>

            <form className="card" onSubmit={handlePromoteBatch}>
              <h3 style={{ marginTop: 0 }}>End-of-Year Batch Promotion / Graduation</h3>
              <div className="form-row">
                <div><label>Current Batch Year</label><input value={batchForm.currentBatchYear} onChange={e => setBatchForm({ ...batchForm, currentBatchYear: e.target.value })} /></div>
                <div><label>New Semester/Year</label><input value={batchForm.newSemesterOrYear} onChange={e => setBatchForm({ ...batchForm, newSemesterOrYear: e.target.value })} /></div>
              </div>
              <label style={{ display: 'inline-flex', alignItems: 'center', gap: 6, marginBottom: 10 }}>
                <input type="checkbox" style={{ width: 'auto' }} checked={batchForm.markGraduated} onChange={e => setBatchForm({ ...batchForm, markGraduated: e.target.checked })} />
                Mark Batch GRADUATED (Auto-disables student logins)
              </label>
              <div><button type="submit" className="btn btn-accent btn-sm">Apply to Batch</button></div>
            </form>
          </div>

          <div className="card">
            <div className="flex-between" style={{ marginBottom: 10 }}>
              <h3 style={{ margin: 0 }}>Members Directory ({members.length})</h3>
              <div className="flex-gap">
                <input style={{ width: 180 }} placeholder="Search Roll No / Name..." value={q} onChange={e => setQ(e.target.value)} onKeyDown={e => e.key === 'Enter' && loadMembers(q)} />
                <button className="btn btn-sm btn-primary" onClick={() => loadMembers(q)}>Search</button>
              </div>
            </div>
            <table>
              <thead><tr><th>Code &amp; Name</th><th>Category / Batch</th><th>Loans</th><th>Deposit / Sub</th><th>Login</th><th>Actions</th></tr></thead>
              <tbody>
                {members.map(m => (
                  <tr key={m.id}>
                    <td><strong>{m.memberCode}</strong><div style={{ fontSize: 12, color: '#475569' }}>{m.fullName}</div></td>
                    <td>{m.categoryCode} · {m.batchYear || '-'}</td>
                    <td>{m.activeLoans}/{m.maxBooks}</td>
                    <td>
                      <div>Rs. {m.depositBalance}</div>
                      <span className={`badge ${m.subscriptionStatus === 'ACTIVE' || m.subscriptionStatus === 'NOT_REQUIRED' ? 'badge-green' : 'badge-red'}`}>
                        {m.subscriptionStatus}
                      </span>
                    </td>
                    <td>
                      {m.hasLogin ? (
                        <span className={`badge ${m.loginLocked ? 'badge-red' : 'badge-green'}`}>
                          {m.loginLocked ? 'LOCKED' : 'ACTIVE'}
                        </span>
                      ) : <span className="badge badge-slate">NO LOGIN</span>}
                    </td>
                    <td className="flex-gap">
                      {m.hasLogin ? (
                        <>
                          {m.loginLocked && <button className="btn btn-sm btn-accent" onClick={() => handleUnlock(m.userId)}>Unlock</button>}
                          <button className="btn btn-sm" onClick={() => handleResetPwd(m.userId, m.memberCode)}><KeyRound size={12} /> Reset</button>
                        </>
                      ) : (
                        <button className="btn btn-sm btn-primary" onClick={async () => {
                          await provisionMemberLogin(m.id, 'Student@123');
                          onNotify('success', `Login created for ${m.memberCode}`);
                          await loadMembers();
                        }}>Create Login</button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {subTab === 'csv' && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>Bulk Import 500+ Students (CSV)</h3>
          <p style={{ fontSize: 12, color: '#475569' }}>
            Columns: <code>member_code,full_name,category_code,department,batch_year,semester_or_year,mobile,email,password(optional)</code>
          </p>
          <div className="form-row" style={{ maxWidth: 600 }}>
            <div>
              <label>Default Password (if password column omitted)</label>
              <input value={csvDefaultPwd} onChange={e => setCsvDefaultPwd(e.target.value)} />
            </div>
            <div style={{ display: 'flex', alignItems: 'end' }}>
              <label style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                <input type="checkbox" style={{ width: 'auto' }} checked={csvCreateLogins} onChange={e => setCsvCreateLogins(e.target.checked)} />
                Auto-create individual student logins
              </label>
            </div>
          </div>
          <textarea
            rows={9}
            placeholder={'MBBS2026010,Kiran Kumar,UG_STUDENT,Anatomy,2026,Year 1,9876500010,kiran@college.edu'}
            value={csvText}
            onChange={e => setCsvText(e.target.value)}
          />
          <button className="btn btn-primary" style={{ marginTop: 10 }} onClick={handleImportCsv}>Import Students &amp; Provision Logins</button>
        </div>
      )}

      {subTab === 'fees' && (
        <div>
          {feeSummary && (
            <div className="kpi-grid">
              <div className="kpi-card"><div className="kpi-label">Deposits Collected</div><div className="kpi-val">Rs. {feeSummary.totalDepositsCollected}</div></div>
              <div className="kpi-card"><div className="kpi-label">Deposits Refunded</div><div className="kpi-val">Rs. {feeSummary.totalDepositsRefunded}</div></div>
              <div className="kpi-card"><div className="kpi-label">Net Deposits Held</div><div className="kpi-val">Rs. {feeSummary.netDepositsHeld}</div></div>
              <div className="kpi-card"><div className="kpi-label">Subscriptions Collected</div><div className="kpi-val">Rs. {feeSummary.totalSubscriptionsCollected}</div></div>
            </div>
          )}

          <div className="grid-2">
            <form className="card" onSubmit={handleCollectDeposit}>
              <h3 style={{ marginTop: 0 }}>Collect Caution Deposit / Advance Top-Up</h3>
              <div className="form-row">
                <div>
                  <label>Student Name, Roll No, or Barcode *</label>
                  <MemberSearchInput
                    required
                    value={depForm.memberCodeOrBarcode}
                    onChange={val => setDepForm({ ...depForm, memberCodeOrBarcode: val })}
                    placeholder="Type student name or Roll No..."
                  />
                </div>
              </div>
              <div className="form-row">
                <div>
                  <label>Entry Type</label>
                  <select value={depForm.entryType} onChange={e => setDepForm({ ...depForm, entryType: e.target.value })}>
                    <option value="DEPOSIT_COLLECTED">CAUTION DEPOSIT (Refundable)</option>
                    <option value="ADVANCE_TOPUP">ADVANCE TOP-UP</option>
                  </select>
                </div>
                <div><label>Amount (Rs.) *</label><input type="number" min="1" step="1" required value={depForm.amount} onChange={e => setDepForm({ ...depForm, amount: e.target.value })} /></div>
                <div>
                  <label>Payment Mode</label>
                  <select value={depForm.paymentMode} onChange={e => setDepForm({ ...depForm, paymentMode: e.target.value })}>
                    <option value="CASH">CASH</option>
                    <option value="UPI">UPI</option>
                    <option value="CARD">CARD</option>
                    <option value="BANK_TRANSFER">BANK_TRANSFER</option>
                  </select>
                </div>
              </div>
              <div className="form-row">
                <div><label>Reference / Transaction No</label><input value={depForm.referenceNo} onChange={e => setDepForm({ ...depForm, referenceNo: e.target.value })} /></div>
                <div><label>Remarks</label><input value={depForm.remarks} onChange={e => setDepForm({ ...depForm, remarks: e.target.value })} /></div>
              </div>
              <button type="submit" className="btn btn-primary">Collect Deposit</button>
            </form>

            <form className="card" onSubmit={handleCollectSub}>
              <h3 style={{ marginTop: 0 }}>Collect / Renew Library Subscription</h3>
              <div className="form-row">
                <div>
                  <label>Student Name, Roll No, or Barcode *</label>
                  <MemberSearchInput
                    required
                    value={subForm.memberCodeOrBarcode}
                    onChange={val => setSubForm({ ...subForm, memberCodeOrBarcode: val })}
                    placeholder="Type student name or Roll No..."
                  />
                </div>
              </div>
              <div className="form-row">
                <div>
                  <label>Subscription Plan *</label>
                  <select required value={subForm.planId} onChange={e => setSubForm({ ...subForm, planId: e.target.value })}>
                    <option value="">-- Select Plan --</option>
                    {feePlans.filter(p => p.active && (p.feeType === 'SUBSCRIPTION' || p.feeType === 'BOOK_BANK')).map(p => (
                      <option key={p.id} value={p.id}>
                        {p.name} (Rs. {p.amount} / {p.durationDays || 365}d)
                      </option>
                    ))}
                  </select>
                </div>
                <div>
                  <label>Payment Mode</label>
                  <select value={subForm.paymentMode} onChange={e => setSubForm({ ...subForm, paymentMode: e.target.value })}>
                    <option value="CASH">CASH</option>
                    <option value="UPI">UPI</option>
                    <option value="CARD">CARD</option>
                    <option value="BANK_TRANSFER">BANK_TRANSFER</option>
                  </select>
                </div>
              </div>
              <div className="form-row">
                <div><label>Custom Amount (optional)</label><input type="number" min="0" placeholder="Plan default" value={subForm.amountPaid} onChange={e => setSubForm({ ...subForm, amountPaid: e.target.value })} /></div>
                <div><label>Reference / Receipt No</label><input value={subForm.referenceNo} onChange={e => setSubForm({ ...subForm, referenceNo: e.target.value })} /></div>
              </div>
              <button type="submit" className="btn btn-accent">Activate / Renew Subscription</button>
            </form>
          </div>

          <div className="grid-2">
            <div className="card">
              <h3 style={{ marginTop: 0 }}>Recent Caution Deposit Ledger</h3>
              <table>
                <thead><tr><th>Student</th><th>Type</th><th>Amount</th><th>Balance</th><th>Mode</th></tr></thead>
                <tbody>
                  {deposits.map(d => (
                    <tr key={d.id}>
                      <td><strong>{d.memberCode}</strong><div style={{ fontSize: 11, color: '#475569' }}>{d.memberName}</div></td>
                      <td>{d.entryType}</td>
                      <td>Rs. {d.amount}</td>
                      <td><strong>Rs. {d.balanceAfter}</strong></td>
                      <td>{d.paymentMode}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="card">
              <h3 style={{ marginTop: 0 }}>Recent Subscriptions</h3>
              <table>
                <thead><tr><th>Student</th><th>Plan</th><th>Valid Till</th><th>Paid</th><th>Status</th></tr></thead>
                <tbody>
                  {subscriptions.map(s => (
                    <tr key={s.id}>
                      <td><strong>{s.memberCode}</strong><div style={{ fontSize: 11, color: '#475569' }}>{s.memberName}</div></td>
                      <td>{s.planName}</td>
                      <td>{s.validTo}</td>
                      <td>Rs. {s.amountPaid}</td>
                      <td><span className="badge badge-green">{s.status}</span></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <form className="card" onSubmit={handleSavePlan}>
            <h3 style={{ marginTop: 0 }}>Fee &amp; Deposit Plans Master ({feePlans.length})</h3>
            <div className="form-row">
              <div><label>Plan Code *</label><input required placeholder="e.g. SUB_SEM_UG" value={planForm.code} onChange={e => setPlanForm({ ...planForm, code: e.target.value })} /></div>
              <div><label>Plan Name *</label><input required placeholder="e.g. UG Semester Fee" value={planForm.name} onChange={e => setPlanForm({ ...planForm, name: e.target.value })} /></div>
              <div>
                <label>Type</label>
                <select value={planForm.feeType} onChange={e => setPlanForm({ ...planForm, feeType: e.target.value })}>
                  <option value="SUBSCRIPTION">SUBSCRIPTION</option>
                  <option value="BOOK_BANK">BOOK_BANK</option>
                  <option value="CAUTION_DEPOSIT">CAUTION_DEPOSIT</option>
                </select>
              </div>
              <div><label>Category (blank = all)</label><input value={planForm.categoryCode} onChange={e => setPlanForm({ ...planForm, categoryCode: e.target.value })} /></div>
              <div><label>Amount (Rs.)</label><input type="number" min="0" value={planForm.amount} onChange={e => setPlanForm({ ...planForm, amount: e.target.value })} /></div>
              <div><label>Duration (Days)</label><input type="number" min="1" value={planForm.durationDays} onChange={e => setPlanForm({ ...planForm, durationDays: e.target.value })} /></div>
            </div>
            <div className="flex-gap" style={{ marginBottom: 10 }}>
              <label style={{ display: 'inline-flex', alignItems: 'center', gap: 6, margin: 0 }}>
                <input type="checkbox" style={{ width: 'auto' }} checked={planForm.blocksCirculation} onChange={e => setPlanForm({ ...planForm, blocksCirculation: e.target.checked })} />
                Hard-block Issue / Renew / Reserve if expired
              </label>
              <label style={{ display: 'inline-flex', alignItems: 'center', gap: 6, margin: 0 }}>
                <input type="checkbox" style={{ width: 'auto' }} checked={planForm.refundable} onChange={e => setPlanForm({ ...planForm, refundable: e.target.checked })} />
                Refundable
              </label>
            </div>
            <button type="submit" className="btn btn-primary btn-sm">Save Fee Plan</button>
          </form>
        </div>
      )}

      {subTab === 'fines' && (
        <div className="grid-2">
          <div className="card">
            <h3 style={{ marginTop: 0 }}>Fine Ledger</h3>
            <table>
              <thead><tr><th>Fine No</th><th>Student</th><th>Balance</th><th>Status</th><th>Action</th></tr></thead>
              <tbody>
                {fines.map(f => (
                  <tr key={f.id}>
                    <td>{f.fineNo}<div style={{ fontSize: 11, color: '#475569' }}>{f.accessionNo}</div></td>
                    <td>{f.memberCode} — {f.memberName}</td>
                    <td><strong>Rs. {f.balanceAmount}</strong></td>
                    <td><span className={`badge ${f.status === 'PAID' || f.status === 'WAIVED' ? 'badge-green' : 'badge-red'}`}>{f.status}</span></td>
                    <td className="flex-gap">
                      {(f.status === 'UNPAID' || f.status === 'PARTIAL') && (
                        <>
                          <button className="btn btn-sm btn-primary" onClick={() => handlePayFine(f, 'CASH')}>Pay Cash/UPI</button>
                          <button className="btn btn-sm btn-accent" onClick={() => handlePayFine(f, 'DEPOSIT_ADJUSTMENT')}>Deduct Deposit</button>
                          <button className="btn btn-sm" onClick={() => handleWaiveFine(f)}>Waive</button>
                        </>
                      )}
                      {f.status === 'PAID' && (
                        <button className="btn btn-sm" onClick={() => printFineReceiptPdf(f)}><Printer size={12} /> Receipt</button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="card">
            <h3 style={{ marginTop: 0 }}><FileCheck2 size={16} /> Student No-Dues Clearance</h3>
            <form onSubmit={handleCheckClearance} className="flex-gap" style={{ marginBottom: 12 }}>
              <MemberSearchInput
                value={clearanceCode}
                onChange={setClearanceCode}
                statusFilter=""
                placeholder="Type student name, Roll No, or scan barcode..."
              />
              <button type="submit" className="btn btn-primary">Check Dues</button>
            </form>
            {clearance && (
              <div>
                <div className={`alert ${clearance.eligible ? 'alert-success' : 'alert-error'}`}>
                  <strong>{clearance.memberName}</strong> ({clearance.memberCode}) — {clearance.eligible ? 'ELIGIBLE FOR NO-DUES' : 'DUES PENDING'}
                  <div>Active Books: {clearance.activeLoansCount} · Unpaid Fines: Rs. {clearance.unpaidFinesTotal}</div>
                  <div>Caution Deposit Balance: <strong>Rs. {clearance.depositBalance}</strong> · Subscription: {clearance.subscriptionStatus}</div>
                </div>
                {Number(clearance.unpaidFinesTotal) > 0 && Number(clearance.depositBalance) >= Number(clearance.unpaidFinesTotal) && (
                  <button className="btn btn-primary btn-sm" style={{ marginBottom: 10 }} onClick={handleSettleAllFromDeposit}>
                    Deduct All Unpaid Fines (Rs. {clearance.unpaidFinesTotal}) from Deposit
                  </button>
                )}
                {clearance.eligible && (
                  <div className="flex-gap">
                    {Number(clearance.depositBalance) > 0 && (
                      <button className="btn btn-accent" onClick={() => handleIssueNoDues(true)}>
                        <Printer size={15} /> Refund Deposit (Rs. {clearance.depositBalance}) &amp; Issue No-Dues
                      </button>
                    )}
                    <button className="btn btn-primary" onClick={() => handleIssueNoDues(false)}>
                      <Printer size={15} /> Issue No-Dues Only
                    </button>
                  </div>
                )}
              </div>
            )}
          </div>
        </div>
      )}

      {subTab === 'gate' && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>After-Hours Reading Room Gate Check-In / Check-Out</h3>
          <form onSubmit={handleGateScan} className="flex-gap" style={{ marginBottom: 14 }}>
            <div style={{ flex: 1, maxWidth: 360 }}>
              <MemberSearchInput
                value={gateCode}
                onChange={setGateCode}
                placeholder="Type student name or scan ID barcode..."
              />
            </div>
            <button type="submit" className="btn btn-primary">Check In / Out</button>
          </form>
          <table>
            <thead><tr><th>Student</th><th>Department</th><th>Entry Time</th><th>Exit Time</th><th>Status</th></tr></thead>
            <tbody>
              {gateLogs.map(g => (
                <tr key={g.id}>
                  <td><strong>{g.memberCode}</strong> — {g.memberName}</td>
                  <td>{g.department || '-'}</td>
                  <td>{new Date(g.entryAt).toLocaleString()}</td>
                  <td>{g.exitAt ? new Date(g.exitAt).toLocaleString() : '-'}</td>
                  <td><span className={`badge ${g.exitAt ? 'badge-slate' : 'badge-green'}`}>{g.exitAt ? 'EXITED' : 'INSIDE'}</span></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
