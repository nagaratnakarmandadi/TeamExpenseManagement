package com.vcube.teamexpensemanager.service;

import java.io.InputStream;

import org.springframework.core.io.Resource;

/**
 * Abstraction for storing, loading, and deleting expense receipt objects
 * across local filesystem or S3-compatible object storage backends.
 */
public interface ReceiptStorageProvider {

    String getProviderName();

    void store(String objectKey, InputStream data, long contentLength, String contentType);

    Resource load(String objectKey, String displayFileName);

    void delete(String objectKey);
}
