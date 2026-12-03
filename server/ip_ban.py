from __future__ import annotations

import json
import threading
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Mapping, Optional


def extract_client_ip(headers: Mapping[str, str], client_host: Optional[str]) -> str:
    cf_ip = headers.get("cf-connecting-ip")
    if cf_ip:
        return cf_ip.strip()
    xff = headers.get("x-forwarded-for")
    if xff:
        return xff.split(",")[0].strip()
    return (client_host or "unknown").strip()


def is_local_direct(headers: Mapping[str, str], client_host: Optional[str]) -> bool:
    if headers.get("cf-connecting-ip") or headers.get("x-forwarded-for"):
        return False
    return (client_host or "").strip() in ("127.0.0.1", "::1", "localhost")


class IpBanManager:
    def __init__(self, data_dir: Path, max_failures_per_day: int = 3) -> None:
        self._file = data_dir / "ip_bans.json"
        self._max_failures = max_failures_per_day
        self._lock = threading.Lock()
        self._failures: dict[str, list[str]] = {}
        self._banned: dict[str, dict[str, str]] = {}
        self._load()

    def _load(self) -> None:
        if not self._file.exists():
            return
        try:
            raw = json.loads(self._file.read_text(encoding="utf-8"))
            self._failures = dict(raw.get("failures", {}))
            self._banned = dict(raw.get("banned", {}))
        except Exception:
            self._failures = {}
            self._banned = {}

    def _save(self) -> None:
        self._file.parent.mkdir(parents=True, exist_ok=True)
        payload = {"failures": self._failures, "banned": self._banned}
        self._file.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")

    def is_banned(self, ip: str) -> bool:
        with self._lock:
            return ip in self._banned

    def record_auth_failure(self, ip: str) -> tuple[bool, int]:
        if ip in ("", "unknown", "127.0.0.1", "::1", "localhost"):
            return False, 0
        now = datetime.now(timezone.utc)
        cutoff = now - timedelta(hours=24)
        with self._lock:
            if ip in self._banned:
                return True, self._max_failures
            kept: list[str] = []
            for ts in self._failures.get(ip, []):
                try:
                    dt = datetime.fromisoformat(ts)
                    if dt >= cutoff:
                        kept.append(ts)
                except Exception:
                    continue
            kept.append(now.isoformat())
            self._failures[ip] = kept
            count = len(kept)
            now_banned = count >= self._max_failures
            if now_banned:
                self._banned[ip] = {
                    "banned_at": now.isoformat(),
                    "reason": f"Exceeded {self._max_failures} failed auth attempts within 24 hours",
                }
            self._save()
            return now_banned, count

    def unlock(self, ip: Optional[str] = None, unlock_all: bool = False) -> list[str]:
        with self._lock:
            unlocked: list[str] = []
            if unlock_all:
                unlocked = list(self._banned.keys())
                self._banned.clear()
                self._failures.clear()
            elif ip:
                if ip in self._banned:
                    del self._banned[ip]
                    unlocked.append(ip)
                self._failures.pop(ip, None)
            self._save()
            return unlocked

    def list_state(self) -> dict[str, Any]:
        with self._lock:
            return {
                "max_failures_per_day": self._max_failures,
                "banned": dict(self._banned),
                "failures": {k: len(v) for k, v in self._failures.items()},
            }
