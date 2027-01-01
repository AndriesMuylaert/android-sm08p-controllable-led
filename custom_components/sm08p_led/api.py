"""Client for the SM08P LED Bridge app on the tablet."""

from __future__ import annotations

from dataclasses import dataclass

import aiohttp
from yarl import URL

TIMEOUT = aiohttp.ClientTimeout(total=5)


class LedError(Exception):
    """The tablet cannot be reached, or it reported a problem."""


class LedAuthError(LedError):
    """The access key is wrong."""


@dataclass(frozen=True)
class LedState:
    """What the tablet reports."""

    device_id: str
    version: str
    on: bool
    color: str


class LedClient:
    """Talks to one tablet."""

    def __init__(
        self, session: aiohttp.ClientSession, host: str, port: int, key: str
    ) -> None:
        """Initialise the client."""
        self._session = session
        self._url = URL.build(scheme="http", host=host, port=port, path="/api/state")
        self._headers = {"Authorization": f"Bearer {key}"}

    async def get_state(self) -> LedState:
        """Read the current state."""
        return await self._request("GET", {})

    async def set_state(
        self, *, on: bool | None = None, color: str | None = None
    ) -> LedState:
        """Change the light. Values that are None stay as they are."""
        params = {}
        if on is not None:
            params["on"] = "true" if on else "false"
        if color is not None:
            params["color"] = color
        return await self._request("POST", params)

    async def _request(self, method: str, params: dict[str, str]) -> LedState:
        try:
            async with self._session.request(
                method,
                self._url,
                params=params,
                headers=self._headers,
                timeout=TIMEOUT,
                allow_redirects=False,
            ) as response:
                if response.status == 401:
                    raise LedAuthError("Wrong access key")
                data = await response.json()
                if response.status != 200:
                    raise LedError(data.get("error", f"HTTP {response.status}"))
                state = LedState(
                    device_id=data["id"],
                    version=data["version"],
                    on=data["on"],
                    color=data["color"],
                )
                if not (
                    isinstance(state.device_id, str)
                    and state.device_id
                    and isinstance(state.version, str)
                    and isinstance(state.on, bool)
                    and isinstance(state.color, str)
                ):
                    raise LedError("The tablet sent an answer in an unknown format")
                return state
        except TimeoutError as err:
            raise LedError("The tablet did not answer in time") from err
        except (aiohttp.ClientError, AttributeError, KeyError, TypeError, ValueError) as err:
            raise LedError(f"Cannot talk to the tablet: {err}") from err
