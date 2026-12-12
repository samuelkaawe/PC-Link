"""System telemetry: CPU, RAM, disk, network, and GPU (WMI with fallback)."""

from __future__ import annotations

import time
import threading
import subprocess
from dataclasses import dataclass, asdict
from typing import Optional

import psutil


@dataclass
class TelemetrySnapshot:
    ts: float
    cpu_percent: float
    ram_used_gb: float
    ram_total_gb: float
    ram_percent: float
    disk_percent: float
    disk_used_gb: float
    disk_total_gb: float
    net_sent_mbps: float
    net_recv_mbps: float
    gpu_load: Optional[float]
    gpu_temp_c: Optional[float]


class TelemetryCollector:
    """Collects system metrics from Windows at periodic intervals."""

    def __init__(self, interval_seconds: float = 1.0) -> None:
        self.interval_seconds = max(0.5, float(interval_seconds))
        self._net = psutil.net_io_counters()
        self._time = time.monotonic()
        self._lock = threading.Lock()
        self._latest: Optional[TelemetrySnapshot] = None
        self._wmi_available = self._probe_wmi()
        # Warm up the CPU counter to avoid 0.0 on the first real reading.
        psutil.cpu_percent(interval=None)

    def _probe_wmi(self) -> bool:
        """Check whether the wmi module is installed for GPU readings."""
        try:
            import wmi  # type: ignore[import-not-found]
            return True
        except ImportError:
            return False

    def _read_gpu_wmi(self) -> tuple[Optional[float], Optional[float]]:
        """Read GPU load and temperature via WMI."""
        try:
            import wmi  # type: ignore[import-not-found]
            computer = wmi.WMI()
            load: Optional[float] = None
            for controller in computer.Win32_VideoController():
                if controller.LoadPercentage is not None:
                    load = float(controller.LoadPercentage)
                break
            temperature: Optional[float] = None
            for zone in computer.MSAcpi_ThermalZoneTemperature():
                if zone.CurrentTemperature is not None:
                    kelvin = zone.CurrentTemperature / 10.0
                    temperature = kelvin - 273.15
                    break
            return load, temperature
        except Exception:
            return None, None

    def _read_gpu_wmic(self) -> tuple[Optional[float], Optional[float]]:
        """Read GPU load via wmic as a fallback when WMI is unavailable."""
        try:
            result = subprocess.run(
                [
                    "wmic",
                    "path",
                    "Win32_VideoController",
                    "get",
                    "LoadPercentage",
                    "/format:value",
                ],
                capture_output=True,
                text=True,
                timeout=5,
            )
            load: Optional[float] = None
            for line in result.stdout.splitlines():
                line = line.strip()
                if line.startswith("LoadPercentage="):
                    value = line.split("=", 1)[1].strip()
                    if value.isdigit():
                        load = float(value)
                    break
            return load, None
        except Exception:
            return None, None

    def _read_gpu(self) -> tuple[Optional[float], Optional[float]]:
        if self._wmi_available:
            load, temperature = self._read_gpu_wmi()
            if load is not None:
                return load, temperature
        return self._read_gpu_wmic()

    def collect(self) -> TelemetrySnapshot:
        """Capture a snapshot of system metrics."""
        now = time.monotonic()
        cpu_percent = float(psutil.cpu_percent(interval=None))

        memory = psutil.virtual_memory()
        ram_used_gb = memory.used / (1024 ** 3)
        ram_total_gb = memory.total / (1024 ** 3)
        ram_percent = float(memory.percent)

        disk = psutil.disk_usage("C:\\")
        disk_used_gb = disk.used / (1024 ** 3)
        disk_total_gb = disk.total / (1024 ** 3)
        disk_percent = float(disk.percent)

        network = psutil.net_io_counters()
        elapsed = now - self._time
        if elapsed > 0:
            net_sent_mbps = (network.bytes_sent - self._net.bytes_sent) / elapsed / (1024 ** 2)
            net_recv_mbps = (network.bytes_recv - self._net.bytes_recv) / elapsed / (1024 ** 2)
        else:
            net_sent_mbps = 0.0
            net_recv_mbps = 0.0
        self._net = network
        self._time = now

        gpu_load, gpu_temp = self._read_gpu()

        snapshot = TelemetrySnapshot(
            ts=time.time(),
            cpu_percent=round(cpu_percent, 1),
            ram_used_gb=round(ram_used_gb, 2),
            ram_total_gb=round(ram_total_gb, 2),
            ram_percent=round(ram_percent, 1),
            disk_percent=round(disk_percent, 1),
            disk_used_gb=round(disk_used_gb, 2),
            disk_total_gb=round(disk_total_gb, 2),
            net_sent_mbps=round(max(net_sent_mbps, 0.0), 2),
            net_recv_mbps=round(max(net_recv_mbps, 0.0), 2),
            gpu_load=round(gpu_load, 1) if gpu_load is not None else None,
            gpu_temp_c=round(gpu_temp, 1) if gpu_temp is not None else None,
        )

        with self._lock:
            self._latest = snapshot
        return snapshot

    def get_latest(self) -> Optional[TelemetrySnapshot]:
        with self._lock:
            return self._latest
