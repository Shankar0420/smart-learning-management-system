package com.lms.service;

import com.lms.exception.BadRequestException;
import com.lms.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private final Path baseStorageLocation;

    private static final Set<String> ALLOWED_MATERIAL_EXTENSIONS = new HashSet<>(
            Arrays.asList("pdf", "ppt", "pptx", "doc", "docx", "txt", "jpg", "jpeg", "png", "zip", "mp4")
    );

    private static final Set<String> ALLOWED_ASSIGNMENT_EXTENSIONS = new HashSet<>(
            Arrays.asList("pdf", "doc", "docx", "ppt", "pptx", "txt", "zip", "png", "jpg", "jpeg")
    );

    private static final Set<String> ALLOWED_FACULTY_DOC_EXTENSIONS = new HashSet<>(
            Arrays.asList("pdf", "doc", "docx", "jpg", "jpeg", "png")
    );

    private static final Map<String, Set<String>> EXTENSION_ALLOWED_MIME_TYPES = Map.ofEntries(
            Map.entry("pdf", Set.of("application/pdf", "application/x-pdf", "application/octet-stream")),
            Map.entry("txt", Set.of("text/plain", "application/octet-stream")),
            Map.entry("png", Set.of("image/png", "application/octet-stream")),
            Map.entry("jpg", Set.of("image/jpeg", "image/jpg", "image/pjpeg", "application/octet-stream")),
            Map.entry("jpeg", Set.of("image/jpeg", "image/jpg", "image/pjpeg", "application/octet-stream")),
            Map.entry("doc", Set.of("application/msword", "application/octet-stream")),
            Map.entry("docx", Set.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/zip", "application/octet-stream")),
            Map.entry("ppt", Set.of("application/vnd.ms-powerpoint", "application/octet-stream")),
            Map.entry("pptx", Set.of("application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/zip", "application/octet-stream")),
            Map.entry("zip", Set.of("application/zip", "application/x-zip-compressed", "multipart/x-zip", "application/octet-stream")),
            Map.entry("mp4", Set.of("video/mp4", "application/octet-stream"))
    );

    private static final Map<String, String> CANONICAL_MIME_TYPES = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("txt", "text/plain"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("zip", "application/zip"),
            Map.entry("mp4", "video/mp4")
    );

    private static final Set<String> DANGEROUS_MIME_TYPES = Set.of(
            "text/html",
            "application/xhtml+xml",
            "application/javascript",
            "text/javascript",
            "image/svg+xml",
            "application/x-sh",
            "application/x-shellscript",
            "application/x-msdownload",
            "application/x-dosexec",
            "application/x-executable",
            "text/x-php",
            "application/x-httpd-php"
    );

    private static final long MAX_FILE_SIZE = 50 * 1024 * 1024; // 50MB

    public FileStorageService(@Value("${file.upload-dir:./uploads}") String uploadDir) {
        this.baseStorageLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.baseStorageLocation);
            Files.createDirectories(this.baseStorageLocation.resolve("materials"));
            Files.createDirectories(this.baseStorageLocation.resolve("assignments"));
            Files.createDirectories(this.baseStorageLocation.resolve("submissions"));
            Files.createDirectories(this.baseStorageLocation.resolve("faculty-docs"));
        } catch (Exception ex) {
            throw new RuntimeException("Could not create upload storage directories", ex);
        }
    }

    public String storeMaterialFile(MultipartFile file) {
        return storeFile(file, "materials", ALLOWED_MATERIAL_EXTENSIONS);
    }

    public String storeAssignmentAttachment(MultipartFile file) {
        return storeFile(file, "assignments", ALLOWED_ASSIGNMENT_EXTENSIONS);
    }

    public String storeSubmissionFile(MultipartFile file) {
        return storeFile(file, "submissions", ALLOWED_ASSIGNMENT_EXTENSIONS);
    }

    public String storeFacultyDocument(MultipartFile file) {
        return storeFile(file, "faculty-docs", ALLOWED_FACULTY_DOC_EXTENSIONS);
    }

    private String storeFile(MultipartFile file, String subDirectory, Set<String> allowedExtensions) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded file cannot be empty");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BadRequestException("File size exceeds maximum allowed limit of 50MB");
        }

        String rawOriginal = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document";
        if (rawOriginal.indexOf('\0') >= 0) {
            throw new BadRequestException("Invalid filename containing null bytes");
        }
        String originalFilename = StringUtils.cleanPath(rawOriginal);

        if (originalFilename.contains("..") || originalFilename.contains("/")) {
            throw new BadRequestException("Invalid filename with path traversal sequence: " + originalFilename);
        }

        String extension = getFileExtension(originalFilename).toLowerCase(Locale.ROOT);
        if (!allowedExtensions.contains(extension)) {
            throw new BadRequestException("File type '." + extension + "' is not supported. Allowed extensions: " + String.join(", ", allowedExtensions));
        }

        validateMimeAndContentSafety(file, extension);

        String uniqueFileName = UUID.randomUUID().toString() + "_" + System.currentTimeMillis() + "." + extension;

        try {
            Path subRoot = this.baseStorageLocation.resolve(subDirectory).toAbsolutePath().normalize();
            Path targetLocation = subRoot.resolve(uniqueFileName).normalize();
            if (!targetLocation.startsWith(subRoot)) {
                throw new BadRequestException("Invalid storage path");
            }
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetLocation, StandardCopyOption.REPLACE_EXISTING);
            }
            return uniqueFileName;
        } catch (IOException ex) {
            throw new RuntimeException("Could not store file " + sanitizeDownloadFilename(originalFilename) + ". Please try again!", ex);
        }
    }

    public Resource loadFileAsResource(String subDirectory, String fileName) {
        try {
            Path subRoot = this.baseStorageLocation.resolve(subDirectory).toAbsolutePath().normalize();
            Path filePath = subRoot.resolve(fileName).normalize();
            if (!filePath.startsWith(subRoot)) {
                throw new BadRequestException("Invalid file path requested");
            }
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                throw new ResourceNotFoundException("File not found or not readable");
            }
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("File path is invalid");
        }
    }

    public void deleteFile(String subDirectory, String fileName) {
        if (fileName == null || fileName.isBlank()) return;
        try {
            Path subRoot = this.baseStorageLocation.resolve(subDirectory).toAbsolutePath().normalize();
            Path filePath = subRoot.resolve(fileName).normalize();
            if (filePath.startsWith(subRoot)) {
                Files.deleteIfExists(filePath);
            }
        } catch (IOException ignored) {
            // Best effort deletion
        }
    }

    public Path getFullPath(String subDirectory, String fileName) {
        Path subRoot = this.baseStorageLocation.resolve(subDirectory).toAbsolutePath().normalize();
        Path resolved = subRoot.resolve(fileName).normalize();
        if (!resolved.startsWith(subRoot)) {
            throw new BadRequestException("Invalid file path");
        }
        return resolved;
    }

    public String sanitizeDownloadFilename(String rawFilename) {
        if (rawFilename == null || rawFilename.isBlank()) {
            return "download";
        }
        String baseName = Paths.get(rawFilename.replace("\\", "/")).getFileName().toString();
        String cleaned = baseName.replaceAll("[\\r\\n\"\\\\/;:\\x00-\\x1F]", "_").trim();
        return cleaned.isEmpty() ? "download" : cleaned;
    }

    public String resolveSafeMediaType(String storedContentType, String originalFilename, String fallbackMediaType) {
        String ext = getFileExtension(originalFilename).toLowerCase(Locale.ROOT);
        String canonical = CANONICAL_MIME_TYPES.get(ext);
        if (storedContentType != null && !storedContentType.isBlank()) {
            String normalized = normalizeMimeType(storedContentType);
            if (!DANGEROUS_MIME_TYPES.contains(normalized) && !"application/octet-stream".equals(normalized)) {
                Set<String> allowed = EXTENSION_ALLOWED_MIME_TYPES.get(ext);
                if (allowed != null && allowed.contains(normalized)) {
                    return normalized;
                }
            }
        }
        return canonical != null ? canonical : fallbackMediaType;
    }

    private void validateMimeAndContentSafety(MultipartFile file, String extension) {
        String rawMime = file.getContentType();
        if (rawMime != null && !rawMime.isBlank()) {
            String normalizedMime = normalizeMimeType(rawMime);
            if (DANGEROUS_MIME_TYPES.contains(normalizedMime)) {
                throw new BadRequestException("MIME type '" + normalizedMime + "' is blocked for security reasons");
            }
            Set<String> allowedMimes = EXTENSION_ALLOWED_MIME_TYPES.get(extension);
            if (allowedMimes != null && !allowedMimes.contains(normalizedMime)) {
                throw new BadRequestException("MIME type '" + normalizedMime + "' does not match uploaded extension '." + extension + "'");
            }
        }

        try (InputStream is = file.getInputStream()) {
            byte[] header = is.readNBytes(4096);
            if (header.length >= 2 && header[0] == 'M' && header[1] == 'Z') {
                throw new BadRequestException("Executable PE/DOS payloads are not permitted");
            }
            if (header.length >= 4 && header[0] == 0x7F && header[1] == 'E' && header[2] == 'L' && header[3] == 'F') {
                throw new BadRequestException("Executable ELF binaries are not permitted");
            }
            if (header.length >= 4 && (
                    (header[0] == (byte) 0xFE && header[1] == (byte) 0xED && header[2] == (byte) 0xFA && (header[3] == (byte) 0xCE || header[3] == (byte) 0xCF))
                    || (header[0] == (byte) 0xCF && header[1] == (byte) 0xFA && header[2] == (byte) 0xED && header[3] == (byte) 0xFE))) {
                throw new BadRequestException("Executable Mach-O binaries are not permitted");
            }
            String sampleLower = new String(header, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (sampleLower.contains("<script") || sampleLower.contains("<!doctype html")
                    || sampleLower.contains("<html") || sampleLower.contains("<?php")
                    || sampleLower.contains("<svg")) {
                throw new BadRequestException("Active HTML/script/SVG payloads are not permitted");
            }
        } catch (IOException ex) {
            throw new BadRequestException("Unable to inspect uploaded file content");
        }
    }

    private String normalizeMimeType(String rawMime) {
        String lower = rawMime.toLowerCase(Locale.ROOT).trim();
        int semi = lower.indexOf(';');
        return (semi >= 0 ? lower.substring(0, semi).trim() : lower);
    }

    public String getFileExtension(String filename) {
        if (filename == null) return "";
        int lastDot = filename.lastIndexOf('.');
        return (lastDot == -1) ? "" : filename.substring(lastDot + 1);
    }
}
