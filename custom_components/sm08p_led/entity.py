"""Shared parts of the entities."""

from homeassistant.helpers.device_registry import DeviceInfo
from homeassistant.helpers.update_coordinator import CoordinatorEntity

from .const import DOMAIN
from .coordinator import LedCoordinator


class LedEntity(CoordinatorEntity[LedCoordinator]):
    """Base for everything that belongs to the tablet."""

    _attr_has_entity_name = True

    def __init__(self, coordinator: LedCoordinator, key: str) -> None:
        """Link the entity to its tablet."""
        super().__init__(coordinator)
        device_id = coordinator.data.device_id
        self._attr_translation_key = key
        self._attr_unique_id = f"{device_id}_{key}"
        self._attr_device_info = DeviceInfo(
            identifiers={(DOMAIN, device_id)},
            name=coordinator.config_entry.title,
            model="SM08P",
            sw_version=coordinator.data.version,
        )
