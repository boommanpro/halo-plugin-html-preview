package run.halo.htmlpreview.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ServerWebInputException;

/**
 * ZipExtractor unit tests (F-013): bounded streaming copy closes the zip-bomb window.
 * Entries whose declared size is -1 (deflate local header) must still be aborted
 * while streaming, with no partial file left on disk.
 */
public class ZipExtractorTest {

    private final ZipExtractor extractor = new ZipExtractor();

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Test 1: declared size -1 but streams over per-entry limit -> abort, no partial file")
    void undeclaredOversizedEntryAborts() throws Exception {
        // DEFLATE 模式下 ZipOutputStream 本地头不带大小,读取时 getSize() == -1。
        byte[] payload = new byte[(int) ZipExtractor.MAX_ENTRY_SIZE + 1]; // 全 0,压缩后很小
        Path zipPath = tempDir.resolve("big.zip");
        try (var zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            zos.putNextEntry(new ZipEntry("huge.bin"));
            zos.write(payload);
            zos.closeEntry();
        }

        Path target = tempDir.resolve("target");
        try (var in = Files.newInputStream(zipPath)) {
            try {
                extractor.extract(in, target);
                assert false : "oversized undeclared entry should abort extraction";
            } catch (ServerWebInputException e) {
                assert e.getMessage().contains("zip entry too large")
                    : "unexpected error: " + e.getMessage();
            }
        }
        assert !Files.exists(target.resolve("huge.bin"))
            : "partially written entry file must be deleted";
        System.out.println("  PASS: oversized undeclared entry aborted, no partial file");
    }

    @Test
    @DisplayName("Test 2: entries under per-entry limit but total over 200MB -> abort")
    void totalSizeLimitAborts() throws Exception {
        // 每个 entry 恰好等于单 entry 上限,5 个 entry 会让总量突破 200MB。
        byte[] payload = new byte[(int) ZipExtractor.MAX_ENTRY_SIZE];
        Path zipPath = tempDir.resolve("total.zip");
        try (var zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            for (int i = 1; i <= 5; i++) {
                zos.putNextEntry(new ZipEntry("f" + i + ".bin"));
                zos.write(payload);
                zos.closeEntry();
            }
        }

        Path target = tempDir.resolve("target");
        try (var in = Files.newInputStream(zipPath)) {
            try {
                extractor.extract(in, target);
                assert false : "total size limit should abort extraction";
            } catch (ServerWebInputException e) {
                assert e.getMessage().contains("extracted size exceeds 200MB")
                    : "unexpected error: " + e.getMessage();
            }
        }
        System.out.println("  PASS: total size limit aborted mid-extraction");
    }

    @Test
    @DisplayName("Test 3: more than 5000 entries -> abort")
    void tooManyEntriesAborts() throws Exception {
        Path zipPath = tempDir.resolve("many.zip");
        try (var zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            for (int i = 0; i <= ZipExtractor.MAX_FILES; i++) {
                zos.putNextEntry(new ZipEntry("f" + i + ".txt"));
                zos.write(new byte[]{1});
                zos.closeEntry();
            }
        }

        Path target = tempDir.resolve("target");
        try (var in = Files.newInputStream(zipPath)) {
            try {
                extractor.extract(in, target);
                assert false : "entry count limit should abort extraction";
            } catch (ServerWebInputException e) {
                assert e.getMessage().contains("too many files")
                    : "unexpected error: " + e.getMessage();
            }
        }
        System.out.println("  PASS: entry count limit aborted");
    }

    @Test
    @DisplayName("Test 4: normal small zip extracts fully")
    void normalZipExtracts() throws Exception {
        Path zipPath = tempDir.resolve("normal.zip");
        try (var zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            zos.putNextEntry(new ZipEntry("index.html"));
            zos.write("<!DOCTYPE html><html><body><h1>ok</h1></body></html>".getBytes());
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("assets/style.css"));
            zos.write("body { color: red; }".getBytes());
            zos.closeEntry();
        }

        Path target = tempDir.resolve("target");
        ZipExtractor.Result result;
        try (var in = Files.newInputStream(zipPath)) {
            result = extractor.extract(in, target);
        }
        assert Files.exists(target.resolve("index.html")) : "index.html should exist";
        assert Files.exists(target.resolve("assets/style.css")) : "nested file should exist";
        assert result.fileCount() == 2 : "file count should be 2, got " + result.fileCount();
        assert result.extractedSize() > 0 : "extracted size should be positive";
        System.out.println("  PASS: normal zip extracted fully ("
            + result.fileCount() + " files, " + result.extractedSize() + " bytes)");
    }

    @Test
    @DisplayName("Test 5: illegal entry name and traversal names still rejected")
    void illegalEntryNamesStillRejected() throws Exception {
        Path zipPath = tempDir.resolve("evil.zip");
        try (var zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            zos.putNextEntry(new ZipEntry("../evil.txt"));
            zos.write(new byte[]{1});
            zos.closeEntry();
        }

        Path target = tempDir.resolve("target");
        try (var in = Files.newInputStream(zipPath)) {
            try {
                extractor.extract(in, target);
                assert false : "traversal entry should be rejected";
            } catch (ServerWebInputException e) {
                assert e.getMessage().contains("illegal zip entry")
                    : "unexpected error: " + e.getMessage();
            }
        }
        assert !Files.exists(target.getParent().resolve("evil.txt"))
            : "no file may escape the target dir";
        System.out.println("  PASS: traversal entry names still rejected");
    }
}
