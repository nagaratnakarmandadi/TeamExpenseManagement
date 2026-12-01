package com.vcube.teamexpensemanager.serviceImpl;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;

import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.service.ReceiptStorageProvider;

@Service
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalReceiptStorageProvider implements ReceiptStorageProvider {

    private final Path uploadRoot;

    public LocalReceiptStorageProvider(@Value("${app.upload.dir:uploads/receipts}") String uploadDir) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.uploadRoot);
        } catch (IOException ex) {
            throw new RuntimeException("Could not initialize receipt upload directory", ex);
        }
    }

    @Override
    public String getProviderName() {
        return "local";
    }

    @Override
    public void store(String objectKey, InputStream data, long contentLength, String contentType) {
        Path targetLocation = resolveSafePath(objectKey);
        try {
            if (targetLocation.getParent() != null) {
                Files.createDirectories(targetLocation.getParent());
            }
            Files.copy(data, targetLocation, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to store receipt file " + objectKey, ex);
        }
    }

    @Override
    public Resource load(String objectKey, String displayFileName) {
        try {
            Path filePath = resolveSafePath(objectKey);
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
            throw new ResourceNotFoundException("Receipt file not found on storage: " + displayFileName);
        } catch (IOException ex) {
            throw new ResourceNotFoundException("Receipt file could not be read: " + displayFileName);
        }
    }

    @Override
    public void delete(String objectKey) {
        try {
            Path filePath = resolveSafePath(objectKey);
            Files.deleteIfExists(filePath);
        } catch (IOException ex) {
            // Keep metadata deletion resilient even if file is already absent
        }
    }

    private Path resolveSafePath(String objectKey) {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("..")) {
            throw new BadRequestException("Invalid target storage path");
        }
        Path resolved = this.uploadRoot.resolve(objectKey).normalize();
        if (!resolved.startsWith(this.uploadRoot)) {
            throw new BadRequestException("Invalid target storage path");
        }
        return resolved;
    }
}
