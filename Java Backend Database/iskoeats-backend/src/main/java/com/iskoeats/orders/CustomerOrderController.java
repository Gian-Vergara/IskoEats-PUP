package com.iskoeats.orders;

import com.iskoeats.auth.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api")
public class CustomerOrderController {
    private final CustomerOrderService orders;

    public CustomerOrderController(CustomerOrderService orders) {
        this.orders = orders;
    }

    @PostMapping(value = "/customer/orders", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public List<CustomerOrderResponse> createOrders(
        @AuthenticationPrincipal AccountPrincipal principal,
        @Valid @RequestPart("request") CustomerOrderBatchRequest request,
        @RequestPart("proofs") List<MultipartFile> proofs
    ) {
        return orders.create(principal.account(), request, proofs);
    }

    @GetMapping("/customer/orders")
    public List<CustomerOrderResponse> customerOrders(
        @AuthenticationPrincipal AccountPrincipal principal
    ) {
        return orders.listForCustomer(principal.account());
    }

    @PutMapping("/customer/orders/{id}/received")
    public CustomerOrderResponse markReceived(
        @AuthenticationPrincipal AccountPrincipal principal,
        @PathVariable Long id
    ) {
        return orders.markCustomerOrderReceived(principal.account(), id);
    }

    @GetMapping("/vendor/orders")
    public List<CustomerOrderResponse> vendorOrders(
        @AuthenticationPrincipal AccountPrincipal principal
    ) {
        return orders.listForVendor(principal.account());
    }

    @DeleteMapping("/vendor/orders")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteVendorOrders(@AuthenticationPrincipal AccountPrincipal principal) {
        orders.deleteAllForVendor(principal.account());
    }

    @PutMapping("/vendor/orders/{id}/status")
    public CustomerOrderResponse advanceStatus(
        @AuthenticationPrincipal AccountPrincipal principal,
        @PathVariable Long id
    ) {
        return orders.advanceVendorOrder(principal.account(), id);
    }

    @PutMapping("/vendor/orders/{id}/cancel")
    public CustomerOrderResponse cancelOrder(
        @AuthenticationPrincipal AccountPrincipal principal,
        @PathVariable Long id
    ) {
        return orders.cancelVendorOrder(principal.account(), id);
    }

    @GetMapping("/vendor/orders/{id}/proof/view")
    public ResponseEntity<ByteArrayResource> viewProof(
        @AuthenticationPrincipal AccountPrincipal principal,
        @PathVariable Long id
    ) {
        return proofResponse(principal, id, false);
    }

    @GetMapping("/vendor/orders/{id}/proof/download")
    public ResponseEntity<ByteArrayResource> downloadProof(
        @AuthenticationPrincipal AccountPrincipal principal,
        @PathVariable Long id
    ) {
        return proofResponse(principal, id, true);
    }

    private ResponseEntity<ByteArrayResource> proofResponse(
        AccountPrincipal principal,
        Long id,
        boolean attachment
    ) {
        OrderProofContent proof = orders.proofForVendor(principal.account(), id);
        ContentDisposition disposition = (attachment
            ? ContentDisposition.attachment()
            : ContentDisposition.inline())
            .filename(proof.fileName(), StandardCharsets.UTF_8)
            .build();
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(proof.contentType()))
            .contentLength(proof.content().length)
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .body(new ByteArrayResource(proof.content()));
    }
}
