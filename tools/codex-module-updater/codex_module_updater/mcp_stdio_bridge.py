from __future__ import annotations

import subprocess
import sys
import threading
import traceback


def _read_framed_message(stream) -> bytes | None:
    headers: dict[str, str] = {}
    while True:
        line = stream.readline()
        if not line:
            return None
        if line in (b"\r\n", b"\n"):
            break
        key, _, value = line.decode("ascii", errors="replace").partition(":")
        headers[key.lower().strip()] = value.strip()
    length = int(headers.get("content-length", "0"))
    if length <= 0:
        return b""
    return stream.read(length)


def _parent_to_child(parent_stdin, child_stdin) -> None:
    try:
        while True:
            body = _read_framed_message(parent_stdin)
            if body is None:
                return
            if not body:
                continue
            child_stdin.write(body + b"\n")
            child_stdin.flush()
    except BrokenPipeError:
        return
    except Exception:
        traceback.print_exc(file=sys.stderr)
    finally:
        try:
            child_stdin.close()
        except OSError:
            pass


def _child_to_parent(child_stdout, parent_stdout) -> None:
    try:
        while True:
            line = child_stdout.readline()
            if not line:
                return
            body = line.rstrip(b"\r\n")
            if not body:
                continue
            header = f"Content-Length: {len(body)}\r\n\r\n".encode("ascii")
            parent_stdout.write(header)
            parent_stdout.write(body)
            parent_stdout.flush()
    except Exception:
        traceback.print_exc(file=sys.stderr)


def _forward_stderr(child_stderr, parent_stderr) -> None:
    try:
        while True:
            chunk = child_stderr.read(4096)
            if not chunk:
                return
            parent_stderr.write(chunk)
            parent_stderr.flush()
    except Exception:
        traceback.print_exc(file=sys.stderr)


def main() -> int:
    if len(sys.argv) < 2:
        print("usage: mcp_stdio_bridge.py <child-command> [child-args...]", file=sys.stderr)
        return 2

    child = subprocess.Popen(
        sys.argv[1:],
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        bufsize=0,
    )
    assert child.stdin is not None
    assert child.stdout is not None
    assert child.stderr is not None

    threads = [
        threading.Thread(
            target=_parent_to_child,
            args=(sys.stdin.buffer, child.stdin),
            daemon=True,
        ),
        threading.Thread(
            target=_child_to_parent,
            args=(child.stdout, sys.stdout.buffer),
            daemon=True,
        ),
        threading.Thread(
            target=_forward_stderr,
            args=(child.stderr, sys.stderr.buffer),
            daemon=True,
        ),
    ]
    for thread in threads:
        thread.start()

    try:
        return child.wait()
    finally:
        for thread in threads:
            thread.join(timeout=1)


if __name__ == "__main__":
    raise SystemExit(main())
