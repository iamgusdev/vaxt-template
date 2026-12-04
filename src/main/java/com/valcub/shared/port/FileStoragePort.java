package com.valcub.shared.port;

/**
 * Example project-level port for capabilities not covered by the {@code vaxt} foundation library
 * (e.g., object storage, SMS, payment gateways). Implementations belong in {@code integrations/}.
 */
public interface FileStoragePort {

    String upload(String bucket, String objectKey, byte[] content, String contentType);
}
