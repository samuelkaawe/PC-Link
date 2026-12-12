"""Low-latency screen capture with mss and quality, scale, and FPS control."""

from __future__ import annotations

import base64
import io
import logging
import threading
import time
from dataclasses import dataclass
from typing import Optional

import mss
from PIL import Image

logger = logging.getLogger("lanlink.screen")


@dataclass
class StreamConfig:
    quality: int = 80
    scale: float = 1.0
    fps: int = 30


class ScreenStreamer:
    """Captures screen frames and encodes them as JPEG base64 for WebSocket."""

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._running = False
        self._thread: Optional[threading.Thread] = None
        self._config = StreamConfig()
        self._sct = mss.mss()
        self._last_frame_b64: Optional[str] = None
        self._last_frame_ts: float = 0.0
        self._last_frame_size: tuple[int, int] = (0, 0)
        self._seq: int = 0

    @property
    def fps(self) -> int:
        with self._lock:
            return self._config.fps

    def set_config(self, quality: int, scale: float, fps: int) -> None:
        with self._lock:
            self._config.quality = max(10, min(100, int(quality)))
            self._config.scale = max(0.25, min(2.0, float(scale)))
            self._config.fps = max(1, min(120, int(fps)))

    def start(self) -> None:
        with self._lock:
            if self._running:
                return
            self._running = True
        self._thread = threading.Thread(target=self._loop, daemon=True, name="screen-stream")
        self._thread.start()

    def stop(self) -> None:
        with self._lock:
            self._running = False
        thread = self._thread
        if thread is not None:
            thread.join(timeout=3.0)
            self._thread = None

    def _loop(self) -> None:
        while True:
            with self._lock:
                running = self._running
                config = self._config
            if not running:
                break
            start = time.monotonic()
            try:
                self._capture_frame(config)
            except Exception:
                logger.warning("Failed to capture a screen frame")
            elapsed = time.monotonic() - start
            interval = 1.0 / max(config.fps, 1)
            time.sleep(max(0.0, interval - elapsed))

    def _capture_frame(self, config: StreamConfig) -> None:
        monitor = self._sct.monitors[0]
        raw = self._sct.grab(monitor)
        image = Image.frombytes("RGB", raw.size, raw.rgb)
        if config.scale != 1.0:
            size = (max(1, int(image.width * config.scale)), max(1, int(image.height * config.scale)))
            image = image.resize(size, Image.LANCZOS)
        buffer = io.BytesIO()
        image.save(buffer, format="JPEG", quality=config.quality, optimize=True)
        b64 = base64.b64encode(buffer.getvalue()).decode("ascii")
        with self._lock:
            self._seq += 1
            self._last_frame_b64 = b64
            self._last_frame_ts = time.time()
            self._last_frame_size = (image.width, image.height)

    def capture_screenshot(self, quality: int = 80, scale: float = 1.0) -> dict:
        """Capture an on-demand screenshot and return metadata + base64 image."""
        quality = max(10, min(100, int(quality)))
        scale = max(0.25, min(2.0, float(scale)))
        raw = self._sct.grab(self._sct.monitors[0])
        image = Image.frombytes("RGB", raw.size, raw.rgb)
        if scale != 1.0:
            size = (max(1, int(image.width * scale)), max(1, int(image.height * scale)))
            image = image.resize(size, Image.LANCZOS)
        buffer = io.BytesIO()
        image.save(buffer, format="JPEG", quality=quality, optimize=True)
        b64 = base64.b64encode(buffer.getvalue()).decode("ascii")
        with self._lock:
            self._seq += 1
            seq = self._seq
        return {
            "type": "capture_screen_result",
            "ts": time.time(),
            "jpeg_base64": b64,
            "width": image.width,
            "height": image.height,
            "quality": quality,
            "scale": scale,
            "seq": seq,
        }

    def get_latest_frame(self) -> Optional[dict]:
        with self._lock:
            if self._last_frame_b64 is None:
                return None
            width, height = self._last_frame_size
            return {
                "type": "screen_frame",
                "ts": self._last_frame_ts,
                "jpeg_base64": self._last_frame_b64,
                "width": width,
                "height": height,
                "quality": self._config.quality,
                "scale": self._config.scale,
                "seq": self._seq,
            }
