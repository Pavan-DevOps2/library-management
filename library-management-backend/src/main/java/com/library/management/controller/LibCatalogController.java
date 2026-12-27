package com.library.management.controller;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.service.LibCatalogService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class LibCatalogController {
    private final LibCatalogService catalogService;

    public LibCatalogController(LibCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/api/library/opac/titles")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_STUDENT_SELF')")
    public PageResponse<TitleView> opacSearch(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String department,
        @RequestParam(required = false) String category,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return catalogService.searchTitles(q, department, category, page, size);
    }

    @GetMapping("/api/library/opac/titles/{titleId}/copies")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_STUDENT_SELF')")
    public List<CopyView> opacCopies(@PathVariable Long titleId) {
        return catalogService.getCopiesForTitle(titleId);
    }

    @GetMapping("/api/library/catalog/titles")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_STUDENT_SELF')")
    public PageResponse<TitleView> searchTitles(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String department,
        @RequestParam(required = false) String category,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return catalogService.searchTitles(q, department, category, page, size);
    }

    @PostMapping("/api/library/catalog/titles")
    @PreAuthorize("hasAuthority('LIBRARY_CATALOG_MANAGE')")
    public TitleView createTitle(@Valid @RequestBody TitleUpsertRequest request) {
        return catalogService.createTitle(request);
    }

    @PutMapping("/api/library/catalog/titles/{id}")
    @PreAuthorize("hasAuthority('LIBRARY_CATALOG_MANAGE')")
    public TitleView updateTitle(@PathVariable Long id, @Valid @RequestBody TitleUpsertRequest request) {
        return catalogService.updateTitle(id, request);
    }

    @PostMapping("/api/library/catalog/copies")
    @PreAuthorize("hasAuthority('LIBRARY_CATALOG_MANAGE')")
    public List<CopyView> addCopies(@Valid @RequestBody CopyCreateRequest request) {
        return catalogService.addCopies(request);
    }

    @GetMapping("/api/library/catalog/copies/lookup")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION')")
    public CopyView lookupCopy(@RequestParam String code) {
        return catalogService.lookupCopy(code);
    }

    @GetMapping("/api/library/catalog/copies/search")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION', 'LIBRARY_CATALOG_MANAGE')")
    public PageResponse<CopyView> searchCopies(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String circulationType,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "15") int size
    ) {
        return catalogService.searchCopies(q, status, circulationType, page, size);
    }

    @PutMapping("/api/library/catalog/copies/{copyId}")
    @PreAuthorize("hasAuthority('LIBRARY_CATALOG_MANAGE')")
    public CopyView updateCopy(@PathVariable Long copyId, @RequestBody CopyUpdateRequest request) {
        return catalogService.updateCopy(copyId, request);
    }

    @PostMapping("/api/library/catalog/import-csv")
    @PreAuthorize("hasAuthority('LIBRARY_CATALOG_MANAGE')")
    public CsvImportResult importCsv(@RequestBody Map<String, String> payload) {
        return catalogService.importCatalogCsv(payload.get("csv"));
    }
}
