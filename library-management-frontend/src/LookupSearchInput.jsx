import React, { useEffect, useRef, useState } from 'react';
import { searchCopies, searchMembers } from './api';

export function LookupSearchInput({
  value,
  onChange,
  onSelectItem,
  fetchItems,
  renderOption,
  placeholder,
  required = false
}) {
  const [options, setOptions] = useState([]);
  const [open, setOpen] = useState(false);
  const [loading, setLoading] = useState(false);
  const wrapRef = useRef(null);
  const timerRef = useRef(null);

  useEffect(() => {
    const handleOutside = e => {
      if (wrapRef.current && !wrapRef.current.contains(e.target)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, []);

  const runSearch = async qText => {
    setLoading(true);
    try {
      const items = await fetchItems(qText);
      setOptions(items || []);
    } catch {
      setOptions([]);
    } finally {
      setLoading(false);
    }
  };

  const handleInputChange = e => {
    const next = e.target.value;
    onChange(next);
    setOpen(true);
    clearTimeout(timerRef.current);
    timerRef.current = setTimeout(() => runSearch(next.trim()), 180);
  };

  const handleFocus = () => {
    setOpen(true);
    runSearch((value || '').trim());
  };

  return (
    <div className="autocomplete-wrap" ref={wrapRef}>
      <input
        required={required}
        placeholder={placeholder}
        value={value}
        onChange={handleInputChange}
        onFocus={handleFocus}
        autoComplete="off"
      />
      {open && (loading || options.length > 0) && (
        <div className="autocomplete-menu">
          {loading && <div className="autocomplete-empty">Searching...</div>}
          {!loading &&
            options.map((item, idx) => (
              <button
                key={item.id ?? idx}
                type="button"
                className="autocomplete-item"
                onMouseDown={e => {
                  e.preventDefault();
                  onSelectItem(item);
                  setOpen(false);
                }}
              >
                {renderOption(item)}
              </button>
            ))}
        </div>
      )}
    </div>
  );
}

export function MemberSearchInput({
  value,
  onChange,
  onSelectMember,
  statusFilter = 'ACTIVE',
  placeholder = 'Search by Student Name, Roll No, or scan barcode...',
  required = false
}) {
  return (
    <LookupSearchInput
      value={value}
      onChange={onChange}
      required={required}
      placeholder={placeholder}
      fetchItems={async q => {
        const res = await searchMembers({
          q: q || undefined,
          status: statusFilter || undefined,
          page: 0,
          size: 10
        });
        return res.content || [];
      }}
      onSelectItem={m => {
        onChange(m.memberCode);
        if (onSelectMember) onSelectMember(m);
      }}
      renderOption={m => (
        <div className="flex-between">
          <div>
            <strong>{m.fullName}</strong>{' '}
            <span style={{ color: '#475569' }}>({m.memberCode})</span>
            <div style={{ fontSize: 11, color: '#64748b' }}>
              {m.categoryCode} · {m.department || '-'} · Loans: {m.activeLoans}/{m.maxBooks}
            </div>
          </div>
          <span className={`badge ${m.status === 'ACTIVE' ? 'badge-green' : 'badge-slate'}`}>{m.status}</span>
        </div>
      )}
    />
  );
}

export function BookCopySearchInput({
  value,
  onChange,
  onSelectCopy,
  statusFilter,
  circulationTypeFilter,
  placeholder = 'Search by Book Title, Author, or scan barcode...',
  required = false
}) {
  return (
    <LookupSearchInput
      value={value}
      onChange={onChange}
      required={required}
      placeholder={placeholder}
      fetchItems={async q => {
        const res = await searchCopies({
          q: q || undefined,
          status: statusFilter || undefined,
          circulationType: circulationTypeFilter || undefined,
          page: 0,
          size: 12
        });
        return res.content || [];
      }}
      onSelectItem={c => {
        onChange(c.accessionNo);
        if (onSelectCopy) onSelectCopy(c);
      }}
      renderOption={c => (
        <div className="flex-between">
          <div>
            <strong>{c.title}</strong>
            <div style={{ fontSize: 11, color: '#64748b' }}>
              {c.accessionNo} · {c.authors} · Rack: {c.rackLocation || '-'}
            </div>
          </div>
          <span className={`badge ${c.status === 'AVAILABLE' ? 'badge-green' : c.status === 'ISSUED' ? 'badge-blue' : 'badge-amber'}`}>
            {c.status}
          </span>
        </div>
      )}
    />
  );
}
