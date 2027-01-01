package run.halo.htmlpreview.endpoint;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.RequestPath;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.reactive.function.server.HandlerFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ServerWebExchange;
import run.halo.htmlpreview.service.HtmlProjectService;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * PublicPreviewRouter unit tests (F-012): id validation blocks path traversal.
 * Mocks {@link HtmlProjectService} and drives the real RouterFunction matching logic.
 */
public class PublicPreviewRouterTest {

    private static final String PREFIX = "/preview/";

    @TempDir
    Path tempDir;

    private PublicPreviewRouter router;

    @BeforeEach
    void setUp() {
        HtmlProjectService service = mock(HtmlProjectService.class);
        when(service.rootDir()).thenReturn(tempDir);
        router = new PublicPreviewRouter(service);
    }

    @Test
    @DisplayName("Test 1: invalid ids (.., %2e%2e, backslash, charset violations) must 404, never resolve outside root")
    void invalidIdsReturn404() throws Exception {
        // 建一个真实存在的项目目录,确保 404 不是因为目录恰好不存在。
        Path project = Files.createDirectories(tempDir.resolve("ab34def9"));
        Files.writeString(project.resolve("index.html"), "<html></html>");
        Files.writeString(project.resolve("app.js"), "console.log(1);");

        String[][] cases = {
            {"/preview/..", "id=.. (parent traversal)"},
            {"/preview/../db.mv.db", "id=.. with sub path (Halo DB traversal)"},
            {"/preview/%2e%2e", "id=%2e%2e (encoded ..)"},
            {"/preview/%2e%2e/config", "id=%2e%2e with sub path"},
            {"/preview/a/b", "id=a (single char, outside slug rules)"},
            {"/preview/a\\b", "id=a\\b (backslash)"},
            {"/preview/a\\b/app.js", "id=a\\b with sub path"},
            {"/preview/ab_def", "id=ab_def (underscore outside slug charset)"},
            {"/preview/ABC123", "id=ABC123 (uppercase outside slug charset)"},
            {"/preview/ab$", "id=ab$ (illegal char)"},
            {"/preview/abc..def", "id=abc..def (contains ..)"},
        };
        for (String[] c : cases) {
            ServerResponse response = route(c[0]);
            assert response.statusCode().value() == 404
                : c[1] + " should return 404, got " + response.statusCode();
        }
        System.out.println("  PASS: " + cases.length + " invalid ids all return 404");
    }

    @Test
    @DisplayName("Test 2: valid id + index.html -> 200 with nosniff / functional CSP / Last-Modified")
    void validIdServesIndexWithSecurityHeaders() throws Exception {
        Path project = Files.createDirectories(tempDir.resolve("abc123de"));
        Files.writeString(project.resolve("index.html"),
            "<!DOCTYPE html><html><body>ok</body></html>");

        ServerResponse response = route("/preview/abc123de");
        assert response.statusCode().value() == 200
            : "valid id should serve index, got " + response.statusCode();
        assert "nosniff".equals(response.headers().getFirst("X-Content-Type-Options"))
            : "X-Content-Type-Options: nosniff missing";
        String csp = response.headers().getFirst("Content-Security-Policy");
        assert csp != null && csp.startsWith("sandbox")
            && csp.contains("allow-scripts") && csp.contains("allow-same-origin")
            && csp.contains("allow-forms") && csp.contains("allow-popups")
            && csp.contains("allow-modals") && csp.contains("allow-downloads")
            : "functional CSP missing, got: " + csp;
        assert response.headers().getFirst("Last-Modified") != null
            : "Last-Modified missing";
        System.out.println("  PASS: index served with headers, CSP=" + csp);
    }

    @Test
    @DisplayName("Test 3: valid id serving .svg -> strict sandbox CSP")
    void validIdSvgGetsStrictSandbox() throws Exception {
        Path project = Files.createDirectories(tempDir.resolve("abc123de"));
        Files.writeString(project.resolve("logo.svg"),
            "<svg xmlns=\"http://www.w3.org/2000/svg\"/>");

        ServerResponse response = route("/preview/abc123de/logo.svg");
        assert response.statusCode().value() == 200
            : "svg should be served, got " + response.statusCode();
        assert "nosniff".equals(response.headers().getFirst("X-Content-Type-Options"))
            : "X-Content-Type-Options: nosniff missing";
        assert "sandbox".equals(response.headers().getFirst("Content-Security-Policy"))
            : "svg must get strict sandbox CSP";
        System.out.println("  PASS: svg served with strict sandbox CSP");
    }

    @Test
    @DisplayName("Test 4: slug rule itself rejects every dangerous id shape")
    void slugRuleRejectsDangerousIds() {
        assert !HtmlProjectService.isValidSlug("..") : ".. must be rejected";
        assert !HtmlProjectService.isValidSlug("%2e%2e") : "%2e%2e must be rejected";
        assert !HtmlProjectService.isValidSlug("a/b") : "a/b must be rejected";
        assert !HtmlProjectService.isValidSlug("a\\b") : "a\\b must be rejected";
        assert !HtmlProjectService.isValidSlug(".") : ". must be rejected";
        assert !HtmlProjectService.isValidSlug("ab_def") : "underscore must be rejected";
        assert HtmlProjectService.isValidSlug("abc123de")
            : "generated ids (lowercase letters/digits, 2-63 chars) must stay valid";
        assert HtmlProjectService.isValidSlug("abc-123") : "hyphenated slugs must stay valid";
        System.out.println("  PASS: slug rule rejects all dangerous ids, keeps real ones");
    }

    /** 模拟一次 GET 请求:走真实 RouterFunction 匹配,再交给命中的 handler 处理。 */
    private ServerResponse route(String rawPath) {
        ServerHttpRequest httpRequest = mock(ServerHttpRequest.class);
        when(httpRequest.getMethod()).thenReturn(HttpMethod.GET);
        ServerWebExchange exchange = mock(ServerWebExchange.class);
        when(exchange.getRequest()).thenReturn(httpRequest);

        ServerRequest request = mock(ServerRequest.class);
        when(request.exchange()).thenReturn(exchange);
        when(request.method()).thenReturn(HttpMethod.GET);
        when(request.path()).thenReturn(rawPath);
        when(request.requestPath()).thenReturn(RequestPath.parse(rawPath, ""));
        // Spring 的 RequestPredicate 命中后会往 attributes() 里写匹配信息,必须返回可写 Map。
        when(request.attributes()).thenReturn(new java.util.HashMap<>());
        when(request.pathVariable("id")).thenReturn(idOf(rawPath));
        HandlerFunction<ServerResponse> handler = router.route(request).block();
        assert handler != null : "router should match " + rawPath;
        return handler.handle(request).block();
    }

    private static String idOf(String rawPath) {
        String after = rawPath.substring(PREFIX.length());
        int slash = after.indexOf('/');
        return slash < 0 ? after : after.substring(0, slash);
    }
}
