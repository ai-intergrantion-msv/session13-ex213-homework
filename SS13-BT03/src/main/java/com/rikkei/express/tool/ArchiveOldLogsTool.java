package com.rikkei.express.tool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * SS13-BT03 - Custom Tool nội bộ: nén các file .log thành 1 file .zip
 * tại C:/data/logistics/archives/ rồi xóa file log gốc.
 *
 * Được đăng ký dưới dạng @Bean Function<ArchiveRequest, ArchiveResponse>
 * để Spring AI bọc thành FunctionCallback cho ChatClient.
 */
@Configuration
public class ArchiveOldLogsTool {

    private static final Logger log = LoggerFactory.getLogger(ArchiveOldLogsTool.class.getName());

    private static final String ARCHIVES_DIR = "C:/data/logistics/archives/";

    @Bean
    public Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool() {
        return this::archive;
    }

    /**
     * Thực hiện nén toàn bộ file .log trong thư mục logDirectoryPath.
     *
     * @param request logDirectoryPath + archiveZipName
     * @return ArchiveResponse với đường dẫn zip, số file, dung lượng giải phóng, trạng thái.
     */
    public ArchiveResponse archive(ArchiveRequest request) {
        log.info("archiveOldLogsTool invoked: dir={}, zipName={}",
                request.logDirectoryPath(), request.archiveZipName());

        Path logDir = Paths.get(request.logDirectoryPath());
        Path archivesDir = Paths.get(ARCHIVES_DIR).toAbsolutePath().normalize();

        try {
            if (!Files.isDirectory(logDir)) {
                log.error("Log directory does not exist: {}", logDir);
                return ArchiveResponse.failure(request.archiveZipName(), "log dir not found: " + logDir);
            }

            List<Path> logFiles = listLogFiles(logDir);
            if (logFiles.isEmpty()) {
                log.warn("No .log files found in {}", logDir);
                return ArchiveResponse.failure(request.archiveZipName(), "no .log files found");
            }

            Files.createDirectories(archivesDir);

            Path zipPath = archivesDir.resolve(request.archiveZipName());
            long freedBytes = createZip(logDir, logFiles, zipPath);

            // Xóa các file log gốc sau khi nén thành công
            deleteSourceLogs(logFiles);

            log.info("Archive complete: {} files -> {} ({} bytes freed)",
                    logFiles.size(), zipPath, freedBytes);
            return ArchiveResponse.success(zipPath.toString(), logFiles.size(), freedBytes);

        } catch (IOException e) {
            log.error("IO error while archiving logs", e);
            return ArchiveResponse.failure(request.archiveZipName(), e.getMessage());
        } catch (SecurityException se) {
            log.error("Security violation while archiving logs: {}", se.getMessage());
            return ArchiveResponse.failure(request.archiveZipName(), se.getMessage());
        }
    }

    private List<Path> listLogFiles(Path logDir) throws IOException {
        List<Path> files = new ArrayList<>();
        try (var stream = Files.list(logDir)) {
            stream.filter(p -> p.toString().toLowerCase().endsWith(".log"))
                  .filter(Files::isRegularFile)
                  .sorted()
                  .forEach(files::add);
        }
        return files;
    }

    private long createZip(Path logDir, List<Path> logFiles, Path zipPath) throws IOException {
        long totalSize = 0;
        for (Path f : logFiles) {
            totalSize += Files.size(f);
        }

        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            byte[] buffer = new byte[8192];
            for (Path file : logFiles) {
                // Lưu tên tương đối so với thư mục gốc vào zip entry
                String entryName = logDir.relativize(file).toString().replace("\\", "/");
                zos.putNextEntry(new ZipEntry(entryName));
                try (InputStream in = Files.newInputStream(file)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        zos.write(buffer, 0, read);
                    }
                }
                zos.closeEntry();
            }
        }
        return totalSize;
    }

    private void deleteSourceLogs(List<Path> logFiles) throws IOException {
        for (Path f : logFiles) {
            Files.deleteIfExists(f);
            log.debug("Deleted source log: {}", f);
        }
    }
}