package com.iskoeats.documents;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

public final class ImageUploadValidator {
    private ImageUploadValidator() {
    }

    public static ValidatedImage validate(MultipartFile file, long maxBytes, String label) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Choose " + label + " to upload.");
        }
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException(label + " must be no larger than 2.5 MB.");
        }
        String fileName = safeFileName(file.getOriginalFilename(), label);
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("The uploaded " + label + " could not be read.", exception);
        }
        String contentType = detectImageType(content);
        validateExtension(fileName, contentType);
        return new ValidatedImage(fileName, contentType, content);
    }

    private static String safeFileName(String originalFileName, String label) {
        if (originalFileName == null || originalFileName.isBlank()) {
            throw new IllegalArgumentException("The uploaded " + label + " must have a file name.");
        }
        String normalized = originalFileName.replace('\\', '/');
        String fileName = normalized.substring(normalized.lastIndexOf('/') + 1).trim();
        if (
            fileName.isBlank() ||
            fileName.length() > 255 ||
            fileName.chars().anyMatch(Character::isISOControl)
        ) {
            throw new IllegalArgumentException("The uploaded file name is invalid.");
        }
        return fileName;
    }

    private static String detectImageType(byte[] content) {
        if (
            content.length >= 3 &&
            (content[0] & 0xFF) == 0xFF &&
            (content[1] & 0xFF) == 0xD8 &&
            (content[2] & 0xFF) == 0xFF
        ) {
            return "image/jpeg";
        }
        if (
            content.length >= 8 &&
            (content[0] & 0xFF) == 0x89 &&
            content[1] == 0x50 &&
            content[2] == 0x4E &&
            content[3] == 0x47 &&
            content[4] == 0x0D &&
            content[5] == 0x0A &&
            content[6] == 0x1A &&
            content[7] == 0x0A
        ) {
            return "image/png";
        }
        if (
            content.length >= 12 &&
            content[0] == 0x52 &&
            content[1] == 0x49 &&
            content[2] == 0x46 &&
            content[3] == 0x46 &&
            content[8] == 0x57 &&
            content[9] == 0x45 &&
            content[10] == 0x42 &&
            content[11] == 0x50
        ) {
            return "image/webp";
        }
        throw new IllegalArgumentException("Use a valid JPG, PNG or WEBP image.");
    }

    private static void validateExtension(String fileName, String contentType) {
        int extensionSeparator = fileName.lastIndexOf('.');
        String extension = extensionSeparator < 0
            ? ""
            : fileName.substring(extensionSeparator + 1).toLowerCase(Locale.ROOT);
        boolean valid = switch (contentType) {
            case "image/jpeg" -> List.of("jpg", "jpeg").contains(extension);
            case "image/png" -> "png".equals(extension);
            case "image/webp" -> "webp".equals(extension);
            default -> false;
        };
        if (!valid) {
            throw new IllegalArgumentException("The file extension does not match its image type.");
        }
    }

    public record ValidatedImage(String fileName, String contentType, byte[] content) {
    }
}
