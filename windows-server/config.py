"""Central configuration for the Windows server (LAN Link Companion).

Defines the fixed protocol ports, paths for the shared and captures folders,
and utilities for local IP detection and PIN generation.
"""

from __future__ import annotations

import secrets
import socket
from pathlib import Path

# Fixed protocol ports for LAN Link (synchronized with the Android client)
UDP_DISCOVERY_PORT = 50505
HTTP_WS_PORT = 50506

# Authentication parameter name (HTTP header or WebSocket query param)
AUTH_PARAM_NAME = "token"

# 6-digit numeric PIN generated at server startup
AUTH_TOKEN: str = ""

# Server folders
BASE_DIR = Path(__file__).resolve().parent
SHARED_DIR = BASE_DIR / "shared"
CAPTURES_DIR = BASE_DIR / "captures"
ASSETS_DIR = BASE_DIR / "assets"

# Screen capture settings
DEFAULT_JPEG_QUALITY = 80
DEFAULT_SCALE = 1.0
DEFAULT_FPS = 30
MIN_QUALITY = 10
MAX_QUALITY = 100
MIN_SCALE = 0.25
MAX_SCALE = 2.0
MIN_FPS = 1
MAX_FPS = 120

# Maximum size for a single upload (2 GB)
MAX_UPLOAD_SIZE = 2 * 1024 * 1024 * 1024


def generate_pin() -> str:
    """Generate a random 6-digit numeric PIN."""
    return f"{secrets.randbelow(1_000_000):06d}"


def get_local_ip() -> str:
    """Detect the local IPv4 address used to reach the LAN/Wi-Fi network."""
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("8.8.8.8", 80))
            return s.getsockname()[0]
    except OSError:
        try:
            return socket.gethostbyname(socket.gethostname())
        except socket.gaierror:
            return "127.0.0.1"


def ensure_directories() -> None:
    """Create the shared/, captures/ and assets/ folders if they do not exist."""
    SHARED_DIR.mkdir(parents=True, exist_ok=True)
    CAPTURES_DIR.mkdir(parents=True, exist_ok=True)
    ASSETS_DIR.mkdir(parents=True, exist_ok=True)
