package run.halo.htmlpreview.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@code PathGuard.sandboxPolicyFor} (F-012).
 * html → functional sandbox; svg/svgz/xml/xhtml → strict sandbox; others → no CSP.
 */
public class PathGuardTest {

    @Test
    @DisplayName("Test 1: html/htm should get functional sandbox CSP")
    void htmlGetsFunctionalSandbox() {
        String[] files = {"index.html", "page.htm", "INDEX.HTML", "a.b.html"};
        for (String f : files) {
            String policy = PathGuard.sandboxPolicyFor(f);
            assert policy != null : f + " should have a CSP policy";
            assert policy.startsWith("sandbox") : f + " policy should be a sandbox, got: " + policy;
            assert policy.contains("allow-scripts") : f + " should keep scripts";
            assert policy.contains("allow-same-origin") : f + " should keep same-origin (storage/fetch)";
            assert policy.contains("allow-forms") : f + " should keep forms";
            assert policy.contains("allow-popups") : f + " should keep popups";
            assert policy.contains("allow-modals") : f + " should keep modals";
            assert policy.contains("allow-downloads") : f + " should keep downloads";
        }
        System.out.println("  PASS: html/htm get functional sandbox");
    }

    @Test
    @DisplayName("Test 2: svg/svgz/xml/xhtml should get strict sandbox CSP (no allow-*)")
    void scriptableFormatsGetStrictSandbox() {
        String[] files = {"logo.svg", "pic.svgz", "data.xml", "page.xhtml", "PAGE.XML", "a.b.svg"};
        for (String f : files) {
            String policy = PathGuard.sandboxPolicyFor(f);
            assert "sandbox".equals(policy)
                : f + " should get plain 'sandbox', got: " + policy;
        }
        System.out.println("  PASS: svg/svgz/xml/xhtml get strict sandbox");
    }

    @Test
    @DisplayName("Test 3: inert formats (css/js/png/...) should get no CSP")
    void inertFormatsGetNoPolicy() {
        String[] files = {"style.css", "app.js", "app.mjs", "pic.png", "photo.jpg",
            "anim.gif", "pic.webp", "font.woff2", "data.json", "readme.txt",
            "video.mp4", "doc.pdf", "noext"};
        for (String f : files) {
            assert PathGuard.sandboxPolicyFor(f) == null : f + " should have no CSP";
        }
        assert PathGuard.sandboxPolicyFor(null) == null : "null filename should have no CSP";
        System.out.println("  PASS: inert formats get no CSP");
    }

    @Test
    @DisplayName("Test 4: sandbox policy stays in sync with guessContentType extension handling")
    void policyMatchesContentTypeRecognition() {
        // guessContentType 识别为 SVG/XML 的扩展名,必须拿到严格 sandbox;
        // 识别为 html 的扩展名,必须拿到功能性 sandbox。
        assert "image/svg+xml".equals(PathGuard.guessContentType("logo.svg"));
        assert "sandbox".equals(PathGuard.sandboxPolicyFor("logo.svg"));
        assert "application/xml;charset=utf-8".equals(PathGuard.guessContentType("data.xml"));
        assert "sandbox".equals(PathGuard.sandboxPolicyFor("data.xml"));
        assert PathGuard.guessContentType("index.html").startsWith("text/html");
        assert PathGuard.sandboxPolicyFor("index.html").contains("allow-scripts");
        System.out.println("  PASS: policy in sync with content type recognition");
    }
}
