"""Keeps the state of one tablet up to date."""

from __future__ import annotations

import logging

from homeassistant.config_entries import ConfigEntry
from homeassistant.const import CONF_API_KEY, CONF_HOST, CONF_PORT
from homeassistant.core import HomeAssistant
from homeassistant.exceptions import ConfigEntryAuthFailed, HomeAssistantError
from homeassistant.helpers.aiohttp_client import async_get_clientsession
from homeassistant.helpers.update_coordinator import DataUpdateCoordinator, UpdateFailed

from .api import LedAuthError, LedClient, LedError, LedState
from .const import DOMAIN, SCAN_INTERVAL

_LOGGER = logging.getLogger(__name__)

type LedConfigEntry = ConfigEntry[LedCoordinator]


class LedCoordinator(DataUpdateCoordinator[LedState]):
    """Polls the tablet and sends changes to it."""

    config_entry: LedConfigEntry

    def __init__(self, hass: HomeAssistant, entry: LedConfigEntry) -> None:
        """Initialise the coordinator."""
        super().__init__(
            hass,
            _LOGGER,
            config_entry=entry,
            name=DOMAIN,
            update_interval=SCAN_INTERVAL,
        )
        self._client = LedClient(
            async_get_clientsession(hass),
            entry.data[CONF_HOST],
            entry.data[CONF_PORT],
            entry.data[CONF_API_KEY],
        )

    async def _async_update_data(self) -> LedState:
        try:
            return await self._client.get_state()
        except LedAuthError as err:
            raise ConfigEntryAuthFailed(str(err)) from err
        except LedError as err:
            raise UpdateFailed(str(err)) from err

    async def async_set(self, *, on: bool, color: str | None = None) -> None:
        """Change the light and show the new state straight away."""
        try:
            state = await self._client.set_state(on=on, color=color)
        except LedError as err:
            raise HomeAssistantError(f"SM08P LED: {err}") from err
        self.async_set_updated_data(state)
