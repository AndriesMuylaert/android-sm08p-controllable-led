"""The light bar as a list of the exact colours it can show."""

from homeassistant.components.select import SelectEntity
from homeassistant.core import HomeAssistant
from homeassistant.helpers.entity_platform import AddConfigEntryEntitiesCallback

from .coordinator import LedConfigEntry, LedCoordinator
from .entity import LedEntity
from .light import COLORS

PARALLEL_UPDATES = 1
OFF = "off"


async def async_setup_entry(
    hass: HomeAssistant,
    entry: LedConfigEntry,
    async_add_entities: AddConfigEntryEntitiesCallback,
) -> None:
    """Add the colour list."""
    async_add_entities([LedColorSelect(entry.runtime_data)])


class LedColorSelect(LedEntity, SelectEntity):
    """Pick off or one of the seven colours."""

    _attr_options = [OFF, *COLORS]

    def __init__(self, coordinator: LedCoordinator) -> None:
        """Initialise the list."""
        super().__init__(coordinator, "color")

    @property
    def current_option(self) -> str | None:
        """Return what the light bar shows now, or None for an unknown colour."""
        data = self.coordinator.data
        if not data.on:
            return OFF
        return data.color if data.color in COLORS else None

    async def async_select_option(self, option: str) -> None:
        """Switch the light bar."""
        if option == OFF:
            await self.coordinator.async_set(on=False)
        else:
            await self.coordinator.async_set(on=True, color=option)
