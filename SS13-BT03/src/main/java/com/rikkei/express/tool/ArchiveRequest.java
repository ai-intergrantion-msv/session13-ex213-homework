package com.rikkei.express.tool;

/** Yêu cầu nén log cũ của Custom Tool archiveOldLogsTool. */
public record ArchiveRequest(
        String logDirectoryPath,
        String archiveZipName
) {
    public ArchiveRequest {
        // Ràng buộc dữ liệu đầu vào (do Agent cung cấp)
        if (logDirectoryPath == null || logDirectoryPath.isBlank()) {
            throw new IllegalArgumentException("logDirectoryPath must not be blank");
        }
        if (archiveZipName == null || archiveZipName.isBlank()) {
            throw new IllegalArgumentException("archiveZipName must not be blank");
        }
    }
}