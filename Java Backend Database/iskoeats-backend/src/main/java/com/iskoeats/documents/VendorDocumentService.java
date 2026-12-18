package com.iskoeats.documents;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
public class VendorDocumentService {
    private static final long MAX_DOCUMENT_BYTES = 2_621_440L;

    private final VendorDocumentRepository documents;
    private final AccountRepository accounts;

    public VendorDocumentService(VendorDocumentRepository documents, AccountRepository accounts) {
        this.documents = documents;
        this.accounts = accounts;
    }

    @Transactional(readOnly = true)
    public List<VendorDocumentResponse> listForVendor(Account principalAccount) {
        Account vendor = requireVendor(principalAccount);
        return documents.findAllByVendor_IdOrderByDocumentTypeAsc(vendor.getId())
            .stream()
            .map(VendorDocumentResponse::from)
            .toList();
    }

    @Transactional
    public VendorDocumentResponse upload(
        Account principalAccount,
        VendorDocumentType documentType,
        MultipartFile file
    ) {
        Account vendor = requireVendorForUpdate(principalAccount);
        ImageUploadValidator.ValidatedImage image = ImageUploadValidator.validate(
            file,
            MAX_DOCUMENT_BYTES,
            "document"
        );
        VendorDocument document = documents
            .findByVendor_IdAndDocumentType(vendor.getId(), documentType)
            .orElseGet(() -> new VendorDocument(
                vendor,
                documentType,
                image.fileName(),
                image.contentType(),
                image.content()
            ));
        document.update(image.fileName(), image.contentType(), image.content());
        return VendorDocumentResponse.from(documents.save(document));
    }

    @Transactional(readOnly = true)
    public List<VendorDocumentResponse> listForVendor(Long vendorId) {
        Account vendor = findVendor(vendorId);
        return documents.findAllByVendor_IdOrderByDocumentTypeAsc(vendor.getId())
            .stream()
            .map(VendorDocumentResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public VendorDocumentContent contentForVendor(Long vendorId, VendorDocumentType documentType) {
        Account vendor = findVendor(vendorId);
        VendorDocument document = documents
            .findByVendor_IdAndDocumentType(vendor.getId(), documentType)
            .orElseThrow(() -> new EntityNotFoundException("The vendor has not uploaded that document."));
        return new VendorDocumentContent(
            document.getFileName(),
            document.getContentType(),
            document.getContent()
        );
    }

    private Account requireVendor(Account principalAccount) {
        Account vendor = accounts.findById(principalAccount.getId())
            .orElseThrow(() -> new EntityNotFoundException("Vendor account was not found."));
        return validateVendor(vendor);
    }

    private Account requireVendorForUpdate(Account principalAccount) {
        Account vendor = accounts.findByIdForUpdate(principalAccount.getId())
            .orElseThrow(() -> new EntityNotFoundException("Vendor account was not found."));
        return validateVendor(vendor);
    }

    private Account validateVendor(Account vendor) {
        if (vendor.getRole() != AccountRole.VENDOR) {
            throw new AccessDeniedException("Only vendor accounts can manage vendor documents.");
        }
        if (vendor.getDeletionScheduledAt() != null) {
            throw new AccessDeniedException("This account is deactivated.");
        }
        return vendor;
    }

    private Account findVendor(Long vendorId) {
        Account vendor = accounts.findById(vendorId)
            .orElseThrow(() -> new EntityNotFoundException("Vendor account was not found."));
        if (vendor.getRole() != AccountRole.VENDOR) {
            throw new EntityNotFoundException("Vendor account was not found.");
        }
        return vendor;
    }

}
