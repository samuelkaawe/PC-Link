"""LAN Link Companion server: FastAPI, WebSocket, UDP discovery beacon, and system tray."""

from __future__ import annotations

import asyncio
import json
import logging
import os
import shutil
import socket
import threading
import time
from dataclasses import asdict
from pathlib import Path
from typing import Optional

import uvicorn
from fastapi import FastAPI, WebSocket, WebSocketDisconnect, Query, UploadFile, File, HTTPException
from fastapi.responses import FileResponse
import pystray
from PIL import Image, ImageDraw

import config
from telemetry import TelemetryCollector
from input_controller import InputController
from screen_stream import ScreenStreamer

logging.basicConfig(level=logging.INFO, format="%(asctime)s [%(levelname)s] %(name)s: %(message)s")
logger = logging.getLogger("lanlink.server")

app = FastAPI(title="LAN Link Companion Server", version="1.0.0")

SERVER_ID = socket.gethostname()
VERSION = "1.0.0"

collector = TelemetryCollector()
controller = InputController()
streamer = ScreenStreamer()
manager = ConnectionManager()

_shutdown = threading.Event()
_server_instance: Optional[uvicorn.Server] = None


class ConnectionManager:
    """Manages active WebSocket connections and per-client messaging."""

    def __init__(self) -> None:
        self._connections: dict[str, WebSocket] = {}
        self._lock = threading.Lock()

    def connect(self, client_id: str, websocket: WebSocket) -> None:
        with self._lock:
            self._connections[client_id] = websocket

    def disconnect(self, client_id: str) -> None:
        with self._lock:
            self._connections.pop(client_id, None)

    async def broadcast(self, message: dict) -> None:
        text = json.dumps(message, ensure_ascii=False)
        with self._lock:
            targets = list(self._connections.items())
        dead: list[str] = []
        for client_id, websocket in targets:
            try:
                await websocket.send_text(text)
            except Exception:
                dead.append(client_id)
        if dead:
            with self._lock:
                for client_id in dead:
                    self._connections.pop(client_id, None)

    async def send_personal(self, client_id: str, message: dict) -> bool:
        text = json.dumps(message, ensure_ascii=False)
        with self._lock:
            websocket = self._connections.get(client_id)
        if websocket is None:
            return False
        try:
            await websocket.send_text(text)
            return True
        except Exception:
            self.disconnect(client_id)
            return False


def _safe_path(base: Path, relative: str) -> Path:
    """Resolve a path inside the base folder, blocking directory traversal."""
    target = (Path(base) / relative).resolve()
    base_resolved = Path(base).resolve()
    if target != base_resolved and base_resolved not in target.parents:
        raise HTTPException(status_code=403, detail="acesso_negado")
    return target


@app.get("/")
async def root() -> dict:
    return {
        "name": "LAN Link Companion Server",
        "version": VERSION,
        "server_id": SERVER_ID,
        "ip": config.get_local_ip(),
        "port": config.HTTP_WS_PORT,
        "token": config.AUTH_TOKEN,
        "websocket_url": f"ws://{config.get_local_ip()}:{config.HTTP_WS_PORT}/ws?token={config.AUTH_TOKEN}",
    }


@app.get("/files")
async def list_files() -> dict:
    items: list[dict] = []
    for entry in sorted(config.SHARED_DIR.iterdir()):
        stat = entry.stat()
        items.append(
            {
                "name": entry.name,
                "path": str(entry.relative_to(config.SHARED_DIR)).replace("\\", "/"),
                "is_dir": entry.is_dir(),
                "size": stat.st_size if entry.is_file() else 0,
                "modified": stat.st_mtime,
            }
        )
    return {"files": items}


@app.get("/files/{file_path:path}")
async def download_file(file_path: str):
    target = _safe_path(config.SHARED_DIR, file_path)
    if not target.exists() or not target.is_file():
        raise HTTPException(status_code=404, detail="arquivo_nao_encontrado")
    return FileResponse(path=target, filename=target.name)


@app.post("/files/{file_path:path}")
async def upload_file(file_path: str, file: UploadFile = File(...)) -> dict:
    target = _safe_path(config.SHARED_DIR, file_path)
    target.parent.mkdir(parents=True, exist_ok=True)
    with target.open("wb") as buffer:
        shutil.copyfileobj(file.file, buffer)
    return {
        "status": "ok",
        "path": str(target.relative_to(config.SHARED_DIR)).replace("\\", "/"),
        "size": target.stat().st_size,
    }


@app.get("/captures")
async def list_captures() -> dict:
    items: list[dict] = []
    for entry in sorted(config.CAPTURES_DIR.iterdir()):
        stat = entry.stat()
        items.append(
            {
                "name": entry.name,
                "size": stat.st_size if entry.is_file() else 0,
                "modified": stat.st_mtime,
            }
        )
    return {"captures": items}


@app.get("/captures/{name}")
async def download_capture(name: str):
    target = _safe_path(config.CAPTURES_DIR, name)
    if not target.exists() or not target.is_file():
        raise HTTPException(status_code=404, detail="captura_nao_encontrada")
    return FileResponse(path=target, filename=target.name)


@app.websocket("/ws")
async def websocket_endpoint(websocket: WebSocket, token: Optional[str] = Query(None)):
    client_id = f"ws-{id(websocket)}"

    await websocket.accept()
    if config.AUTH_TOKEN == "" or token is None or token != config.AUTH_TOKEN:
        await websocket.send_json({"type": "auth_fail", "reason": "token_invalido"})
        await websocket.close(code=4401)
        return

    manager.connect(client_id, websocket)
    await manager.send_personal(
        client_id,
        {
            "type": "auth_ok",
            "server_id": SERVER_ID,
            "version": VERSION,
            "token": config.AUTH_TOKEN,
        },
    )

    telemetry_task: Optional[asyncio.Task] = None
    stream_task: Optional[asyncio.Task] = None

    async def telemetry_loop() -> None:
        while True:
            snapshot = collector.collect()
            await manager.send_personal(
                client_id,
                {"type": "telemetry", **asdict(snapshot)},
            )
            await asyncio.sleep(collector.interval_seconds)

    async def stream_loop() -> None:
        streamer.start()
        try:
            while True:
                frame = streamer.get_latest_frame()
                if frame is not None:
                    await manager.send_personal(client_id, frame)
                await asyncio.sleep(1.0 / max(streamer.fps, 1))
        finally:
            streamer.stop()

    try:
        while True:
            raw = await websocket.receive_text()
            try:
                message = json.loads(raw)
            except json.JSONDecodeError:
                await manager.send_personal(client_id, {"type": "error", "reason": "json_invalido"})
                continue

            message_type = message.get("type")

            if message_type == "auth":
                await manager.send_personal(
                    client_id,
                    {
                        "type": "auth_ok",
                        "server_id": SERVER_ID,
                        "version": VERSION,
                        "token": config.AUTH_TOKEN,
                    },
                )
            elif message_type == "start_telemetry":
                if telemetry_task is None or telemetry_task.done():
                    telemetry_task = asyncio.create_task(telemetry_loop())
            elif message_type == "stop_telemetry":
                if telemetry_task is not None:
                    telemetry_task.cancel()
                    telemetry_task = None
            elif message_type == "start_stream":
                quality = int(message.get("quality", config.DEFAULT_JPEG_QUALITY))
                scale = float(message.get("scale", config.DEFAULT_SCALE))
                fps = int(message.get("fps", config.DEFAULT_FPS))
                streamer.set_config(quality, scale, fps)
                if stream_task is None or stream_task.done():
                    stream_task = asyncio.create_task(stream_loop())
            elif message_type == "stop_stream":
                if stream_task is not None:
                    stream_task.cancel()
                    stream_task = None
                streamer.stop()
            elif message_type == "mouse_move":
                controller.move_mouse(
                    int(message["x"]),
                    int(message["y"]),
                    bool(message.get("absolute", True)),
                )
            elif message_type == "mouse_click":
                controller.click_mouse(
                    str(message.get("button", "left")),
                    bool(message.get("pressed", True)),
                    message.get("x"),
                    message.get("y"),
                )
            elif message_type == "mouse_scroll":
                controller.scroll_mouse(int(message.get("dx", 0)), int(message.get("dy", 0)))
            elif message_type == "key_event":
                key = str(message["key"])
                pressed = bool(message.get("pressed", True))
                modifiers = message.get("modifiers", [])
                if not isinstance(modifiers, list):
                    modifiers = []
                if pressed:
                    controller.press_key(key, modifiers)
                else:
                    controller.release_key(key)
            elif message_type == "gamepad_state":
                state = {
                    "left_thumb_x": float(message.get("left_thumb_x", 0.0)),
                    "left_thumb_y": float(message.get("left_thumb_y", 0.0)),
                    "right_thumb_x": float(message.get("right_thumb_x", 0.0)),
                    "right_thumb_y": float(message.get("right_thumb_y", 0.0)),
                    "left_trigger": float(message.get("left_trigger", 0.0)),
                    "right_trigger": float(message.get("right_trigger", 0.0)),
                    "buttons": (
                        message.get("buttons", {})
                        if isinstance(message.get("buttons"), dict)
                        else {}
                    ),
                }
                controller.update_gamepad(state)
            elif message_type == "capture_screen":
                result = streamer.capture_screenshot(
                    int(message.get("quality", config.DEFAULT_JPEG_QUALITY)),
                    float(message.get("scale", config.DEFAULT_SCALE)),
                )
                await manager.send_personal(client_id, result)
            elif message_type == "ping":
                await manager.send_personal(
                    client_id,
                    {
                        "type": "pong",
                        "client_ts": message.get("ts"),
                        "server_ts": time.time(),
                    },
                )
            else:
                await manager.send_personal(client_id, {"type": "error", "reason": "tipo_desconhecido"})
    except WebSocketDisconnect:
        logger.info("WebSocket client disconnected: %s", client_id)
    finally:
        if telemetry_task is not None:
            telemetry_task.cancel()
        if stream_task is not None:
            stream_task.cancel()
        streamer.stop()
        manager.disconnect(client_id)


def _discovery_loop() -> None:
    """Listen for UDP discovery datagrams and respond with server data."""
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    try:
        sock.bind(("0.0.0.0", config.UDP_DISCOVERY_PORT))
    except OSError as exc:
        logger.error(
            "Could not bind to UDP discovery port %d: %s",
            config.UDP_DISCOVERY_PORT,
            exc,
        )
        return
    sock.settimeout(1.0)
    logger.info("UDP discovery beacon listening on port %d", config.UDP_DISCOVERY_PORT)
    while not _shutdown.is_set():
        try:
            data, addr = sock.recvfrom(4096)
        except socket.timeout:
            continue
        except OSError:
            if _shutdown.is_set():
                break
            continue
        try:
            text = data.decode("utf-8", errors="ignore").strip()
        except Exception:
            continue
        is_discovery = False
        try:
            payload = json.loads(text)
            if isinstance(payload, dict) and payload.get("type") == "discover":
                is_discovery = True
        except json.JSONDecodeError:
            if text == "LAN_LINK_DISCOVER" or text.upper() == "DISCOVER":
                is_discovery = True
        if not is_discovery:
            continue
        response = {
            "type": "discover_response",
            "ip": config.get_local_ip(),
            "port": config.HTTP_WS_PORT,
            "token": config.AUTH_TOKEN,
            "name": SERVER_ID,
            "version": VERSION,
        }
        try:
            sock.sendto(json.dumps(response).encode("utf-8"), addr)
        except OSError as exc:
            logger.warning("Failed to respond to discovery from %s: %s", addr, exc)


def _create_tray_image() -> Image.Image:
    path = config.ASSETS_DIR / "icon.png"
    if path.exists():
        return Image.open(path)
    image = Image.new("RGB", (64, 64), "#0B0D10")
    draw = ImageDraw.Draw(image)
    draw.rectangle((16, 16, 48, 48), fill="#ED1C24")
    draw.rectangle((22, 22, 42, 42), fill="#FF5A1F")
    return image


def _tray_show_info(icon: pystray.Icon, item) -> None:
    ip = config.get_local_ip()
    icon.notify(
        f"IP: {ip}\nPIN: {config.AUTH_TOKEN}\nHTTP+WS port: {config.HTTP_WS_PORT}",
        "LAN Link Companion",
    )


def _tray_open_shared(icon: pystray.Icon, item) -> None:
    os.startfile(str(config.SHARED_DIR))


def _tray_exit(icon: pystray.Icon, item) -> None:
    _shutdown.set()
    if _server_instance is not None:
        _server_instance.should_exit = True
    icon.stop()


def _run_tray() -> None:
    image = _create_tray_image()
    menu = pystray.Menu(
        pystray.MenuItem("Abrir pasta compartilhada", _tray_open_shared),
        pystray.MenuItem("Exibir IP e PIN", _tray_show_info),
        pystray.Menu.SEPARATOR,
        pystray.MenuItem("Sair", _tray_exit),
    )
    icon = pystray.Icon("lanlink", image, "LAN Link Companion", menu)
    icon.run()


def main() -> None:
    global _server_instance
    config.ensure_directories()
    config.AUTH_TOKEN = config.generate_pin()

    logger.info("=" * 60)
    logger.info("LAN Link Companion Server started")
    logger.info("Server: %s", SERVER_ID)
    logger.info("Local IP: %s", config.get_local_ip())
    logger.info("HTTP + WebSocket: %d", config.HTTP_WS_PORT)
    logger.info("UDP discovery: %d", config.UDP_DISCOVERY_PORT)
    logger.info("Authentication PIN: %s", config.AUTH_TOKEN)
    logger.info("Shared folder: %s", config.SHARED_DIR)
    logger.info("Captures folder: %s", config.CAPTURES_DIR)
    logger.info("=" * 60)

    uvicorn_config = uvicorn.Config(
        app, host="0.0.0.0", port=config.HTTP_WS_PORT, log_level="warning"
    )
    _server_instance = uvicorn.Server(uvicorn_config)
    server_thread = threading.Thread(
        target=_server_instance.run, daemon=True, name="uvicorn"
    )
    server_thread.start()

    discovery_thread = threading.Thread(
        target=_discovery_loop, daemon=True, name="udp-discovery"
    )
    discovery_thread.start()

    _run_tray()

    _shutdown.set()
    if _server_instance is not None:
        _server_instance.should_exit = True
    server_thread.join(timeout=5.0)
    discovery_thread.join(timeout=5.0)
    streamer.stop()
    logger.info("Server shut down.")


if __name__ == "__main__":
    main()
