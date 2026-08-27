package com.rikkei.express.tool;

/** Kết quả nén log của Custom Tool archiveOldLogsTool. */
public record ArchiveResponse(
        String archiveFilePath,
        int filesArchivedCount,
        long freedSpaceBytes,
        String status
) {
    public static ArchiveResponse success(String archiveFilePath, int count, long freedSpace) {
        return new ArchiveResponse(archiveFilePath, count, freedSpace, "SUCCESS");
    }

    public static ArchiveResponse failure(String archiveFilePath, String reason) {
        return new ArchiveResponse(archiveFilePath, 0, 0L, "FAILED: " + reason);
    }
}