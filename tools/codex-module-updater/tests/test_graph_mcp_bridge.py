from __future__ import annotations

import json
import queue
import subprocess
import sys
import threading
import time
from pathlib import Path

from codex_module_updater.graph_mcp_bridge import (
    unwrap_graph_bridge_command,
    wrap_graph_bridge_command,
)
from codex_module_updater.paths import ManagedPaths


def _pump(stream, sink: "queue.Queue[bytes]") -> None:
    while True:
        chunk = stream.read(1)
        if not chunk:
            return
        sink.put(chunk)


def _drain(sink: "queue.Queue[bytes]") -> str:
    chunks: list[bytes] = []
    while not sink.empty():
        chunks.append(sink.get())
    return b"".join(chunks).decode("utf-8", errors="replace")


def test_bridge_translates_framed_initialize(tmp_path: Path) -> None:
    repo_root = Path(__file__).resolve().parents[1]
    bridge_path = repo_root / "codex_module_updater" / "mcp_stdio_bridge.py"
    assert bridge_path.exists()

    fake_server = tmp_path / "fake_line_mcp.py"
    fake_server.write_text(
        """
import json
import sys

for line in sys.stdin:
    message = json.loads(line)
    if message.get("method") != "initialize":
        continue
    response = {
        "jsonrpc": "2.0",
        "id": message["id"],
        "result": {
            "protocolVersion": "2024-11-05",
            "capabilities": {"tools": {}},
            "serverInfo": {"name": "fake-line-server", "version": "0.0.1"},
        },
    }
    sys.stdout.write(json.dumps(response) + "\\n")
    sys.stdout.flush()
""".strip(),
        encoding="utf-8",
    )

    proc = subprocess.Popen(
        [sys.executable, str(bridge_path), sys.executable, str(fake_server)],
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        bufsize=0,
    )
    stdout_queue: queue.Queue[bytes] = queue.Queue()
    stderr_queue: queue.Queue[bytes] = queue.Queue()
    threading.Thread(target=_pump, args=(proc.stdout, stdout_queue), daemon=True).start()
    threading.Thread(target=_pump, args=(proc.stderr, stderr_queue), daemon=True).start()

    body = json.dumps(
        {
            "jsonrpc": "2.0",
            "id": 1,
            "method": "initialize",
            "params": {
                "protocolVersion": "2024-11-05",
                "capabilities": {},
                "clientInfo": {"name": "pytest", "version": "0.0.0"},
            },
        }
    )
    framed = f"Content-Length: {len(body.encode('utf-8'))}\r\n\r\n{body}".encode("utf-8")
    assert proc.stdin is not None
    proc.stdin.write(framed)
    proc.stdin.flush()
    time.sleep(2)

    stdout_text = _drain(stdout_queue)
    stderr_text = _drain(stderr_queue)

    proc.terminate()
    proc.wait(timeout=5)

    assert "Content-Length:" in stdout_text
    assert '"protocolVersion":"2024-11-05"' in stdout_text.replace(" ", "")
    assert proc.returncode is not None
    assert "Traceback" not in stderr_text


def test_wrap_graph_bridge_command_uses_bridge_script_and_python_executable() -> None:
    repo_root = Path(__file__).resolve().parents[1]
    expected_bridge = repo_root / "codex_module_updater" / "mcp_stdio_bridge.py"
    paths = ManagedPaths.from_codex_home(Path(r"C:\Users\roggie\.codex"))

    command, args = wrap_graph_bridge_command(
        command=r"C:\tools\uvx.exe",
        args=["--python", "3.13", "better-code-review-graph==3.8.0"],
        paths=paths,
        python_command=r"C:\Python314\python.exe",
    )

    assert command == r"C:\Python314\python.exe"
    assert args[0].endswith(str(expected_bridge.name))
    assert args[1] == r"C:\tools\uvx.exe"
    assert args[2:] == ["--python", "3.13", "better-code-review-graph==3.8.0"]


def test_unwrap_graph_bridge_command_returns_real_child_command() -> None:
    command, args = unwrap_graph_bridge_command(
        command=r"C:\Python314\python.exe",
        args=[
            r"C:\repo\tools\codex-module-updater\codex_module_updater\mcp_stdio_bridge.py",
            r"C:\tools\uvx.exe",
            "--python",
            "3.13",
            "better-code-review-graph==3.8.0",
        ],
    )

    assert command == r"C:\tools\uvx.exe"
    assert args == ["--python", "3.13", "better-code-review-graph==3.8.0"]
