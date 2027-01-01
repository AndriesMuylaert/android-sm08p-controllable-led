"""Setup screens: IP address, port and access key."""

from __future__ import annotations

from collections.abc import Mapping
from typing import Any

import voluptuous as vol

from homeassistant.config_entries import ConfigEntry, ConfigFlow, ConfigFlowResult
from homeassistant.const import CONF_API_KEY, CONF_HOST, CONF_PORT
from homeassistant.helpers.aiohttp_client import async_get_clientsession
import homeassistant.helpers.config_validation as cv
from homeassistant.helpers.selector import (
    TextSelector,
    TextSelectorConfig,
    TextSelectorType,
)

from .api import LedAuthError, LedClient, LedError, LedState
from .const import DEFAULT_PORT, DOMAIN

# The access key is a secret, so the forms hide it like a password.
KEY_SELECTOR = TextSelector(TextSelectorConfig(type=TextSelectorType.PASSWORD))

SCHEMA = vol.Schema(
    {
        vol.Required(CONF_HOST): cv.string,
        vol.Required(CONF_PORT, default=DEFAULT_PORT): cv.port,
        vol.Required(CONF_API_KEY): KEY_SELECTOR,
    }
)
# When changing the connection, an empty key keeps the stored one, so the
# stored key is never sent back to the browser.
RECONFIGURE_SCHEMA = vol.Schema(
    {
        vol.Required(CONF_HOST): cv.string,
        vol.Required(CONF_PORT, default=DEFAULT_PORT): cv.port,
        vol.Optional(CONF_API_KEY): KEY_SELECTOR,
    }
)
KEY_SCHEMA = vol.Schema({vol.Required(CONF_API_KEY): KEY_SELECTOR})


class LedConfigFlow(ConfigFlow, domain=DOMAIN):
    """Handle adding a tablet and changing its settings."""

    VERSION = 1

    async def _check(
        self, data: dict[str, Any], errors: dict[str, str]
    ) -> LedState | None:
        """Try the settings. Fills errors when they do not work."""
        data[CONF_HOST] = data[CONF_HOST].strip()
        data[CONF_API_KEY] = data[CONF_API_KEY].strip().upper()
        try:
            client = LedClient(
                async_get_clientsession(self.hass),
                data[CONF_HOST],
                data[CONF_PORT],
                data[CONF_API_KEY],
            )
        except ValueError:
            errors[CONF_HOST] = "invalid_host"
            return None
        try:
            return await client.get_state()
        except LedAuthError:
            errors[CONF_API_KEY] = "invalid_auth"
        except LedError:
            errors["base"] = "cannot_connect"
        return None

    async def async_step_user(
        self, user_input: dict[str, Any] | None = None
    ) -> ConfigFlowResult:
        """Add a tablet."""
        errors: dict[str, str] = {}
        if user_input is not None and (state := await self._check(user_input, errors)):
            await self.async_set_unique_id(state.device_id)
            self._abort_if_unique_id_configured(updates=user_input)
            return self.async_create_entry(title="SM08P tablet", data=user_input)
        return self.async_show_form(
            step_id="user",
            data_schema=self.add_suggested_values_to_schema(SCHEMA, user_input),
            errors=errors,
        )

    async def async_step_reconfigure(
        self, user_input: dict[str, Any] | None = None
    ) -> ConfigFlowResult:
        """Change the IP address, port or key of a tablet."""
        entry = self._get_reconfigure_entry()
        return await self._update_entry(
            "reconfigure", RECONFIGURE_SCHEMA, entry, user_input
        )

    async def async_step_reauth(
        self, entry_data: Mapping[str, Any]
    ) -> ConfigFlowResult:
        """Start here when the tablet refuses the key."""
        return await self.async_step_reauth_confirm()

    async def async_step_reauth_confirm(
        self, user_input: dict[str, Any] | None = None
    ) -> ConfigFlowResult:
        """Ask for the new key."""
        entry = self._get_reauth_entry()
        return await self._update_entry("reauth_confirm", KEY_SCHEMA, entry, user_input)

    async def _update_entry(
        self,
        step_id: str,
        schema: vol.Schema,
        entry: ConfigEntry,
        user_input: dict[str, Any] | None,
    ) -> ConfigFlowResult:
        errors: dict[str, str] = {}
        if user_input is not None:
            if not user_input.get(CONF_API_KEY, "").strip():
                user_input.pop(CONF_API_KEY, None)
            data = {**entry.data, **user_input}
            if state := await self._check(data, errors):
                await self.async_set_unique_id(state.device_id)
                # Reinstalling the app gives the tablet a new id, so after a
                # reinstall the user removes and adds the tablet again.
                self._abort_if_unique_id_mismatch(reason="wrong_device")
                return self.async_update_reload_and_abort(entry, data=data)
        return self.async_show_form(
            step_id=step_id,
            data_schema=self.add_suggested_values_to_schema(
                schema,
                {
                    key: value
                    for key, value in (user_input or entry.data).items()
                    if key != CONF_API_KEY
                },
            ),
            errors=errors,
        )
