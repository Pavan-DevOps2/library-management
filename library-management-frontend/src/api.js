import axios from 'axios';

const TOKEN_KEY = 'lib_auth_token';

const api = axios.create({
  baseURL: '/api',
  timeout: 20000
});

api.interceptors.request.use(config => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

export function getStoredToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function setStoredToken(token) {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_KEY);
  }
}

export function extractErrorMessage(err, fallback = 'Request failed') {
  const data = err?.response?.data;
  if (typeof data === 'string' && data.trim()) return data;
  if (data?.message) return data.message;
  if (data?.error) return data.error;
  return err?.message || fallback;
}

// --- Auth & Users ---
export const loginUser = payload => api.post('/auth/login', payload).then(r => r.data);
export const fetchMe = () => api.get('/auth/me').then(r => r.data);
export const changeMyPassword = payload => api.post('/auth/change-password', payload).then(r => r.data);
export const listUsers = params => api.get('/library/users', { params }).then(r => r.data);
export const createStaffUser = payload => api.post('/library/users', payload).then(r => r.data);
export const unlockUser = id => api.post(`/library/users/${id}/unlock`).then(r => r.data);
export const resetUserPassword = (id, newPassword) =>
  api.post(`/library/users/${id}/reset-password`, { newPassword }).then(r => r.data);

// --- Public OPAC & Catalog ---
export const searchOpacTitles = params => api.get('/library/opac/titles', { params }).then(r => r.data);
export const getTitleCopies = titleId => api.get(`/library/opac/titles/${titleId}/copies`).then(r => r.data);
export const createTitle = payload => api.post('/library/catalog/titles', payload).then(r => r.data);
export const updateTitle = (id, payload) => api.put(`/library/catalog/titles/${id}`, payload).then(r => r.data);
export const addCopies = payload => api.post('/library/catalog/copies', payload).then(r => r.data);
export const lookupCopy = code => api.get('/library/catalog/copies/lookup', { params: { code } }).then(r => r.data);
export const searchCopies = params => api.get('/library/catalog/copies/search', { params }).then(r => r.data);
export const updateCopy = (copyId, payload) => api.put(`/library/catalog/copies/${copyId}`, payload).then(r => r.data);
export const importCatalogCsv = csv => api.post('/library/catalog/import-csv', { csv }).then(r => r.data);

// --- Members & Categories ---
export const listCategories = () => api.get('/library/categories').then(r => r.data);
export const upsertCategory = payload => api.post('/library/categories', payload).then(r => r.data);
export const searchMembers = params => api.get('/library/members', { params }).then(r => r.data);
export const lookupMember = code => api.get('/library/members/lookup', { params: { code } }).then(r => r.data);
export const createMember = payload => api.post('/library/members', payload).then(r => r.data);
export const updateMember = (id, payload) => api.put(`/library/members/${id}`, payload).then(r => r.data);
export const provisionMemberLogin = (id, initialPassword) =>
  api.post(`/library/members/${id}/provision-login`, { initialPassword }).then(r => r.data);
export const importMembersCsv = payload => api.post('/library/members/import-csv', payload).then(r => r.data);
export const promoteBatch = payload => api.post('/library/members/promote-batch', payload).then(r => r.data);

// --- Circulation & Reservations ---
export const issueBook = payload => api.post('/library/circulation/issue', payload).then(r => r.data);
export const returnBook = payload => api.post('/library/circulation/return', payload).then(r => r.data);
export const renewBook = txnId => api.post('/library/circulation/renew', { txnId }).then(r => r.data);
export const searchTransactions = params => api.get('/library/circulation/transactions', { params }).then(r => r.data);
export const getMemberActiveLoans = memberId => api.get(`/library/circulation/member/${memberId}/active`).then(r => r.data);
export const listReservations = params => api.get('/library/reservations', { params }).then(r => r.data);
export const placeReservation = payload => api.post('/library/reservations', payload).then(r => r.data);
export const cancelReservation = id => api.post(`/library/reservations/${id}/cancel`).then(r => r.data);

// --- Student Self-Service ---
export const getStudentProfile = () => api.get('/library/student/profile').then(r => r.data);
export const getStudentLoans = params => api.get('/library/student/loans', { params }).then(r => r.data);
export const getStudentReservations = () => api.get('/library/student/reservations').then(r => r.data);
export const getStudentFines = () => api.get('/library/student/fines').then(r => r.data);
export const getStudentFinancials = () => api.get('/library/student/financials').then(r => r.data);

// --- Fines, Fees, Deposits, Subscriptions & Clearance ---
export const getDashboard = () => api.get('/library/dashboard').then(r => r.data);
export const searchFines = params => api.get('/library/fines', { params }).then(r => r.data);
export const payFine = (id, amount, paymentMode = 'CASH') =>
  api.post(`/library/fines/${id}/pay`, { amount, paymentMode }).then(r => r.data);
export const waiveFine = (id, payload) => api.post(`/library/fines/${id}/waive`, payload).then(r => r.data);
export const settleAllFinesFromDeposit = code =>
  api.post('/library/fines/settle-from-deposit', null, { params: { code } }).then(r => r.data);
export const checkClearance = code => api.get('/library/clearance/check', { params: { code } }).then(r => r.data);
export const issueClearance = (code, payload) =>
  api.post('/library/clearance/issue', payload, { params: { code } }).then(r => r.data);

export const listFeePlans = (activeOnly = false) =>
  api.get('/library/fees/plans', { params: { activeOnly } }).then(r => r.data);
export const upsertFeePlan = payload => api.post('/library/fees/plans', payload).then(r => r.data);
export const getFeeSummary = () => api.get('/library/fees/summary').then(r => r.data);
export const listDeposits = params => api.get('/library/fees/deposits', { params }).then(r => r.data);
export const collectDeposit = payload => api.post('/library/fees/deposits/collect', payload).then(r => r.data);
export const refundDeposit = payload => api.post('/library/fees/deposits/refund', payload).then(r => r.data);
export const listSubscriptions = params => api.get('/library/fees/subscriptions', { params }).then(r => r.data);
export const collectSubscription = payload => api.post('/library/fees/subscriptions/collect', payload).then(r => r.data);
export const listAudits = () => api.get('/library/audits').then(r => r.data);
export const startAudit = auditName => api.post('/library/audits', { auditName }).then(r => r.data);
export const getAuditDetail = auditId => api.get(`/library/audits/${auditId}`).then(r => r.data);
export const scanAuditCopy = (auditId, copyBarcodeOrAccession) =>
  api.post(`/library/audits/${auditId}/scan`, { copyBarcodeOrAccession }).then(r => r.data);
export const closeAudit = auditId => api.post(`/library/audits/${auditId}/close`).then(r => r.data);
export const scanGate = payload => api.post('/library/gate/scan', payload).then(r => r.data);
export const listGateLogs = params => api.get('/library/gate/logs', { params }).then(r => r.data);
