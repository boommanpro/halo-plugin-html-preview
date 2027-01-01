package run.halo.htmlpreview.service;

import java.util.Locale;

/**
 * F-006 / F-009 / F-010 路径与安全守卫:拒绝 ../ 绝对路径 反斜杠 NUL 等危险输入。
 */
public final class PathGuard {

    private PathGuard() {}

    public static boolean isSafeEntryName(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        if (name.indexOf('\0') >= 0) {
            return false;
        }
        if (name.contains("..")) {
            return false;
        }
        if (name.startsWith("/") || name.startsWith("\\")) {
            return false;
        }
        if (name.contains("\\")) {
            return false;
        }
        return true;
    }

    public static String sanitizeForUrlPath(String rest) {
        if (rest == null) {
            return "";
        }
        if (rest.indexOf('\0') >= 0 || rest.contains("..") || rest.contains("\\")) {
            return null;
        }
        if (rest.startsWith("/")) {
            rest = rest.substring(1);
        }
        return rest;
    }

    public static String guessContentType(String filename) {
        if (filename == null) {
            return "application/octet-stream";
        }
        String ext = extension(filename);
        return switch (ext) {
            case "html", "htm" -> "text/html;charset=utf-8";
            case "css" -> "text/css;charset=utf-8";
            case "js", "mjs" -> "application/javascript;charset=utf-8";
            case "json" -> "application/json;charset=utf-8";
            case "xml" -> "application/xml;charset=utf-8";
            case "txt", "md" -> "text/plain;charset=utf-8";
            case "svg" -> "image/svg+xml";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "ico" -> "image/x-icon";
            case "woff" -> "font/woff";
            case "woff2" -> "font/woff2";
            case "ttf" -> "font/ttf";
            case "otf" -> "font/otf";
            case "eot" -> "application/vnd.ms-fontobject";
            case "mp3" -> "audio/mpeg";
            case "mp4" -> "video/mp4";
            case "webm" -> "video/webm";
            case "pdf" -> "application/pdf";
            case "zip" -> "application/zip";
            default -> "application/octet-stream";
        };
    }

    /**
     * F-012:按文件名返回 CSP sandbox 策略(与 {@link #guessContentType} 的扩展名识别保持一致)。
     * <p>html/htm → 功能性 sandbox(保留脚本、同源、表单、弹窗,预览站自身功能不受影响,
     * 但无法操控顶层窗口导航);svg/svgz/xml/xhtml → 严格 sandbox(直接导航时不执行脚本,
     * {@code <img>}/CSS 引用不受影响);其他类型 → null(不加 CSP)。</p>
     */
    public static String sandboxPolicyFor(String filename) {
        if (filename == null) {
            return null;
        }
        return switch (extension(filename)) {
            case "html", "htm" -> "sandbox allow-scripts allow-same-origin allow-forms"
                + " allow-popups allow-modals allow-downloads";
            case "svg", "svgz", "xml", "xhtml" -> "sandbox";
            default -> null;
        };
    }

    private static String extension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot >= 0 && dot < filename.length() - 1) {
            return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        return "";
    }
}
