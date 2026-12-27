"""Control the LED light bar of an SM08P Android tablet."""

from homeassistant.const import Platform
from homeassistant.core import HomeAssistant

from .coordinator import LedConfigEntry, LedCoordinator

PLATFORMS = [Platform.LIGHT, Platform.SELECT]


async def async_setup_entry(hass: HomeAssistant, entry: LedConfigEntry) -> bool:
    """Set up one tablet."""
    coordinator = LedCoordinator(hass, entry)
    await coordinator.async_config_entry_first_refresh()
    entry.runtime_data = coordinator
    await hass.config_entries.async_forward_entry_setups(entry, PLATFORMS)
    return True


async def async_unload_entry(hass: HomeAssistant, entry: LedConfigEntry) -> bool:
    """Remove one tablet."""
    return await hass.config_entries.async_unload_platforms(entry, PLATFORMS)
