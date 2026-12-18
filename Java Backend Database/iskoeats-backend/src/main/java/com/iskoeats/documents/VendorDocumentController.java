package com.iskoeats.documents;

import com.iskoeats.auth.AccountPrincipal;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api")
public class VendorDocumentController {
    private final VendorDocumentService documents;

    public VendorDocumentController(VendorDocumentService documents) {
        this.documents = documents;
    }

    @GetMapping("/vendor/documents")
    public List<VendorDocumentResponse> vendorDocuments(
        @AuthenticationPrincipal AccountPrincipal principal
    ) {
        return documents.listForVendor(principal.account());
    }

    @PutMapping(
        value = "/vendor/documents/{type}",
        consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public VendorDocumentResponse uploadVendorDocument(
        @AuthenticationPrincipal AccountPrincipal principal,
        @PathVariable String type,
        @RequestPart("file") MultipartFile file
    ) {
        return documents.upload(
            principal.account(),
            VendorDocumentType.fromPathValue(type),
            file
        );
    }

    @GetMapping("/admin/vendors/{vendorId}/documents")
    public List<VendorDocumentResponse> adminVendorDocuments(@PathVariable Long vendorId) {
        return documents.listForVendor(vendorId);
    }

    @GetMapping("/admin/vendors/{vendorId}/documents/{type}/view")
    public ResponseEntity<byte[]> viewVendorDocument(
        @PathVariable Long vendorId,
        @PathVariable String type
    ) {
        return documentResponse(vendorId, type, false);
    }

    @GetMapping("/admin/vendors/{vendorId}/documents/{type}/download")
    public ResponseEntity<byte[]> downloadVendorDocument(
        @PathVariable Long vendorId,
        @PathVariable String type
    ) {
        return documentResponse(vendorId, type, true);
    }

    private ResponseEntity<byte[]> documentResponse(Long vendorId, String type, boolean download) {
        VendorDocumentContent document = documents.contentForVendor(
            vendorId,
            VendorDocumentType.fromPathValue(type)
        );
        ContentDisposition disposition = download
            ? ContentDisposition.attachment().filename(document.fileName(), StandardCharsets.UTF_8).build()
            : ContentDisposition.inline().filename(document.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(document.contentType()))
            .contentLength(document.content().length)
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .header("X-Content-Type-Options", "nosniff")
            .cacheControl(CacheControl.noStore())
            .body(document.content());
    }
}
