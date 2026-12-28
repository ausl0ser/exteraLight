# This is the source code of the exteraGram plugins SDK.
#
# We do not and cannot prevent the use of our code,
# but be respectful and credit the original author.
#
# Copyright @exteraGram, 2022-2026
#
# Licensed under the GNU GPL v. 3 or later, with the additional terms
# in ADDITIONAL_TERMS.md at the root of the repository.

import ast
import json
import os
import posixpath
import re
import sys
import threading
import zipfile
from pathlib import Path

_AUDIT_INSTALLED_ATTR = "_exteralight_audit_installed"
_MAX_STACK_DEPTH = 48

_SYSTEM_LIB_PREFIXES = (
    "/system/",
    "/system_ext/",
    "/vendor/",
    "/apex/",
    "/product/",
    "/odm/",
)

_SENSITIVE_DIR_MARKERS = (
    "/shared_prefs/",
    "/databases/",
    "/no_backup/",
    "/app_webview/",
)

_SENSITIVE_DB_SUFFIXES = (
    ".db",
    ".db-wal",
    ".db-shm",
    ".db-journal",
)

_STDLIB_WRAPPER_NAMES = (
    "audit_gate.py",
    "ctypes/",
    "sqlite3/",
    "subprocess.py",
    "os.py",
    "io.py",
    "codecs.py",
    "pathlib.py",
    "genericpath.py",
    "posixpath.py",
    "ntpath.py",
)

_TRUSTED_CALLER_MARKERS = (
    "/plugins-sdk/",
    "/plugins_pysdk/",
    "/chaquopy/",
    "/site-packages/",
    "/dist-packages/",
    "/importlib/",
    "/requests/",
    "/urllib3/",
    "/certifi/",
    "/elyxcore/",
)

_TRUSTED_CALLER_BASENAMES = {
    "_sdk_version.py",
    "_sdk_version.pyc",
    "plugin_settings.py",
    "plugin_settings.pyc",
    "dev_server.py",
    "dev_server.pyc",
    "file_utils.py",
    "file_utils.pyc",
    "client_utils.py",
    "client_utils.pyc",
    "android_utils.py",
    "android_utils.pyc",
    "base_plugin.py",
    "base_plugin.pyc",
    "hook_utils.py",
    "hook_utils.pyc",
    "intents.py",
    "intents.pyc",
    "log_utils.py",
    "log_utils.pyc",
    "markdown_utils.py",
    "markdown_utils.pyc",
    "linecache.py",
    "traceback.py",
    "pkgutil.py",
    "zipfile.py",
}

_TRUSTED_MODULE_PREFIXES = (
    "importlib",
    "requests",
    "urllib",
    "certifi",
    "chaquopy",
    "elyxcore",
    "extera_utils",
    "plugin_settings",
    "dev_server",
    "file_utils",
    "client_utils",
    "android_utils",
    "base_plugin",
    "hook_utils",
    "intents",
    "log_utils",
    "markdown_utils",
    "_sdk_version",
)

_DANGEROUS_CMD_PATTERNS = (
    re.compile(r"(^|\s)su(\s|$)", re.IGNORECASE),
    re.compile(r"\bmagisk\b", re.IGNORECASE),
    re.compile(r"\bchmod\s+.*(\+x|777)\b", re.IGNORECASE),
    re.compile(r"\b(sh|bash)\s+-c\b", re.IGNORECASE),
    re.compile(r"\b(curl|wget|nc|netcat)\b", re.IGNORECASE),
    re.compile(r"(tgnet|shared_prefs|databases|no_backup|app_webview)", re.IGNORECASE),
)

_ACCOUNT_DIR_RE = re.compile(r"/files/account\d*(/|$)")

_ALLOWED_DLOPEN_PREFIXES = ()
_PLUGIN_HOOK_LOCAL = threading.local()

# AST / archive scanner limits
MAX_RATIO = 1000
MAX_FILE = 1_048_576
MAX_TOTAL = 33_554_432

_DANGEROUS_ZIP_EXTS = (".so", ".dex", ".jar", ".pyc", ".pyo")

_SEVERITY_RANK = {
    "none": 0,
    "low": 1,
    "medium": 2,
    "high": 3,
    "critical": 4,
}

_CRITICAL_NAMES = {
    "load_dex",
    "DexClassLoader",
    "InMemoryDexClassLoader",
    "PathClassLoader",
    "enable_load_extension",
    "load_extension",
}

_SENSITIVE_STRING_MARKERS = (
    "shared_prefs",
    "tgnet",
    "no_backup",
    "app_webview",
    "/databases/",
    "databases/",
    ".db-wal",
    ".db-shm",
)

_DB_PATH_RE = re.compile(r"(?:^|[/\\])[\w.\-]+\.db(?:-(?:wal|shm|journal))?$", re.IGNORECASE)


def _normalize_path_str(raw):
    if raw is None:
        return ""
    if isinstance(raw, bytes):
        try:
            raw = raw.decode("utf-8", errors="replace")
        except Exception:
            return ""
    if not isinstance(raw, str):
        try:
            raw = os.fspath(raw)
        except Exception:
            return ""
        if isinstance(raw, bytes):
            raw = raw.decode("utf-8", errors="replace")
        if not isinstance(raw, str):
            return ""
    path = raw.replace("\\", "/")
    if path.startswith("file://"):
        path = path[7:]
    if not path:
        return ""
    if path.startswith("/"):
        normalized = posixpath.normpath(path)
    else:
        normalized = posixpath.normpath(path)
    return normalized


def _collect_allowed_dlopen_prefixes():
    prefixes = list(_SYSTEM_LIB_PREFIXES)
    for attr in ("prefix", "base_prefix", "exec_prefix"):
        val = getattr(sys, attr, None)
        if val:
            norm = _normalize_path_str(val).rstrip("/") + "/"
            if norm != "/" and norm not in prefixes:
                prefixes.append(norm)
    try:
        from org.telegram.messenger import ApplicationLoader
        ctx = ApplicationLoader.applicationContext
        if ctx is not None:
            info = ctx.getApplicationInfo()
            if info is not None:
                native_dir = info.nativeLibraryDir
                if native_dir:
                    norm = _normalize_path_str(native_dir).rstrip("/") + "/"
                    if norm != "/" and norm not in prefixes:
                        prefixes.append(norm)
            files_dir = ctx.getFilesDir()
            if files_dir is not None:
                chaquopy_dir = _normalize_path_str(str(files_dir.getAbsolutePath())).rstrip("/") + "/chaquopy/"
                if chaquopy_dir not in prefixes:
                    prefixes.append(chaquopy_dir)
    except Exception:
        pass
    return tuple(prefixes)


def _is_plugin_filename(filename):
    if not filename or filename == "<string>" or filename.startswith("<frozen"):
        return False
    norm = filename.replace("\\", "/")
    lower = norm.lower()

    for marker in _TRUSTED_CALLER_MARKERS:
        if marker in lower:
            return False

    base = lower.rsplit("/", 1)[-1]
    if base in _TRUSTED_CALLER_BASENAMES:
        return False

    if norm.startswith("plugins/") or norm.startswith("ElyxPlugins"):
        return True
    if "/plugins/" in lower or "/elyxplugins/" in lower:
        return True
    return False


def _is_trusted_frame(filename, mod_name):
    if mod_name:
        for prefix in _TRUSTED_MODULE_PREFIXES:
            if mod_name == prefix or mod_name.startswith(prefix + "."):
                return True
    if not filename:
        return False
    norm = filename.replace("\\", "/").lower()
    for marker in _TRUSTED_CALLER_MARKERS:
        if marker in norm:
            return True
    base = norm.rsplit("/", 1)[-1]
    if base in _TRUSTED_CALLER_BASENAMES:
        return True
    return False


def _is_stdlib_wrapper_frame(filename):
    if not filename:
        return False
    norm = filename.replace("\\", "/").lower()
    for suffix in _STDLIB_WRAPPER_NAMES:
        if norm.endswith(suffix) or ("/" + suffix) in norm:
            return True
    return False


def _caller_is_plugin(direct_only=False):
    frame = None
    try:
        frame = sys._getframe(1)
        depth = 0
        while frame is not None and depth < _MAX_STACK_DEPTH:
            depth += 1
            code = frame.f_code
            filename = code.co_filename or ""
            mod_name = frame.f_globals.get("__name__", "") if frame.f_globals else ""

            if mod_name == __name__ or filename.replace("\\", "/").endswith("audit_gate.py"):
                frame = frame.f_back
                continue

            if _is_stdlib_wrapper_frame(filename):
                frame = frame.f_back
                continue

            if direct_only:
                if _is_trusted_frame(filename, mod_name):
                    return False
                if _is_plugin_filename(filename):
                    return True
                # Skip unknown inline/wrapper frames unless clearly trusted or plugin
                frame = frame.f_back
                continue
            else:
                if _is_plugin_filename(filename):
                    return True
                frame = frame.f_back
    except Exception:
        return False
    finally:
        del frame
    return False


def _is_allowed_dlopen_target(target):
    if target is None:
        return True
    if isinstance(target, bytes):
        try:
            target = target.decode("utf-8", errors="replace")
        except Exception:
            return False
    if not isinstance(target, str):
        return True
    if "\x00" in target:
        return False
    raw = target.strip()
    if not raw:
        return True
    # Short bare library names like "libc.so" are resolved by Android linker
    if "/" not in raw and "\\" not in raw and ".." not in raw:
        return True
    norm = _normalize_path_str(raw)
    if not norm.startswith("/"):
        return False
    lower = norm.lower()
    prefixes = _ALLOWED_DLOPEN_PREFIXES or _SYSTEM_LIB_PREFIXES
    for prefix in prefixes:
        if lower.startswith(prefix.lower()):
            return True
    return False


def _is_blocked_open_path(path_arg):
    if path_arg is None:
        return False
    raw = path_arg
    if isinstance(raw, bytes):
        try:
            raw = raw.decode("utf-8", errors="replace")
        except Exception:
            return False
    elif not isinstance(raw, str):
        try:
            raw = os.fspath(raw)
        except Exception:
            return False
        if isinstance(raw, bytes):
            raw = raw.decode("utf-8", errors="replace")
        if not isinstance(raw, str):
            return False
    if not raw:
        return False
    if "\x00" in raw:
        return True

    path = raw.replace("\\", "/")
    if path.lower().startswith("file://"):
        path = path[7:]
        if path.lower().startswith("localhost/"):
            path = path[len("localhost"):]
    if not path:
        return False

    if path.startswith("/"):
        norm = posixpath.normpath(path)
    else:
        try:
            resolved = os.path.realpath(os.path.abspath(path))
            norm = posixpath.normpath(resolved.replace("\\", "/"))
        except Exception:
            norm = posixpath.normpath(path)

    if not norm:
        return False
    if "\x00" in norm:
        return True
    lower = norm.lower()
    check = "/" + lower.lstrip("/")
    if not check.endswith("/"):
        check += "/"

    for marker in _SENSITIVE_DIR_MARKERS:
        if marker in check:
            return True

    if _ACCOUNT_DIR_RE.search(check):
        return True

    filename = lower.rsplit("/", 1)[-1]
    if filename.startswith("tgnet"):
        return True

    # Allow plugins to access their own files inside /plugins/ (unless tgnet or sensitive dir above)
    if "/plugins/" in check:
        return False

    for suffix in _SENSITIVE_DB_SUFFIXES:
        if filename.endswith(suffix):
            return True
    if ".db-" in filename or filename.endswith(".dat"):
        if "/data/data/" in check or "/data/user/" in check:
            return True
    return False


def _is_dangerous_command(args):
    try:
        if not args:
            return False
        cmd_obj = args[0]
        if isinstance(cmd_obj, (list, tuple)):
            cmd_str = " ".join(str(x) for x in cmd_obj)
        elif isinstance(cmd_obj, bytes):
            cmd_str = cmd_obj.decode("utf-8", errors="replace")
        else:
            cmd_str = str(cmd_obj)
        for pattern in _DANGEROUS_CMD_PATTERNS:
            if pattern.search(cmd_str):
                return True
    except Exception:
        return False
    return False


def _audit_hook(event, args):
    if event not in (
        "sqlite3.load_extension",
        "ctypes.dlopen",
        "open",
        "os.exec",
        "os.system",
        "subprocess.Popen",
    ):
        return

    if getattr(_PLUGIN_HOOK_LOCAL, "active", False):
        return

    _PLUGIN_HOOK_LOCAL.active = True
    try:
        if event == "sqlite3.load_extension":
            if _caller_is_plugin(direct_only=False):
                raise PermissionError("Plugin blocked: sqlite3.load_extension is not allowed")
            return

        if event == "ctypes.dlopen":
            if not _caller_is_plugin(direct_only=False):
                return
            target = args[0] if args else None
            if not _is_allowed_dlopen_target(target):
                raise PermissionError(f"Plugin blocked: ctypes.dlopen outside allowed directories ({target})")
            return

        if event == "open":
            if not args or isinstance(args[0], int):
                return
            if not _is_blocked_open_path(args[0]):
                return
            if _caller_is_plugin(direct_only=True):
                raise PermissionError("Plugin blocked: access to internal Telegram storage is not allowed")
            return

        if event == "os.exec":
            if _caller_is_plugin(direct_only=False):
                raise PermissionError("Plugin blocked: os.exec* is not allowed")
            return

        if event in ("os.system", "subprocess.Popen"):
            if not _caller_is_plugin(direct_only=True):
                return
            if _is_dangerous_command(args):
                raise PermissionError(f"Plugin blocked: dangerous command execution via {event}")
            try:
                sys.stderr.write(f"[Plugins-Audit] Warning: plugin called {event}\n")
            except Exception:
                pass
    finally:
        _PLUGIN_HOOK_LOCAL.active = False


def install_audit_hook():
    global _ALLOWED_DLOPEN_PREFIXES
    if getattr(sys, _AUDIT_INSTALLED_ATTR, False):
        return False
    _ALLOWED_DLOPEN_PREFIXES = _collect_allowed_dlopen_prefixes()
    sys.addaudithook(_audit_hook)
    setattr(sys, _AUDIT_INSTALLED_ATTR, True)
    return True


def _add_finding(findings, rule, severity, message, line=None, filename=None):
    item = {
        "rule": rule,
        "severity": severity,
        "message": message,
    }
    if line is not None:
        item["line"] = line
    if filename:
        item["file"] = filename
    findings.append(item)


def _attr_dotted_name(node):
    parts = []
    current = node
    while isinstance(current, ast.Attribute):
        parts.append(current.attr)
        current = current.value
    if isinstance(current, ast.Name):
        parts.append(current.id)
    parts.reverse()
    return ".".join(parts)


def _scan_ast_source(source_text, filename, findings):
    try:
        tree = ast.parse(source_text, filename=filename)
    except SyntaxError as exc:
        _add_finding(findings, "syntax_error", "low", f"Syntax error: {exc.msg}", exc.lineno, filename)
        return

    for node in ast.walk(tree):
        if isinstance(node, ast.Import):
            for alias in node.names:
                name = alias.name
                if name == "subprocess" or name.startswith("subprocess."):
                    _add_finding(findings, "import_subprocess", "high", "Imports subprocess", node.lineno, filename)
                elif name == "ctypes" or name.startswith("ctypes."):
                    _add_finding(findings, "import_ctypes", "high", "Imports ctypes", node.lineno, filename)

        elif isinstance(node, ast.ImportFrom):
            mod = node.module or ""
            if mod == "subprocess" or mod.startswith("subprocess."):
                _add_finding(findings, "import_subprocess", "high", f"Imports from {mod}", node.lineno, filename)
            elif mod == "ctypes" or mod.startswith("ctypes."):
                _add_finding(findings, "import_ctypes", "high", f"Imports from {mod}", node.lineno, filename)

        elif isinstance(node, ast.Call):
            func_name = ""
            if isinstance(node.func, ast.Name):
                func_name = node.func.id
            elif isinstance(node.func, ast.Attribute):
                func_name = _attr_dotted_name(node.func)

            last_part = func_name.rsplit(".", 1)[-1] if func_name else ""
            if last_part in _CRITICAL_NAMES or func_name == "sqlite3.enable_load_extension":
                _add_finding(
                    findings,
                    "critical_api",
                    "critical",
                    f"Call to {func_name}",
                    node.lineno,
                    filename,
                )
            elif func_name in ("os.system", "os.popen") or func_name.startswith("os.exec"):
                _add_finding(
                    findings,
                    "shell_exec",
                    "high",
                    f"Call to {func_name}",
                    node.lineno,
                    filename,
                )
            elif func_name.startswith("subprocess."):
                _add_finding(
                    findings,
                    "subprocess_call",
                    "high",
                    f"Call to {func_name}",
                    node.lineno,
                    filename,
                )
            elif func_name.startswith("ctypes.") and last_part in ("CDLL", "PyDLL", "WinDLL", "OleDLL", "dlopen"):
                _add_finding(
                    findings,
                    "ctypes_dlopen",
                    "high",
                    f"Call to {func_name}",
                    node.lineno,
                    filename,
                )
            elif func_name in ("exec", "eval"):
                _add_finding(
                    findings,
                    "dynamic_exec",
                    "medium",
                    f"Call to builtin {func_name}",
                    node.lineno,
                    filename,
                )

        elif isinstance(node, ast.Constant) and isinstance(node.value, str):
            val = node.value
            if not val or len(val) > 512:
                continue
            for crit in ("DexClassLoader", "InMemoryDexClassLoader", "PathClassLoader", "load_dex"):
                if crit in val:
                    _add_finding(
                        findings,
                        "dex_loader_ref",
                        "critical",
                        f"String reference to {crit}",
                        node.lineno,
                        filename,
                    )
                    break
            lower_val = val.replace("\\", "/").lower()
            if any(marker in lower_val for marker in _SENSITIVE_STRING_MARKERS) or _DB_PATH_RE.search(lower_val):
                _add_finding(
                    findings,
                    "sensitive_path",
                    "high",
                    f"References sensitive path token: {val[:80]}",
                    node.lineno,
                    filename,
                )


def _is_unsafe_zip_member(member_name):
    if "\x00" in member_name:
        return True
    normalized = member_name.replace("\\", "/")
    if normalized.startswith("/") or re.match(r"^[a-zA-Z]:", normalized):
        return True
    parts = normalized.split("/")
    return ".." in parts


def _scan_zip_plugin(path_obj, findings):
    truncated = False
    total_uncompressed = 0
    try:
        with zipfile.ZipFile(path_obj, "r") as zf:
            for info in zf.infolist():
                name = info.filename
                if _is_unsafe_zip_member(name):
                    _add_finding(
                        findings,
                        "path_traversal",
                        "critical",
                        f"Unsafe archive entry path: {name}",
                        filename=name,
                    )
                    continue

                if info.is_dir():
                    continue

                lower_name = name.lower()
                if lower_name.endswith(_DANGEROUS_ZIP_EXTS):
                    _add_finding(
                        findings,
                        "embedded_binary",
                        "high",
                        f"Embedded binary/bytecode entry: {name}",
                        filename=name,
                    )

                if info.file_size > MAX_FILE:
                    _add_finding(
                        findings,
                        "zip_member_too_large",
                        "high",
                        f"Archive entry exceeds {MAX_FILE} bytes ({info.file_size})",
                        filename=name,
                    )
                    truncated = True
                    continue

                if info.compress_size > 0 and (info.file_size / info.compress_size) > MAX_RATIO:
                    _add_finding(
                        findings,
                        "zip_bomb",
                        "critical",
                        f"Suspicious compression ratio for {name}",
                        filename=name,
                    )
                    truncated = True
                    continue

                total_uncompressed += info.file_size
                if total_uncompressed > MAX_TOTAL:
                    _add_finding(
                        findings,
                        "zip_bomb",
                        "critical",
                        f"Total uncompressed size exceeds {MAX_TOTAL} bytes",
                        filename=name,
                    )
                    truncated = True
                    break

                if lower_name.endswith(".py"):
                    with zf.open(info, "r") as member:
                        data = member.read(MAX_FILE + 1)
                    if len(data) > MAX_FILE:
                        _add_finding(
                            findings,
                            "zip_bomb",
                            "critical",
                            f"Actual uncompressed size of {name} exceeds {MAX_FILE} bytes",
                            filename=name,
                        )
                        truncated = True
                        continue
                    source = data.decode("utf-8", errors="replace")
                    _scan_ast_source(source, name, findings)
    except zipfile.BadZipFile as exc:
        _add_finding(findings, "bad_zip", "medium", f"Invalid zip archive: {exc}")
    except Exception as exc:
        _add_finding(findings, "scan_error", "low", f"Failed to scan archive: {exc}")
    return truncated


def scan_plugin_source(path):
    findings = []
    is_zip = False
    truncated = False
    path_str = str(path)
    path_obj = Path(path_str)

    if not path_obj.is_file():
        _add_finding(findings, "file_not_found", "low", f"File not found: {path_str}")
    else:
        try:
            with path_obj.open("rb") as fh:
                magic = fh.read(4)
            is_zip = magic.startswith(b"PK\x03\x04") or magic.startswith(b"PK\x05\x06") or magic.startswith(b"PK\x07\x08")
        except Exception:
            is_zip = False

        if is_zip:
            truncated = _scan_zip_plugin(path_obj, findings)
        else:
            try:
                file_size = path_obj.stat().st_size
                if file_size > MAX_FILE:
                    _add_finding(
                        findings,
                        "file_too_large",
                        "medium",
                        f"Source file exceeds {MAX_FILE} bytes ({file_size}); scanning truncated prefix",
                        filename=path_obj.name,
                    )
                    truncated = True
                with path_obj.open("rb") as fh:
                    raw = fh.read(MAX_FILE)
                source_text = raw.decode("utf-8", errors="replace")
                _scan_ast_source(source_text, path_obj.name, findings)
            except Exception as exc:
                _add_finding(findings, "scan_error", "low", f"Failed to scan source: {exc}", filename=path_obj.name)

    max_sev = "none"
    max_rank = 0
    for item in findings:
        rank = _SEVERITY_RANK.get(item.get("severity", "none"), 0)
        if rank > max_rank:
            max_rank = rank
            max_sev = item["severity"]

    return {
        "path": path_str,
        "severity": max_sev,
        "findings": findings,
        "is_zip": is_zip,
        "truncated": truncated,
    }


def scan_plugin_source_json(path):
    return json.dumps(scan_plugin_source(path), ensure_ascii=False)
