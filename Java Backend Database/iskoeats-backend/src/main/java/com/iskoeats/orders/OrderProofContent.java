package com.iskoeats.orders;

public record OrderProofContent(String fileName, String contentType, byte[] content) {
}
