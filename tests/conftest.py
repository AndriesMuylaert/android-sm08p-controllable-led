"""Runs the Android app's real server code, so both sides are tested together."""

from __future__ import annotations

from collections.abc import Iterator
from dataclasses import dataclass
from pathlib import Path
import socket
import subprocess

import pytest

ROOT = Path(__file__).parents[1]
JAVA = ROOT / "android-app/app/src/main/java/be/sm08p/ledbridge"
CHANNELS = ("adwred", "adwgreen", "adwblue")


@dataclass
class Tablet:
    """A pretend tablet with files in place of the LED hardware."""

    classes: Path
    folder: Path
    port: int
    process: subprocess.Popen | None = None

    def start(self) -> None:
        """Start the app's server."""
        self.process = subprocess.Popen(
            ["java", "-cp", self.classes, "TestServer", str(self.port), self.folder],
            stdin=subprocess.PIPE,
            stdout=subprocess.PIPE,
        )
        assert self.process.stdout.readline().strip() == b"ready"

    def stop(self) -> None:
        """Stop the app's server."""
        if self.process:
            self.process.kill()
            self.process.wait()
            self.process.stdin.close()
            self.process.stdout.close()
            self.process = None

    @property
    def connection(self) -> str:
        """What the app shows: connected or waiting."""
        self.process.stdin.write(b"?")
        self.process.stdin.flush()
        return self.process.stdout.readline().decode().strip()

    @property
    def leds(self) -> str:
        """What was written to red, green and blue: o is on, c is off."""
        return "".join((self.folder / name).read_text() for name in CHANNELS)


def free_port() -> int:
    """Return a port nobody uses."""
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


@pytest.fixture(scope="session")
def java_classes(tmp_path_factory: pytest.TempPathFactory) -> Path:
    """Compile the parts of the app that do not need Android."""
    out = tmp_path_factory.mktemp("classes")
    sources = [JAVA / f"{name}.java" for name in ("LedColor", "LedController", "ApiServer")]
    subprocess.run(
        ["javac", "-d", out, *sources, ROOT / "tests/java/TestServer.java"], check=True
    )
    return out


@pytest.fixture(autouse=True)
def _allow_integration(enable_custom_integrations, socket_enabled) -> None:
    """Load this integration and allow connections to this computer."""


@pytest.fixture
def tablet(java_classes: Path, tmp_path: Path) -> Iterator[Tablet]:
    """A tablet on which the app is running."""
    for name in CHANNELS:
        (tmp_path / name).touch()
    tablet = Tablet(java_classes, tmp_path, free_port())
    tablet.start()
    yield tablet
    tablet.stop()
