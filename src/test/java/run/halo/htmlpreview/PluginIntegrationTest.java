package run.halo.htmlpreview;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.htmlpreview.dto.ProjectVo;
import run.halo.htmlpreview.extension.HtmlProject;
import run.halo.htmlpreview.service.HtmlProjectService;
import run.halo.htmlpreview.service.ProjectStorage;
import run.halo.htmlpreview.service.ZipExtractor;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.*;
import java.nio.file.*;
import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Integration tests for the HTML Preview plugin.
 * Tests upload, preview, replace, and delete with real file system.
 */
public class PluginIntegrationTest {

    @TempDir
    Path tempDir;

    private ProjectStorage storage;
    private ZipExtractor zipExtractor;
    private HtmlProjectService service;
    private ReactiveExtensionClient client;

    @BeforeEach
    void setUp() throws Exception {
        storage = new ProjectStorage();
        var rootField = ProjectStorage.class.getDeclaredField("root");
        rootField.setAccessible(true);
        rootField.set(storage, tempDir);

        zipExtractor = new ZipExtractor();
        client = mock(ReactiveExtensionClient.class);
        service = new HtmlProjectService(client, storage, zipExtractor);

        when(client.fetch(eq(HtmlProject.class), anyString()))
            .thenReturn(Mono.empty());
        when(client.create(any(HtmlProject.class)))
            .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(client.update(any(HtmlProject.class)))
            .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(client.delete(any(HtmlProject.class)))
            .thenReturn(Mono.empty());
        when(client.listAll(eq(HtmlProject.class), any(), any()))
            .thenReturn(Flux.empty());
    }

    @Test
    @DisplayName("Test 1: Normal ZIP upload and preview")
    void testNormalUploadAndPreview() throws Exception {
        System.out.println("\n=== Test 1: Normal ZIP upload ===");

        Path zipPath = createNormalZip();
        String slug = "test-normal";
        byte[] bytes = Files.readAllBytes(zipPath);

        ProjectVo vo = service.upload(
            createFilePart(bytes, "test.zip"),
            "Test Normal",
            slug
        ).block();

        assert vo != null : "Upload should succeed";
        assert slug.equals(vo.name()) : "Name should match slug";
        assert vo.previewUrl().contains(slug) : "Preview URL should contain slug";

        Path projectDir = tempDir.resolve(slug);
        assert Files.exists(projectDir.resolve("index.html")) : "index.html should exist";
        assert Files.exists(projectDir.resolve("style.css")) : "style.css should exist";
        assert Files.exists(projectDir.resolve("script.js")) : "script.js should exist";

        System.out.println("  PASS: Upload successful, files on disk");
        System.out.println("  Preview URL: " + vo.previewUrl());
    }

    @Test
    @DisplayName("Test 2: Nested folder ZIP (macOS packaging) upload")
    void testNestedFolderUpload() throws Exception {
        System.out.println("\n=== Test 2: Nested folder ZIP upload ===");

        Path zipPath = createNestedZip();
        String slug = "test-nested";
        byte[] bytes = Files.readAllBytes(zipPath);

        ProjectVo vo = service.upload(
            createFilePart(bytes, "nested.zip"),
            "Test Nested",
            slug
        ).block();

        assert vo != null : "Upload should succeed";

        Path projectDir = tempDir.resolve(slug);
        assert Files.exists(projectDir.resolve("index.html")) : "index.html should be at root after flatten";
        assert Files.exists(projectDir.resolve("app.js")) : "app.js should be at root after flatten";
        assert !Files.exists(projectDir.resolve("nce1-learner")) : "Wrapper dir should be removed";

        System.out.println("  PASS: Nested ZIP correctly flattened");
    }

    @Test
    @DisplayName("Test 3: macOS artifact ZIP (with __MACOSX)")
    void testMacosArtifactUpload() throws Exception {
        System.out.println("\n=== Test 3: macOS artifact ZIP ===");

        Path zipPath = createMacosZip();
        String slug = "test-macos";
        byte[] bytes = Files.readAllBytes(zipPath);

        ProjectVo vo = service.upload(
            createFilePart(bytes, "macos.zip"),
            "Test macOS",
            slug
        ).block();

        assert vo != null : "Upload should succeed";

        Path projectDir = tempDir.resolve(slug);
        assert Files.exists(projectDir.resolve("index.html")) : "index.html should exist";

        System.out.println("  PASS: ZIP with __MACOSX handled correctly");
    }

    @Test
    @DisplayName("Test 4: Delete project")
    void testDeleteProject() throws Exception {
        System.out.println("\n=== Test 4: Delete project ===");

        Path zipPath = createNormalZip();
        byte[] bytes = Files.readAllBytes(zipPath);

        ProjectVo vo = service.upload(
            createFilePart(bytes, "test.zip"),
            "Test Delete",
            "test-delete"
        ).block();

        assert vo != null : "Upload should succeed";
        Path projectDir = tempDir.resolve("test-delete");
        assert Files.exists(projectDir) : "Project directory should exist";

        HtmlProject project = new HtmlProject();
        project.getMetadata().setName("test-delete");
        when(client.fetch(eq(HtmlProject.class), eq("test-delete")))
            .thenReturn(Mono.just(project));

        service.deleteById("test-delete").block();

        assert !Files.exists(projectDir) : "Project directory should be deleted";

        System.out.println("  PASS: Project deleted successfully");
    }

    @Test
    @DisplayName("Test 5: Empty ZIP should fail")
    void testEmptyZipFails() throws Exception {
        System.out.println("\n=== Test 5: Empty ZIP handling ===");

        Path emptyZip = tempDir.resolve("empty.zip");
        try (var zos = new java.util.zip.ZipOutputStream(new FileOutputStream(emptyZip.toFile()))) {
            // No entries - empty ZIP
        }

        byte[] bytes = Files.readAllBytes(emptyZip);

        try {
            service.upload(
                createFilePart(bytes, "empty.zip"),
                "Empty Test",
                "test-empty"
            ).block();
            assert false : "Empty ZIP should throw error";
        } catch (Exception e) {
            System.out.println("  PASS: Empty ZIP correctly rejected: " + e.getMessage());
        }
    }

    @Test
    @DisplayName("Test 6: Replace existing project")
    void testReplaceProject() throws Exception {
        System.out.println("\n=== Test 6: Replace project ===");

        Path zipPath1 = createNormalZip();
        byte[] bytes1 = Files.readAllBytes(zipPath1);
        service.upload(
            createFilePart(bytes1, "test.zip"),
            "First Upload",
            "test-replace"
        ).block();

        HtmlProject existing = new HtmlProject();
        existing.getMetadata().setName("test-replace");
        existing.getMetadata().setVersion(1L);
        when(client.fetch(eq(HtmlProject.class), eq("test-replace")))
            .thenReturn(Mono.just(existing));

        Path zipPath2 = createNestedZip();
        byte[] bytes2 = Files.readAllBytes(zipPath2);

        ProjectVo vo = service.replace(
            "test-replace",
            createFilePart(bytes2, "replace.zip"),
            "Replaced Upload"
        ).block();

        assert vo != null : "Replace should succeed";

        Path projectDir = tempDir.resolve("test-replace");
        assert Files.exists(projectDir.resolve("index.html")) : "index.html should exist after replace";
        assert Files.exists(projectDir.resolve("app.js")) : "app.js from nested ZIP should exist";

        System.out.println("  PASS: Project replaced successfully");
    }

    @Test
    @DisplayName("Test 7: Storage root configuration")
    void testStorageRoot() throws Exception {
        System.out.println("\n=== Test 7: Storage root ===");
        Path root = service.rootDir();
        assert root != null : "Root directory should not be null";
        assert Files.isDirectory(root) : "Root should be a directory";
        System.out.println("  PASS: Storage root = " + root);
    }

    @Test
    @DisplayName("Test 8: List projects when empty")
    void testListProjectsEmpty() throws Exception {
        System.out.println("\n=== Test 8: List projects ===");
        var result = service.listAll().block();
        assert result != null : "List should not be null";
        System.out.println("  PASS: List returns " + result.size() + " projects");
    }

    @Test
    @DisplayName("Test 9: Project directory cleaned on failed upload")
    void testCleanupOnFailure() throws Exception {
        System.out.println("\n=== Test 9: Cleanup on failure ===");

        // Create a non-ZIP file
        Path fakeZip = tempDir.resolve("fake.zip");
        Files.writeString(fakeZip, "not a zip file");

        byte[] bytes = Files.readAllBytes(fakeZip);

        try {
            service.upload(
                createFilePart(bytes, "fake.zip"),
                "Fake Upload",
                "test-fake"
            ).block();
            assert false : "Invalid ZIP should throw error";
        } catch (Exception e) {
            System.out.println("  Exception caught: " + e.getMessage());
        }

        // Verify no leftover directory
        Path projectDir = tempDir.resolve("test-fake");
        assert !Files.exists(projectDir) : "Project directory should be cleaned up on failure";

        System.out.println("  PASS: Failed upload cleaned up");
    }

    @Test
    @DisplayName("Test 10: Duplicate slug upload should fail")
    void testDuplicateSlug() throws Exception {
        System.out.println("\n=== Test 10: Duplicate slug ===");

        Path zipPath = createNormalZip();
        byte[] bytes = Files.readAllBytes(zipPath);

        service.upload(
            createFilePart(bytes, "test.zip"),
            "First",
            "test-duplicate"
        ).block();

        try {
            service.upload(
                createFilePart(bytes, "test.zip"),
                "Second",
                "test-duplicate"
            ).block();
            assert false : "Duplicate slug should throw error";
        } catch (Exception e) {
            System.out.println("  PASS: Duplicate correctly rejected: " + e.getMessage());
        }
    }

    // === Helper methods ===

    private FilePart createFilePart(byte[] content, String filename) {
        @SuppressWarnings("unchecked")
        FilePart part = mock(FilePart.class);
        when(part.filename()).thenReturn(filename);
        when(part.content()).thenReturn(
            Flux.just(new DefaultDataBufferFactory().wrap(content))
        );
        return part;
    }

    private Path createNormalZip() throws Exception {
        Path zip = tempDir.resolve("normal.zip");
        try (var zos = new java.util.zip.ZipOutputStream(new FileOutputStream(zip.toFile()))) {
            zos.putNextEntry(new java.util.zip.ZipEntry("index.html"));
            zos.write("<!DOCTYPE html><html><body><h1>Test</h1></body></html>".getBytes());
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("style.css"));
            zos.write("body { color: red; }".getBytes());
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("script.js"));
            zos.write("console.log('test');".getBytes());
            zos.closeEntry();
        }
        return zip;
    }

    private Path createNestedZip() throws Exception {
        Path zip = tempDir.resolve("nested.zip");
        try (var zos = new java.util.zip.ZipOutputStream(new FileOutputStream(zip.toFile()))) {
            zos.putNextEntry(new java.util.zip.ZipEntry("nce1-learner/"));
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("nce1-learner/index.html"));
            zos.write("<!DOCTYPE html><html><body><h1>Nested</h1></body></html>".getBytes());
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("nce1-learner/app.js"));
            zos.write("console.log('nested');".getBytes());
            zos.closeEntry();
        }
        return zip;
    }

    private Path createMacosZip() throws Exception {
        Path zip = tempDir.resolve("macos.zip");
        try (var zos = new java.util.zip.ZipOutputStream(new FileOutputStream(zip.toFile()))) {
            zos.putNextEntry(new java.util.zip.ZipEntry("index.html"));
            zos.write("<!DOCTYPE html><html><body><h1>macOS</h1></body></html>".getBytes());
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("__MACOSX/"));
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("__MACOSX/._test"));
            zos.write(new byte[]{0, 1, 2, 3});
            zos.closeEntry();
        }
        return zip;
    }
}