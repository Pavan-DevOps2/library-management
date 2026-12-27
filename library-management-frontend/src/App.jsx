import React, { useEffect, useState } from 'react';
import { BookOpen, KeyRound, LayoutDashboard, LogIn, LogOut, ShieldCheck, Users } from 'lucide-react';
import {
  changeMyPassword,
  extractErrorMessage,
  fetchMe,
  getDashboard,
  getStoredToken,
  loginUser,
  setStoredToken
} from './api';
import LibrarianDesk from './LibrarianDesk';
import CatalogAndAuditPanel from './CatalogAndAuditPanel';
import MembersAndClearancePanel from './MembersAndClearancePanel';
import StudentPortal from './StudentPortal';

const QUICK_DEMO_ACCOUNTS = [
  { label: 'Admin', username: 'libadmin', pass: 'Admin@123' },
  { label: 'Librarian', username: 'librarian', pass: 'Lib@1234' },
  { label: 'Assistant', username: 'assistant', pass: 'Asst@123' },
  { label: 'UG Student', username: 'MBBS2026001', pass: 'Student@123' },
  { label: 'PG Student', username: 'PG2026001', pass: 'PgStu@123' },
  { label: 'Faculty', username: 'FAC2026001', pass: 'Faculty@123' }
];

export default function App() {
  const [user, setUser] = useState(null);
  const [loadingAuth, setLoadingAuth] = useState(true);
  const [activeTab, setActiveTab] = useState('login'); // login | desk | catalog | members | student
  const [notice, setNotice] = useState(null);

  // Login & Password Change
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [pwdForm, setPwdForm] = useState({ currentPassword: '', newPassword: '' });

  // Staff Dashboard
  const [dashboard, setDashboard] = useState(null);

  const notify = (type, message) => {
    setNotice({ type, message });
    setTimeout(() => setNotice(prev => (prev?.message === message ? null : prev)), 6000);
  };

  const loadDashboard = async () => {
    try {
      setDashboard(await getDashboard());
    } catch {
      // ignore if student
    }
  };

  useEffect(() => {
    const token = getStoredToken();
    if (!token) {
      setLoadingAuth(false);
      return;
    }
    fetchMe()
      .then(u => {
        setUser(u);
        setActiveTab(u.roleCode === 'STUDENT' ? 'student' : 'desk');
        if (u.roleCode !== 'STUDENT') loadDashboard();
      })
      .catch(() => setStoredToken(null))
      .finally(() => setLoadingAuth(false));
  }, []);

  const handleLogin = async e => {
    e.preventDefault();
    try {
      const res = await loginUser({ username, password });
      setStoredToken(res.token);
      setUser(res.user);
      setUsername('');
      setPassword('');
      setActiveTab(res.user.roleCode === 'STUDENT' ? 'student' : 'desk');
      if (res.user.roleCode !== 'STUDENT') loadDashboard();
      notify('success', `Welcome, ${res.user.fullName}`);
    } catch (err) {
      notify('error', extractErrorMessage(err, 'Login failed'));
    }
  };

  const handleChangePwd = async e => {
    e.preventDefault();
    try {
      await changeMyPassword(pwdForm);
      setUser({ ...user, passwordChangeRequired: false });
      setPwdForm({ currentPassword: '', newPassword: '' });
      notify('success', 'Password changed successfully');
    } catch (err) {
      notify('error', extractErrorMessage(err, 'Failed to change password'));
    }
  };

  const handleLogout = () => {
    setStoredToken(null);
    setUser(null);
    setDashboard(null);
    setActiveTab('login');
  };

  if (loadingAuth) {
    return <div className="container">Loading Library System...</div>;
  }

  const isStaff = user && user.roleCode !== 'STUDENT';

  return (
    <div>
      <header className="topbar">
        <div className="brand">
          <BookOpen size={22} />
          <span>Central Academic Library System</span>
        </div>
        <div className="flex-gap">
          {user ? (
            <>
              <span style={{ fontSize: 13 }}>
                <strong>{user.fullName}</strong> ({user.roleName})
              </span>
              <button className="btn btn-sm" onClick={handleLogout}>
                <LogOut size={14} /> Logout
              </button>
            </>
          ) : (
            <button className="btn btn-sm btn-accent" onClick={() => setActiveTab('login')}>
              <LogIn size={14} /> Student / Staff Login
            </button>
          )}
        </div>
      </header>

      {user && (
        <nav className="nav-tabs">
          {user.roleCode === 'STUDENT' && (
            <button className={`tab-btn ${activeTab === 'student' ? 'active' : ''}`} onClick={() => setActiveTab('student')}>
              <BookOpen size={15} /> Student Library Portal
            </button>
          )}
          {isStaff && (
            <>
              <button className={`tab-btn ${activeTab === 'desk' ? 'active' : ''}`} onClick={() => setActiveTab('desk')}>
                <LayoutDashboard size={15} /> Circulation Desk
              </button>
              <button className={`tab-btn ${activeTab === 'catalog' ? 'active' : ''}`} onClick={() => setActiveTab('catalog')}>
                <BookOpen size={15} /> Catalog &amp; Stock Audit
              </button>
              <button className={`tab-btn ${activeTab === 'members' ? 'active' : ''}`} onClick={() => setActiveTab('members')}>
                <Users size={15} /> Students, Fees &amp; Gate
              </button>
            </>
          )}
        </nav>
      )}

      <main className="container">
        {notice && (
          <div className={`alert ${notice.type === 'error' ? 'alert-error' : 'alert-success'}`}>
            {notice.message}
          </div>
        )}

        {user?.passwordChangeRequired && (
          <form className="card" onSubmit={handleChangePwd} style={{ borderColor: '#d97706' }}>
            <h3 style={{ marginTop: 0, color: '#92400e' }}>First-Time Login: Please Change Your Password</h3>
            <div className="form-row">
              <div>
                <label>Current Password</label>
                <input type="password" required value={pwdForm.currentPassword} onChange={e => setPwdForm({ ...pwdForm, currentPassword: e.target.value })} />
              </div>
              <div>
                <label>New Password (min 6 chars)</label>
                <input type="password" required minLength={6} value={pwdForm.newPassword} onChange={e => setPwdForm({ ...pwdForm, newPassword: e.target.value })} />
              </div>
            </div>
            <button type="submit" className="btn btn-primary btn-sm">Update Password</button>
          </form>
        )}

        {isStaff && dashboard && (
          <div className="kpi-grid">
            <div className="kpi-card"><div className="kpi-label">Titles / Copies</div><div className="kpi-val">{dashboard.totalTitles} / {dashboard.totalCopies}</div></div>
            <div className="kpi-card"><div className="kpi-label">Available / Issued</div><div className="kpi-val">{dashboard.availableCopies} / {dashboard.issuedCopies}</div></div>
            <div className="kpi-card"><div className="kpi-label">Active Members / Logins</div><div className="kpi-val">{dashboard.activeMembers} / {dashboard.studentLogins}</div></div>
            <div className="kpi-card"><div className="kpi-label">Overdue Loans</div><div className="kpi-val" style={{ color: dashboard.overdueLoans > 0 ? '#dc2626' : '#16a34a' }}>{dashboard.overdueLoans}</div></div>
            <div className="kpi-card"><div className="kpi-label">Reading Room Inside</div><div className="kpi-val">{dashboard.readingRoomInside}</div></div>
            <div className="kpi-card"><div className="kpi-label">Unpaid Fines</div><div className="kpi-val">Rs. {dashboard.totalUnpaidFines}</div></div>
            <div className="kpi-card"><div className="kpi-label">Deposits Held</div><div className="kpi-val">Rs. {dashboard.netDepositsHeld}</div></div>
            <div className="kpi-card"><div className="kpi-label">Subscriptions</div><div className="kpi-val">Rs. {dashboard.totalSubscriptionsCollected}</div></div>
          </div>
        )}

        {!user && (
          <form className="card login-box" onSubmit={handleLogin}>
            <h2 style={{ marginTop: 0 }}>Library Sign In</h2>
            <p style={{ fontSize: 12, color: '#475569' }}>Students sign in with their Roll Number (e.g., <code>MBBS2026001</code>). Staff sign in with library credentials.</p>
            <div style={{ marginBottom: 10 }}>
              <label>Username / Roll No</label>
              <input required value={username} onChange={e => setUsername(e.target.value)} />
            </div>
            <div style={{ marginBottom: 14 }}>
              <label>Password</label>
              <input type="password" required value={password} onChange={e => setPassword(e.target.value)} />
            </div>
            <button type="submit" className="btn btn-primary" style={{ width: '100%', justifyContent: 'center' }}>
              Sign In
            </button>

            <div style={{ marginTop: 18, paddingTop: 14, borderTop: '1px solid #e2e8f0' }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 12, fontWeight: 600, color: '#475569', marginBottom: 10 }}>
                <ShieldCheck size={14} /> Quick Demo Accounts (click to fill)
              </div>
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', gap: 8 }}>
                {QUICK_DEMO_ACCOUNTS.map(item => (
                  <button
                    key={item.username}
                    type="button"
                    className="btn btn-sm"
                    style={{ justifyContent: 'flex-start', textAlign: 'left', padding: '6px 10px' }}
                    onClick={() => {
                      setUsername(item.username);
                      setPassword(item.pass);
                      setNotice(null);
                    }}
                  >
                    <KeyRound size={12} />
                    <span>
                      <strong>{item.label}</strong> <small style={{ color: '#64748b' }}>({item.username})</small>
                    </span>
                  </button>
                ))}
              </div>
            </div>
          </form>
        )}

        {user?.roleCode === 'STUDENT' && activeTab === 'student' && <StudentPortal onNotify={notify} />}
        {isStaff && activeTab === 'desk' && <LibrarianDesk onNotify={notify} onRefreshDashboard={loadDashboard} />}
        {isStaff && activeTab === 'catalog' && <CatalogAndAuditPanel onNotify={notify} onRefreshDashboard={loadDashboard} />}
        {isStaff && activeTab === 'members' && <MembersAndClearancePanel onNotify={notify} onRefreshDashboard={loadDashboard} />}
      </main>
    </div>
  );
}
