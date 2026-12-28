package org.telegram.messenger;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.text.TextUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure Java guard to prevent leaking internal app files (prefs, databases, auth keys, webview state)
 * via external file paths (including symlink/traversal variants across /data/data and /data/user/0).
 */
public final class InternalPathGuard {

    private InternalPathGuard() {
    }

    public static boolean isBlockedInternalFile(Context context, File file) {
        if (file == null) {
            return false;
        }
        return isBlockedInternalPath(context, file.getPath());
    }

    public static boolean isBlockedInternalPath(Context context, String rawPath) {
        if (context == null || TextUtils.isEmpty(rawPath)) {
            return false;
        }
        if (rawPath.indexOf('\0') >= 0) {
            return true;
        }

        String path = rawPath;
        boolean isFileUri = path.regionMatches(true, 0, "file://", 0, 7);
        if (isFileUri) {
            path = path.substring(7);
            if (path.regionMatches(true, 0, "localhost/", 0, 10)) {
                path = path.substring(9);
            }
        }
        if (TextUtils.isEmpty(path)) {
            return false;
        }
        String decoded = Uri.decode(path);
        if (decoded == null) {
            return true;
        }
        if (decoded.indexOf('\0') >= 0) {
            return true;
        }
        if (isFileUri && decoded.regionMatches(true, 0, "localhost/", 0, 10)) {
            decoded = decoded.substring(9);
        }
        if (TextUtils.isEmpty(decoded)) {
            return false;
        }
        path = decoded;

        String normalized = resolveNormalizedPath(path);
        if (normalized == null) {
            return true;
        }
        String lowerPath = normalized.toLowerCase(Locale.ROOT);

        List<String> roots = collectAppDataRoots(context);
        for (int i = 0; i < roots.size(); i++) {
            String root = roots.get(i);
            if (lowerPath.equals(root)) {
                return true;
            }
            if (lowerPath.startsWith(root + "/")) {
                String relative = lowerPath.substring(root.length() + 1);
                if (isBlockedRelativePath(relative)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<String> collectAppDataRoots(Context context) {
        List<String> roots = new ArrayList<>(4);
        String pkg = context.getPackageName();
        if (!TextUtils.isEmpty(pkg)) {
            String lowerPkg = pkg.toLowerCase(Locale.ROOT);
            addUniqueRoot(roots, "/data/data/" + lowerPkg);
            addUniqueRoot(roots, "/data/user/0/" + lowerPkg);
            addUniqueRoot(roots, "/data/user_de/0/" + lowerPkg);
        }
        try {
            ApplicationInfo info = context.getApplicationInfo();
            if (info != null && !TextUtils.isEmpty(info.dataDir)) {
                String canonicalDataDir = resolveNormalizedPath(info.dataDir);
                if (canonicalDataDir != null) {
                    addUniqueRoot(roots, canonicalDataDir.toLowerCase(Locale.ROOT));
                }
            }
        } catch (Throwable ignore) {
        }
        return roots;
    }

    private static void addUniqueRoot(List<String> roots, String root) {
        String trimmed = stripTrailingSlash(root);
        if (!TextUtils.isEmpty(trimmed) && !roots.contains(trimmed)) {
            roots.add(trimmed);
        }
    }

    private static String stripTrailingSlash(String path) {
        int end = path.length();
        while (end > 1 && path.charAt(end - 1) == '/') {
            end--;
        }
        return path.substring(0, end);
    }

    private static String resolveNormalizedPath(String path) {
        String candidate = path.replace('\\', '/');
        try {
            candidate = new File(candidate).getCanonicalPath().replace('\\', '/');
        } catch (Throwable ignore) {
            // Fall through to manual dot-segment normalization
        }
        return normalizeSegments(candidate);
    }

    private static String normalizeSegments(String path) {
        if (path == null) {
            return null;
        }
        boolean absolute = path.startsWith("/");
        String[] parts = path.split("/");
        List<String> stack = new ArrayList<>(parts.length);
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                if (!stack.isEmpty()) {
                    stack.remove(stack.size() - 1);
                }
            } else {
                stack.add(part);
            }
        }
        StringBuilder sb = new StringBuilder(path.length());
        if (absolute) {
            sb.append('/');
        }
        for (int i = 0; i < stack.size(); i++) {
            if (i > 0) {
                sb.append('/');
            }
            sb.append(stack.get(i));
        }
        return sb.toString();
    }

    private static boolean isBlockedRelativePath(String relative) {
        if (TextUtils.isEmpty(relative)) {
            return true;
        }
        if (isDirectoryOrChild(relative, "shared_prefs")
                || isDirectoryOrChild(relative, "databases")
                || isDirectoryOrChild(relative, "no_backup")
                || isDirectoryOrChild(relative, "app_webview")) {
            return true;
        }
        if (relative.equals("files/account") || relative.startsWith("files/account")) {
            int idx = "files/account".length();
            if (idx == relative.length() || Character.isDigit(relative.charAt(idx)) || relative.charAt(idx) == '/') {
                return true;
            }
        }

        int slash = relative.lastIndexOf('/');
        String fileName = slash >= 0 ? relative.substring(slash + 1) : relative;

        if (fileName.startsWith("tgnet")) {
            return true;
        }
        if (fileName.endsWith(".dat")
                || fileName.endsWith(".db")
                || fileName.endsWith(".db-wal")
                || fileName.endsWith(".db-shm")
                || fileName.endsWith(".db-journal")) {
            return true;
        }
        int dbIdx = fileName.lastIndexOf(".db");
        if (dbIdx >= 0) {
            int after = dbIdx + 3;
            if (after == fileName.length() || fileName.charAt(after) == '-' || fileName.charAt(after) == '.') {
                return true;
            }
        }
        return false;
    }

    private static boolean isDirectoryOrChild(String relative, String dirName) {
        return relative.equals(dirName) || relative.startsWith(dirName + "/");
    }
}
