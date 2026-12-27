package com.library.management.service;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.entity.LibBookCopy;
import com.library.management.entity.LibBookTitle;
import com.library.management.repository.LibBookCopyRepository;
import com.library.management.repository.LibBookTitleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Year;
import java.util.*;

@Service
public class LibCatalogService {
    private final LibBookTitleRepository titleRepository;
    private final LibBookCopyRepository copyRepository;
    private final LibSequenceService sequenceService;

    public LibCatalogService(
        LibBookTitleRepository titleRepository,
        LibBookCopyRepository copyRepository,
        LibSequenceService sequenceService
    ) {
        this.titleRepository = titleRepository;
        this.copyRepository = copyRepository;
        this.sequenceService = sequenceService;
    }

    @Transactional(readOnly = true)
    public PageResponse<TitleView> searchTitles(String q, String department, String category, int page, int size) {
        PageRequest pageable = PageRequest.of(
            Math.max(0, page),
            Math.max(1, Math.min(size, 100)),
            Sort.by(Sort.Direction.ASC, "title")
        );
        Page<LibBookTitle> titles = titleRepository.search(
            trimToNull(q), trimToNull(department), trimToNull(category), pageable
        );
        List<Long> titleIds = titles.getContent().stream().map(LibBookTitle::getId).toList();
        Map<Long, Map<String, Long>> counts = new HashMap<>();
        if (!titleIds.isEmpty()) {
            for (Object[] row : copyRepository.countStatusByTitleIds(titleIds)) {
                Long tid = (Long) row[0];
                String st = (String) row[1];
                Long cnt = (Long) row[2];
                counts.computeIfAbsent(tid, k -> new HashMap<>()).put(st, cnt);
            }
        }
        return PageResponse.from(titles, t -> toTitleView(t, counts.getOrDefault(t.getId(), Map.of())));
    }

    @Transactional
    public TitleView createTitle(TitleUpsertRequest req) {
        LibBookTitle t = new LibBookTitle();
        applyTitleFields(t, req);
        t = titleRepository.save(t);
        return toTitleView(t, Map.of());
    }

    @Transactional
    public TitleView updateTitle(Long id, TitleUpsertRequest req) {
        LibBookTitle t = titleRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book title not found"));
        applyTitleFields(t, req);
        t = titleRepository.save(t);
        List<Object[]> rows = copyRepository.countStatusByTitleIds(List.of(t.getId()));
        Map<String, Long> stMap = new HashMap<>();
        for (Object[] row : rows) {
            stMap.put((String) row[1], (Long) row[2]);
        }
        return toTitleView(t, stMap);
    }

    @Transactional
    public List<CopyView> addCopies(CopyCreateRequest req) {
        LibBookTitle title = titleRepository.findById(req.titleId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book title not found"));
        int qty = Math.max(1, Math.min(req.quantity(), 100));
        String yearPrefix = "ACC-" + Year.now().getValue() + "-";
        String circType = "REFERENCE_ONLY".equalsIgnoreCase(req.circulationType()) ? "REFERENCE_ONLY" : "LENDABLE";

        List<CopyView> created = new ArrayList<>();
        for (int i = 0; i < qty; i++) {
            String accessionNo;
            if (i == 0 && qty == 1 && req.startingAccessionNo() != null && !req.startingAccessionNo().isBlank()) {
                accessionNo = req.startingAccessionNo().trim().toUpperCase();
                if (copyRepository.findByAccessionNoIgnoreCase(accessionNo).isPresent()) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Accession number already exists: " + accessionNo);
                }
            } else {
                accessionNo = sequenceService.nextFormatted("LIB_ACC_" + Year.now().getValue(), yearPrefix, 6);
            }
            LibBookCopy copy = new LibBookCopy();
            copy.setTitle(title);
            copy.setAccessionNo(accessionNo);
            copy.setBarcode(accessionNo);
            copy.setRackLocation(trimToNull(req.rackLocation()));
            copy.setVendorName(trimToNull(req.vendorName()));
            copy.setInvoiceNo(trimToNull(req.invoiceNo()));
            copy.setPrice(req.price() != null ? req.price() : BigDecimal.ZERO);
            copy.setCirculationType(circType);
            copy.setConditionStatus("GOOD");
            copy.setStatus("AVAILABLE");
            copy.setNotes(trimToNull(req.notes()));
            created.add(toCopyView(copyRepository.save(copy)));
        }
        return created;
    }

    @Transactional(readOnly = true)
    public List<CopyView> getCopiesForTitle(Long titleId) {
        return copyRepository.findByTitleIdOrderByAccessionNoAsc(titleId)
            .stream().map(this::toCopyView).toList();
    }

    @Transactional(readOnly = true)
    public CopyView lookupCopy(String barcodeOrAccession) {
        String code = barcodeOrAccession == null ? "" : barcodeOrAccession.trim();
        LibBookCopy copy = copyRepository.findByBarcodeIgnoreCase(code)
            .or(() -> copyRepository.findByAccessionNoIgnoreCase(code))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book copy not found: " + code));
        return toCopyView(copy);
    }

    @Transactional(readOnly = true)
    public PageResponse<CopyView> searchCopies(String q, String status, String circulationType, int page, int size) {
        PageRequest pageable = PageRequest.of(
            Math.max(0, page),
            Math.max(1, Math.min(size, 100)),
            Sort.by(Sort.Direction.ASC, "accessionNo")
        );
        String st = trimToNull(status);
        String ct = trimToNull(circulationType);
        Page<LibBookCopy> result = copyRepository.search(
            trimToNull(q),
            st != null ? st.toUpperCase() : null,
            ct != null ? ct.toUpperCase() : null,
            pageable
        );
        return PageResponse.from(result, this::toCopyView);
    }

    @Transactional
    public CopyView updateCopy(Long copyId, CopyUpdateRequest req) {
        LibBookCopy copy = copyRepository.findById(copyId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book copy not found"));
        if (req.rackLocation() != null) copy.setRackLocation(trimToNull(req.rackLocation()));
        if (req.circulationType() != null && !req.circulationType().isBlank()) {
            copy.setCirculationType(req.circulationType().trim().toUpperCase());
        }
        if (req.conditionStatus() != null && !req.conditionStatus().isBlank()) {
            copy.setConditionStatus(req.conditionStatus().trim().toUpperCase());
        }
        if (req.status() != null && !req.status().isBlank()) {
            String nextStatus = req.status().trim().toUpperCase();
            if ("ISSUED".equals(copy.getStatus()) && !"ISSUED".equals(nextStatus)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Return the book before changing status from ISSUED");
            }
            copy.setStatus(nextStatus);
        }
        if (req.notes() != null) copy.setNotes(trimToNull(req.notes()));
        return toCopyView(copyRepository.save(copy));
    }

    @Transactional
    public CsvImportResult importCatalogCsv(String csvText) {
        if (csvText == null || csvText.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CSV content is empty");
        }
        String[] lines = csvText.split("\\r?\\n");
        int total = 0;
        int imported = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        for (int idx = 0; idx < lines.length; idx++) {
            String raw = lines[idx].trim();
            if (raw.isEmpty()) continue;
            if (idx == 0 && raw.toLowerCase().contains("title") && raw.toLowerCase().contains("author")) {
                continue; // header
            }
            total++;
            try {
                // Expected: isbn13,title,authors,publisher,edition,pubYear,department,subject,callNumber,category,rackLocation,copies
                String[] cols = parseCsvLine(raw);
                if (cols.length < 3) {
                    skipped++;
                    errors.add("Row " + (idx + 1) + ": minimum columns are isbn13,title,authors");
                    continue;
                }
                LibBookTitle title = new LibBookTitle();
                title.setIsbn13(trimToNull(col(cols, 0)));
                title.setTitle(col(cols, 1).trim());
                title.setAuthors(col(cols, 2).trim());
                title.setPublisher(trimToNull(col(cols, 3)));
                title.setEdition(trimToNull(col(cols, 4)));
                String yearStr = trimToNull(col(cols, 5));
                if (yearStr != null) title.setPubYear(Integer.parseInt(yearStr));
                title.setDepartment(trimToNull(col(cols, 6)));
                title.setSubject(trimToNull(col(cols, 7)));
                title.setCallNumber(trimToNull(col(cols, 8)));
                String cat = trimToNull(col(cols, 9));
                title.setCategory(cat != null ? cat.toUpperCase() : "TEXTBOOK");
                title = titleRepository.save(title);

                String rack = trimToNull(col(cols, 10));
                String qtyStr = trimToNull(col(cols, 11));
                int qty = qtyStr != null ? Math.max(1, Math.min(Integer.parseInt(qtyStr), 50)) : 1;
                addCopies(new CopyCreateRequest(title.getId(), qty, null, rack, null, null, BigDecimal.ZERO, "LENDABLE", "CSV Import"));
                imported++;
            } catch (Exception ex) {
                skipped++;
                errors.add("Row " + (idx + 1) + ": " + ex.getMessage());
            }
        }
        return new CsvImportResult(total, imported, skipped, 0, errors);
    }

    public TitleView toTitleView(LibBookTitle t, Map<String, Long> statusCounts) {
        long available = statusCounts.getOrDefault("AVAILABLE", 0L);
        long issued = statusCounts.getOrDefault("ISSUED", 0L);
        long reserved = statusCounts.getOrDefault("RESERVED", 0L);
        long total = statusCounts.values().stream().mapToLong(Long::longValue).sum();
        List<LibBookCopy> copies = copyRepository.findByTitleIdOrderByAccessionNoAsc(t.getId());
        long lendableTotal = copies.stream()
            .filter(c -> "LENDABLE".equals(c.getCirculationType()))
            .count();
        long lendableAvailable = copies.stream()
            .filter(c -> "LENDABLE".equals(c.getCirculationType()) && "AVAILABLE".equals(c.getStatus()))
            .count();
        String primaryRack = copies.stream()
            .map(LibBookCopy::getRackLocation)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
        return new TitleView(
            t.getId(), t.getIsbn13(), t.getTitle(), t.getSubtitle(), t.getAuthors(),
            t.getPublisher(), t.getEdition(), t.getPubYear(), t.getLanguage(), t.getPages(),
            t.getDepartment(), t.getSubject(), t.getCallNumber(), t.getCategory(),
            total, available, lendableTotal, lendableAvailable, issued, reserved, primaryRack
        );
    }

    public CopyView toCopyView(LibBookCopy c) {
        return new CopyView(
            c.getId(),
            c.getTitle().getId(),
            c.getTitle().getTitle(),
            c.getTitle().getAuthors(),
            c.getTitle().getCallNumber(),
            c.getAccessionNo(),
            c.getBarcode(),
            c.getRackLocation(),
            c.getVendorName(),
            c.getInvoiceNo(),
            c.getPrice(),
            c.getCirculationType(),
            c.getConditionStatus(),
            c.getStatus(),
            c.getNotes()
        );
    }

    private void applyTitleFields(LibBookTitle t, TitleUpsertRequest req) {
        t.setIsbn13(trimToNull(req.isbn13()));
        t.setTitle(req.title().trim());
        t.setSubtitle(trimToNull(req.subtitle()));
        t.setAuthors(req.authors().trim());
        t.setPublisher(trimToNull(req.publisher()));
        t.setEdition(trimToNull(req.edition()));
        t.setPubYear(req.pubYear());
        t.setLanguage(req.language() != null && !req.language().isBlank() ? req.language().trim() : "English");
        t.setPages(req.pages());
        t.setDepartment(trimToNull(req.department()));
        t.setSubject(trimToNull(req.subject()));
        t.setCallNumber(trimToNull(req.callNumber()));
        t.setCategory(req.category() != null && !req.category().isBlank() ? req.category().trim().toUpperCase() : "TEXTBOOK");
    }

    public static String[] parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
            } else if (ch == ',' && !inQuotes) {
                fields.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(ch);
            }
        }
        fields.add(sb.toString());
        return fields.toArray(String[]::new);
    }

    private static String col(String[] cols, int i) {
        return i < cols.length ? cols[i] : "";
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
