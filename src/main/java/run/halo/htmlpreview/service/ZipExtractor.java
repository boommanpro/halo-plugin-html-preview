package run.halo.htmlpreview.service;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebInputException;

/**
 * F-006 + F-007:解压时逐 entry 校验,边写边统计。
 * <p>任何 entry 含 .. \\ / \\ NUL 一律失败,磁盘不留半成品。</p>
 * <p>F-013:流式有界拷贝。entry 声明大小不可信({@code getSize()} 未声明时为 -1),
 * 因此在读流过程中实时累计,一旦超出单 entry / 总量 / 数量上限立即中止,
 * 并删除已写入的半成品文件,避免 zip-bomb 撑爆磁盘。</p>
 */
@Component
public class ZipExtractor {

    public static final long MAX_ENTRY_SIZE = 50L * 1024 * 1024;
    public static final long MAX_TOTAL_SIZE = 200L * 1024 * 1024;
    public static final int MAX_FILES = 5000;

    private static final int BUFFER_SIZE = 64 * 1024;

    public record Result(long extractedSize, int fileCount) {}

    public Result extract(InputStream in, Path targetDir) throws IOException {
        Files.createDirectories(targetDir);
        long extracted = 0;
        int count = 0;
        byte[] buffer = new byte[BUFFER_SIZE];
        try (var zis = new ZipInputStream(new BufferedInputStream(in))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }
                // 写盘前检查数量上限,避免解出超量文件。
                if (count >= MAX_FILES) {
                    throw new ServerWebInputException(
                        "too many files (>5000)");
                }
                String name = entry.getName();
                if (!PathGuard.isSafeEntryName(name)) {
                    throw new ServerWebInputException(
                        "illegal zip entry: " + name);
                }
                Path target = targetDir.resolve(name).normalize();
                if (!target.startsWith(targetDir)) {
                    throw new ServerWebInputException(
                        "zip entry escapes project dir: " + name);
                }
                Path parent = target.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                extracted += copyBounded(zis, target, name, buffer, extracted);
                count++;
                zis.closeEntry();
            }
        }
        return new Result(extracted, count);
    }

    /**
     * 有界流式拷贝:边读边累计,单 entry 超过 {@link #MAX_ENTRY_SIZE}
     * 或累计超过 {@link #MAX_TOTAL_SIZE} 时中止,删除半成品后抛异常。
     */
    private long copyBounded(InputStream in, Path target, String name,
                             byte[] buffer, long alreadyExtracted) throws IOException {
        long entryBytes = 0;
        try (OutputStream out = Files.newOutputStream(target)) {
            int n;
            while ((n = in.read(buffer)) != -1) {
                entryBytes += n;
                if (entryBytes > MAX_ENTRY_SIZE) {
                    deleteQuietly(target);
                    throw new ServerWebInputException(
                        "zip entry too large: " + name);
                }
                if (alreadyExtracted + entryBytes > MAX_TOTAL_SIZE) {
                    deleteQuietly(target);
                    throw new ServerWebInputException(
                        "extracted size exceeds 200MB");
                }
                out.write(buffer, 0, n);
            }
        }
        return entryBytes;
    }

    private static void deleteQuietly(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException ignored) {
            // 删除失败不掩盖原始异常,外层 prepare() 还会清理整个 projectDir。
        }
    }
}
