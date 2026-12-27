import React, { useEffect, useState } from 'react';
import { BookPlus, ClipboardCheck, Printer, Upload } from 'lucide-react';
import { BookCopySearchInput } from './LookupSearchInput';
import {
  addCopies,
  closeAudit,
  createTitle,
  extractErrorMessage,
  getAuditDetail,
  getTitleCopies,
  importCatalogCsv,
  listAudits,
  scanAuditCopy,
  searchOpacTitles,
  startAudit
} from './api';
import { printBookLabelsPdf } from './pdfUtils';

export default function CatalogAndAuditPanel({ onNotify, onRefreshDashboard }) {
  const [subTab, setSubTab] = useState('catalog');
  const [q, setQ] = useState('');
  const [titles, setTitles] = useState([]);
  const [selectedTitle, setSelectedTitle] = useState(null);
  const [copies, setCopies] = useState([]);
  const [titleForm, setTitleForm] = useState({
    isbn13: '', title: '', authors: '', publisher: '', edition: '', pubYear: '',
    department: '', subject: '', callNumber: '', category: 'TEXTBOOK'
  });
  const [copyForm, setCopyForm] = useState({
    quantity: 1, rackLocation: '', price: '', circulationType: 'LENDABLE', vendorName: '', invoiceNo: ''
  });
  const [csvText, setCsvText] = useState('');

  // Stock Audit state
  const [audits, setAudits] = useState([]);
  const [newAuditName, setNewAuditName] = useState('');
  const [activeAudit, setActiveAudit] = useState(null);
  const [auditScanCode, setAuditScanCode] = useState('');

  const loadTitles = async (search = q) => {
    try {
      const res = await searchOpacTitles({ q: search || undefined, page: 0, size: 40 });
      setTitles(res.content || []);
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to load catalog'));
    }
  };

  const loadAudits = async () => {
    try {
      setAudits(await listAudits());
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to load audits'));
    }
  };

  useEffect(() => {
    loadTitles('');
    loadAudits();
  }, []);

  const selectTitle = async t => {
    setSelectedTitle(t);
    try {
      setCopies(await getTitleCopies(t.id));
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Failed to load copies'));
    }
  };

  const handleCreateTitle = async e => {
    e.preventDefault();
    try {
      const created = await createTitle({
        ...titleForm,
        pubYear: titleForm.pubYear ? Number(titleForm.pubYear) : null
      });
      onNotify('success', `Created title: ${created.title}`);
      setTitleForm({
        isbn13: '', title: '', authors: '', publisher: '', edition: '', pubYear: '',
        department: '', subject: '', callNumber: '', category: 'TEXTBOOK'
      });
      await loadTitles();
      await selectTitle(created);
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Failed to create title'));
    }
  };

  const handleAddCopies = async e => {
    e.preventDefault();
    if (!selectedTitle) return;
    try {
      const added = await addCopies({
        titleId: selectedTitle.id,
        quantity: Number(copyForm.quantity) || 1,
        rackLocation: copyForm.rackLocation,
        price: copyForm.price ? Number(copyForm.price) : 0,
        circulationType: copyForm.circulationType,
        vendorName: copyForm.vendorName,
        invoiceNo: copyForm.invoiceNo
      });
      onNotify('success', `Added ${added.length} physical copy/copies with accession barcodes`);
      await selectTitle(selectedTitle);
      await loadTitles();
      onRefreshDashboard();
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Failed to add copies'));
    }
  };

  const handleCsvImport = async () => {
    try {
      const res = await importCatalogCsv(csvText);
      onNotify('success', `Imported ${res.importedCount}/${res.totalRows} titles (skipped ${res.skippedCount})`);
      setCsvText('');
      await loadTitles();
      onRefreshDashboard();
    } catch (e) {
      onNotify('error', extractErrorMessage(e, 'Catalog CSV import failed'));
    }
  };

  const handleStartAudit = async e => {
    e.preventDefault();
    if (!newAuditName.trim()) return;
    try {
      const a = await startAudit(newAuditName.trim());
      setNewAuditName('');
      await loadAudits();
      setActiveAudit(await getAuditDetail(a.id));
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Failed to start audit'));
    }
  };

  const handleAuditScan = async e => {
    e.preventDefault();
    if (!activeAudit || !auditScanCode.trim()) return;
    try {
      const detail = await scanAuditCopy(activeAudit.summary.id, auditScanCode.trim());
      setActiveAudit(detail);
      setAuditScanCode('');
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Scan failed'));
    }
  };

  const handleCloseAudit = async id => {
    try {
      const detail = await closeAudit(id);
      setActiveAudit(detail);
      await loadAudits();
      onNotify('success', `Audit closed: Found ${detail.summary.totalFound}, Missing ${detail.summary.totalMissing}`);
    } catch (err) {
      onNotify('error', extractErrorMessage(err, 'Failed to close audit'));
    }
  };

  return (
    <div>
      <div className="flex-gap" style={{ marginBottom: 14 }}>
        <button className={`tab-btn ${subTab === 'catalog' ? 'active' : ''}`} onClick={() => setSubTab('catalog')}>
          <BookPlus size={15} /> Catalog &amp; Accession Copies
        </button>
        <button className={`tab-btn ${subTab === 'csv' ? 'active' : ''}`} onClick={() => setSubTab('csv')}>
          <Upload size={15} /> Bulk Book CSV Import
        </button>
        <button className={`tab-btn ${subTab === 'audit' ? 'active' : ''}`} onClick={() => setSubTab('audit')}>
          <ClipboardCheck size={15} /> Annual Stock Verification
        </button>
      </div>

      {subTab === 'catalog' && (
        <div className="grid-2">
          <div>
            <form className="card" onSubmit={handleCreateTitle}>
              <h3 style={{ marginTop: 0 }}>Add New Book Title</h3>
              <div className="form-row">
                <div><label>Title *</label><input required value={titleForm.title} onChange={e => setTitleForm({ ...titleForm, title: e.target.value })} /></div>
                <div><label>Authors *</label><input required value={titleForm.authors} onChange={e => setTitleForm({ ...titleForm, authors: e.target.value })} /></div>
              </div>
              <div className="form-row">
                <div><label>ISBN-13</label><input value={titleForm.isbn13} onChange={e => setTitleForm({ ...titleForm, isbn13: e.target.value })} /></div>
                <div><label>Publisher</label><input value={titleForm.publisher} onChange={e => setTitleForm({ ...titleForm, publisher: e.target.value })} /></div>
                <div><label>Edition</label><input value={titleForm.edition} onChange={e => setTitleForm({ ...titleForm, edition: e.target.value })} /></div>
              </div>
              <div className="form-row">
                <div><label>Department</label><input value={titleForm.department} onChange={e => setTitleForm({ ...titleForm, department: e.target.value })} /></div>
                <div><label>Call Number</label><input value={titleForm.callNumber} onChange={e => setTitleForm({ ...titleForm, callNumber: e.target.value })} /></div>
                <div>
                  <label>Category</label>
                  <select value={titleForm.category} onChange={e => setTitleForm({ ...titleForm, category: e.target.value })}>
                    <option value="TEXTBOOK">TEXTBOOK</option>
                    <option value="REFERENCE">REFERENCE</option>
                    <option value="JOURNAL">JOURNAL</option>
                    <option value="QUESTION_BANK">QUESTION_BANK</option>
                  </select>
                </div>
              </div>
              <button type="submit" className="btn btn-primary">Save Book Title</button>
            </form>

            <div className="card">
              <div className="flex-between" style={{ marginBottom: 10 }}>
                <h3 style={{ margin: 0 }}>Titles ({titles.length})</h3>
                <div className="flex-gap">
                  <input style={{ width: 180 }} placeholder="Search title/author..." value={q} onChange={e => setQ(e.target.value)} onKeyDown={e => e.key === 'Enter' && loadTitles(q)} />
                  <button className="btn btn-sm btn-primary" onClick={() => loadTitles(q)}>Search</button>
                </div>
              </div>
              <table>
                <thead><tr><th>Title</th><th>Dept / Rack</th><th>Copies</th><th></th></tr></thead>
                <tbody>
                  {titles.map(t => (
                    <tr key={t.id} style={{ background: selectedTitle?.id === t.id ? '#eff6ff' : undefined }}>
                      <td><strong>{t.title}</strong><div style={{ fontSize: 12, color: '#475569' }}>{t.authors}</div></td>
                      <td>{t.department || '-'} / {t.primaryRack || '-'}</td>
                      <td>{t.availableCopies}/{t.totalCopies}</td>
                      <td><button className="btn btn-sm" onClick={() => selectTitle(t)}>Manage Copies</button></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div>
            {selectedTitle ? (
              <div className="card">
                <div className="flex-between">
                  <h3 style={{ margin: 0 }}>{selectedTitle.title}</h3>
                  {copies.length > 0 && (
                    <button className="btn btn-sm btn-accent" onClick={() => printBookLabelsPdf(copies)}>
                      <Printer size={14} /> Print Labels PDF
                    </button>
                  )}
                </div>
                <form onSubmit={handleAddCopies} style={{ marginTop: 12, paddingBottom: 12, borderBottom: '1px solid #e2e8f0' }}>
                  <div className="form-row">
                    <div><label>Add Quantity</label><input type="number" min="1" max="50" value={copyForm.quantity} onChange={e => setCopyForm({ ...copyForm, quantity: e.target.value })} /></div>
                    <div><label>Rack Location</label><input placeholder="Rack A-2" value={copyForm.rackLocation} onChange={e => setCopyForm({ ...copyForm, rackLocation: e.target.value })} /></div>
                    <div>
                      <label>Type</label>
                      <select value={copyForm.circulationType} onChange={e => setCopyForm({ ...copyForm, circulationType: e.target.value })}>
                        <option value="LENDABLE">LENDABLE</option>
                        <option value="REFERENCE_ONLY">REFERENCE_ONLY</option>
                      </select>
                    </div>
                  </div>
                  <div className="form-row">
                    <div><label>Vendor</label><input value={copyForm.vendorName} onChange={e => setCopyForm({ ...copyForm, vendorName: e.target.value })} /></div>
                    <div><label>Invoice No</label><input value={copyForm.invoiceNo} onChange={e => setCopyForm({ ...copyForm, invoiceNo: e.target.value })} /></div>
                    <div><label>Price (Rs.)</label><input type="number" value={copyForm.price} onChange={e => setCopyForm({ ...copyForm, price: e.target.value })} /></div>
                  </div>
                  <button type="submit" className="btn btn-primary btn-sm">Generate Accession Copies</button>
                </form>

                <table style={{ marginTop: 10 }}>
                  <thead><tr><th>Accession / Barcode</th><th>Rack</th><th>Type</th><th>Status</th></tr></thead>
                  <tbody>
                    {copies.map(c => (
                      <tr key={c.id}>
                        <td><strong>{c.accessionNo}</strong></td>
                        <td>{c.rackLocation || '-'}</td>
                        <td>{c.circulationType}</td>
                        <td><span className={`badge ${c.status === 'AVAILABLE' ? 'badge-green' : 'badge-amber'}`}>{c.status}</span></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <div className="card" style={{ color: '#64748b' }}>Select any book title on the left to manage physical copies or print barcode labels.</div>
            )}
          </div>
        </div>
      )}

      {subTab === 'csv' && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>Bulk Import Books CSV</h3>
          <p style={{ fontSize: 12, color: '#475569' }}>
            Columns: <code>isbn13,title,authors,publisher,edition,pubYear,department,subject,callNumber,category,rackLocation,copies</code>
          </p>
          <textarea
            rows={8}
            placeholder={'9780198099994,Robbins Basic Pathology,Vinay Kumar,Elsevier,10th,2018,Pathology,Pathology,QZ 4 R632,TEXTBOOK,Rack C-1,5'}
            value={csvText}
            onChange={e => setCsvText(e.target.value)}
          />
          <button className="btn btn-primary" style={{ marginTop: 10 }} onClick={handleCsvImport}>Import Catalog CSV</button>
        </div>
      )}

      {subTab === 'audit' && (
        <div className="grid-2">
          <div className="card">
            <h3 style={{ marginTop: 0 }}>Stock Audit Sessions</h3>
            <form onSubmit={handleStartAudit} className="flex-gap" style={{ marginBottom: 12 }}>
              <input placeholder="e.g. Annual Audit 2026" value={newAuditName} onChange={e => setNewAuditName(e.target.value)} />
              <button type="submit" className="btn btn-primary">Start Audit</button>
            </form>
            <table>
              <thead><tr><th>Name</th><th>Status</th><th>Found / Expected</th><th></th></tr></thead>
              <tbody>
                {audits.map(a => (
                  <tr key={a.id}>
                    <td><strong>{a.auditName}</strong></td>
                    <td><span className={`badge ${a.status === 'OPEN' ? 'badge-blue' : 'badge-green'}`}>{a.status}</span></td>
                    <td>{a.totalFound} / {a.totalExpected}</td>
                    <td><button className="btn btn-sm" onClick={async () => setActiveAudit(await getAuditDetail(a.id))}>Open</button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {activeAudit && (
            <div className="card">
              <div className="flex-between">
                <h3 style={{ margin: 0 }}>{activeAudit.summary.auditName}</h3>
                {activeAudit.summary.status === 'OPEN' && (
                  <button className="btn btn-sm btn-danger" onClick={() => handleCloseAudit(activeAudit.summary.id)}>Close Audit</button>
                )}
              </div>
              {activeAudit.summary.status === 'OPEN' && (
                <form onSubmit={handleAuditScan} className="flex-gap" style={{ margin: '12px 0' }}>
                  <BookCopySearchInput
                    value={auditScanCode}
                    onChange={setAuditScanCode}
                    placeholder="Type book title or scan shelf barcode..."
                  />
                  <button type="submit" className="btn btn-primary btn-sm">Record Scan</button>
                </form>
              )}
              <div style={{ fontSize: 13, marginBottom: 8 }}>
                Scanned: <strong>{activeAudit.scannedCopies.length}</strong> · Missing (Expected Available): <strong>{activeAudit.missingCopies.length}</strong>
              </div>
              <table>
                <thead><tr><th>Missing Accession</th><th>Book Title</th><th>Rack</th></tr></thead>
                <tbody>
                  {activeAudit.missingCopies.slice(0, 25).map(m => (
                    <tr key={m.id}><td>{m.accessionNo}</td><td>{m.title}</td><td>{m.rackLocation || '-'}</td></tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
