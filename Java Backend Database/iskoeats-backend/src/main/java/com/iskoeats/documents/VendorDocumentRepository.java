package com.iskoeats.documents;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VendorDocumentRepository extends JpaRepository<VendorDocument, Long> {
    List<VendorDocument> findAllByVendor_IdOrderByDocumentTypeAsc(Long vendorId);

    Optional<VendorDocument> findByVendor_IdAndDocumentType(
        Long vendorId,
        VendorDocumentType documentType
    );
}
