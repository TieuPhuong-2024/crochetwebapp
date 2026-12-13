package org.crochet.media.dto;

import java.time.Instant;

public record PresignedUploadResponse(String objectKey, String publicUrl, String signedUrl, Instant expiresAt) {
}
