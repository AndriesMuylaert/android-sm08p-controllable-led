"""The light bar as a colour light."""

from __future__ import annotations

import math
from typing import Any

from homeassistant.components.light import ATTR_HS_COLOR, ColorMode, LightEntity
from homeassistant.core import HomeAssistant
from homeassistant.helpers.entity_platform import AddConfigEntryEntitiesCallback

from .coordinator import LedConfigEntry, LedCoordinator
from .entity import LedEntity

PARALLEL_UPDATES = 1

# Hue and saturation of the seven colours the hardware can show.
COLORS: dict[str, tuple[float, float]] = {
    "red": (0, 100),
    "yellow": (60, 100),
    "green": (120, 100),
    "cyan": (180, 100),
    "blue": (240, 100),
    "magenta": (300, 100),
    "white": (0, 0),
}


def nearest_color(hue: float, saturation: float) -> str:
    """Return the hardware colour closest to a point on the colour wheel."""

    def distance(color: str) -> float:
        other_hue, other_saturation = COLORS[color]
        angle = math.radians(hue - other_hue)
        return (
            saturation**2
            + other_saturation**2
            - 2 * saturation * other_saturation * math.cos(angle)
        )

    return min(COLORS, key=distance)


async def async_setup_entry(
    hass: HomeAssistant,
    entry: LedConfigEntry,
    async_add_entities: AddConfigEntryEntitiesCallback,
) -> None:
    """Add the light."""
    async_add_entities([LedLight(entry.runtime_data)])


class LedLight(LedEntity, LightEntity):
    """The light bar. Each colour channel is on or off, so there is no dimming."""

    _attr_color_mode = ColorMode.HS
    _attr_supported_color_modes = {ColorMode.HS}
    # Colour lights always have a brightness in Home Assistant. Ours never changes.
    _attr_brightness = 255

    def __init__(self, coordinator: LedCoordinator) -> None:
        """Initialise the light."""
        super().__init__(coordinator, "light_bar")

    @property
    def is_on(self) -> bool:
        """Return whether the light is on."""
        return self.coordinator.data.on

    @property
    def hs_color(self) -> tuple[float, float] | None:
        """Return the colour the tablet really shows."""
        return COLORS.get(self.coordinator.data.color)

    async def async_turn_on(self, **kwargs: Any) -> None:
        """Turn on, in the nearest possible colour if one was asked for."""
        color = None
        if ATTR_HS_COLOR in kwargs:
            color = nearest_color(*kwargs[ATTR_HS_COLOR])
        await self.coordinator.async_set(on=True, color=color)

    async def async_turn_off(self, **kwargs: Any) -> None:
        """Turn off. The tablet remembers the colour."""
        await self.coordinator.async_set(on=False)
