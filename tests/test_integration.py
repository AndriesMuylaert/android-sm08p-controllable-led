"""Tests for the integration and the app's API."""

import asyncio

import aiohttp
from conftest import Tablet, free_port
from homeassistant.config_entries import ConfigEntryState
from homeassistant.core import HomeAssistant
from homeassistant.exceptions import HomeAssistantError
from homeassistant.helpers.selector import TextSelector, TextSelectorType
import pytest
from pytest_homeassistant_custom_component.common import MockConfigEntry

from custom_components.sm08p_led.const import DOMAIN
from custom_components.sm08p_led.light import nearest_color

LIGHT = "light.sm08p_tablet_light_bar"
SELECT = "select.sm08p_tablet_light_bar_color"
KEY = "ABCD2345"


async def add_tablet(hass: HomeAssistant, port: int, host="127.0.0.1", key=KEY):
    """Go through the setup screen."""
    result = await hass.config_entries.flow.async_init(DOMAIN, context={"source": "user"})
    result = await hass.config_entries.flow.async_configure(
        result["flow_id"], {"host": host, "port": port, "api_key": key}
    )
    await hass.async_block_till_done()
    return result


async def call(hass: HomeAssistant, domain: str, service: str, entity: str, **data):
    """Call an action."""
    await hass.services.async_call(
        domain, service, {"entity_id": entity, **data}, blocking=True
    )


async def test_light(hass: HomeAssistant, tablet: Tablet) -> None:
    """The light shows the nearest colour, keeps it when off, and cannot dim."""
    # Spaces and lower case are forgiven.
    result = await add_tablet(hass, tablet.port, host=" 127.0.0.1", key="abcd2345 ")
    assert result["type"] == "create_entry"
    assert hass.states.get(LIGHT).state == "off"

    await call(hass, "light", "turn_on", LIGHT, rgb_color=[250, 20, 10])
    assert tablet.leds == "occ"
    assert hass.states.get(LIGHT).attributes["rgb_color"] == (255, 0, 0)

    await call(hass, "light", "turn_on", LIGHT, brightness=40)
    assert tablet.leds == "occ"
    assert hass.states.get(LIGHT).attributes["brightness"] == 255

    await call(hass, "light", "turn_off", LIGHT)
    assert tablet.leds == "ccc"
    await call(hass, "light", "turn_on", LIGHT)
    assert tablet.leds == "occ"


async def test_select(hass: HomeAssistant, tablet: Tablet) -> None:
    """Every option drives the right channels."""
    await add_tablet(hass, tablet.port)
    expected = {
        "red": "occ",
        "yellow": "ooc",
        "green": "coc",
        "cyan": "coo",
        "blue": "cco",
        "magenta": "oco",
        "white": "ooo",
        "off": "ccc",
    }
    assert set(hass.states.get(SELECT).attributes["options"]) == set(expected)
    for option, leds in expected.items():
        await call(hass, "select", "select_option", SELECT, option=option)
        assert tablet.leds == leds
        assert hass.states.get(SELECT).state == option


async def test_connection_status(hass: HomeAssistant, tablet: Tablet) -> None:
    """The app shows connected for Home Assistant only, and only with the right key."""
    async with aiohttp.ClientSession() as session:
        url = f"http://127.0.0.1:{tablet.port}/api/state"
        async with session.get(url, headers={"Authorization": f"Bearer {KEY}"}) as reply:
            assert reply.status == 200
    assert tablet.connection == "waiting"
    await add_tablet(hass, tablet.port, key="WRONG")
    assert tablet.connection == "waiting"
    await add_tablet(hass, tablet.port)
    assert tablet.connection == "connected"


async def test_led_failure(hass: HomeAssistant, tablet: Tablet) -> None:
    """A tablet that cannot write to the LED reports an error."""
    await add_tablet(hass, tablet.port)
    (tablet.folder / "adwred").unlink()
    (tablet.folder / "adwred").mkdir()
    with pytest.raises(HomeAssistantError, match="cannot write"):
        await call(hass, "light", "turn_on", LIGHT)
    assert hass.states.get(LIGHT).state == "off"


async def test_setup_errors(hass: HomeAssistant, tablet: Tablet) -> None:
    """The setup screen explains what is wrong."""
    result = await add_tablet(hass, tablet.port, key="WRONG")
    assert result["errors"] == {"api_key": "invalid_auth"}
    result = await add_tablet(hass, free_port())
    assert result["errors"] == {"base": "cannot_connect"}
    result = await add_tablet(hass, tablet.port, host="http://127.0.0.1")
    assert result["errors"]
    await add_tablet(hass, tablet.port)
    result = await add_tablet(hass, tablet.port)
    assert result["reason"] == "already_configured"


async def test_reconfigure_and_reauth(hass: HomeAssistant, tablet: Tablet) -> None:
    """The address and the key can be changed later."""
    entry = MockConfigEntry(
        domain=DOMAIN,
        unique_id="dev-1",
        data={"host": "127.0.0.1", "port": free_port(), "api_key": KEY},
    )
    entry.add_to_hass(hass)
    await hass.config_entries.async_setup(entry.entry_id)
    assert entry.state is ConfigEntryState.SETUP_RETRY

    result = await entry.start_reconfigure_flow(hass)
    result = await hass.config_entries.flow.async_configure(
        result["flow_id"], {"host": "127.0.0.1", "port": tablet.port, "api_key": KEY}
    )
    await hass.async_block_till_done()
    assert result["reason"] == "reconfigure_successful"
    assert entry.state is ConfigEntryState.LOADED

    hass.config_entries.async_update_entry(entry, data={**entry.data, "api_key": "OLD"})
    await hass.config_entries.async_reload(entry.entry_id)
    await hass.async_block_till_done()
    (flow,) = hass.config_entries.flow.async_progress()
    result = await hass.config_entries.flow.async_configure(
        flow["flow_id"], {"api_key": KEY}
    )
    await hass.async_block_till_done()
    assert result["reason"] == "reauth_successful"
    assert entry.state is ConfigEntryState.LOADED


def key_field(result):
    """Return the access key field of a form and its suggested value."""
    for field, selector in result["data_schema"].schema.items():
        if field == "api_key":
            return selector, (field.description or {}).get("suggested_value")
    raise AssertionError("the form has no access key field")


async def test_access_key_is_hidden(hass: HomeAssistant, tablet: Tablet) -> None:
    """Every form hides the key, and the stored key never goes back to the form."""
    result = await hass.config_entries.flow.async_init(DOMAIN, context={"source": "user"})
    selector, _ = key_field(result)
    assert isinstance(selector, TextSelector)
    assert selector.config["type"] == TextSelectorType.PASSWORD

    entry = MockConfigEntry(
        domain=DOMAIN,
        unique_id="dev-1",
        data={"host": "127.0.0.1", "port": tablet.port, "api_key": KEY},
    )
    entry.add_to_hass(hass)
    await hass.config_entries.async_setup(entry.entry_id)
    await hass.async_block_till_done()

    result = await entry.start_reconfigure_flow(hass)
    selector, suggested = key_field(result)
    assert selector.config["type"] == TextSelectorType.PASSWORD
    assert suggested is None
    # An empty key keeps the stored one.
    result = await hass.config_entries.flow.async_configure(
        result["flow_id"], {"host": "127.0.0.1", "port": tablet.port, "api_key": ""}
    )
    await hass.async_block_till_done()
    assert result["reason"] == "reconfigure_successful"
    assert entry.data["api_key"] == KEY

    result = await entry.start_reauth_flow(hass)
    selector, suggested = key_field(result)
    assert selector.config["type"] == TextSelectorType.PASSWORD
    assert suggested is None


async def test_tablet_offline(hass: HomeAssistant, tablet: Tablet) -> None:
    """The light recovers after the tablet was away."""
    await add_tablet(hass, tablet.port)
    (entry,) = hass.config_entries.async_entries(DOMAIN)
    tablet.stop()
    await entry.runtime_data.async_refresh()
    assert hass.states.get(LIGHT).state == "unavailable"
    tablet.start()
    await entry.runtime_data.async_refresh()
    assert hass.states.get(LIGHT).state == "off"


async def test_api_rejects_bad_requests(tablet: Tablet) -> None:
    """Requests without the key, or with nonsense, are refused."""

    async def status(line: str, key: str = KEY) -> str:
        reader, writer = await asyncio.open_connection("127.0.0.1", tablet.port)
        writer.write(f"{line} HTTP/1.1\r\nAuthorization: Bearer {key}\r\n\r\n".encode())
        reply = await reader.read()
        writer.close()
        return reply.split()[1].decode()

    assert await status("GET /api/state") == "200"
    assert await status("GET /api/state", key="WRONG") == "401"
    assert await status("GET /other") == "404"
    assert await status("DELETE /api/state") == "405"
    assert await status("POST /api/state?color=pink") == "400"
    assert await status("POST /api/state?on=maybe") == "400"
    assert tablet.leds == "ccc"


@pytest.mark.parametrize(
    ("hue", "saturation", "color"),
    [
        (350, 90, "red"),
        (39, 100, "yellow"),
        (28, 100, "red"),
        (300, 60, "magenta"),
        (30, 20, "white"),
    ],
)
def test_nearest_color(hue: float, saturation: float, color: str) -> None:
    """Colours the hardware cannot make become the closest one it can."""
    assert nearest_color(hue, saturation) == color


@pytest.mark.parametrize(
    "answer",
    [
        {"id": "T1", "version": "1.1.0", "on": "true", "color": "red"},
        {"id": "T1", "version": "1.1.0", "on": True, "color": 3},
        {"id": "", "version": "1.1.0", "on": True, "color": "red"},
        ["not", "an", "object"],
    ],
)
async def test_client_rejects_unknown_answers(hass: HomeAssistant, answer) -> None:
    """An answer with the wrong types is an error, not a state."""
    from aiohttp import web

    from custom_components.sm08p_led.api import LedClient, LedError

    async def state(_request: web.Request) -> web.Response:
        return web.json_response(answer)

    app = web.Application()
    app.router.add_get("/api/state", state)
    runner = web.AppRunner(app)
    await runner.setup()
    port = free_port()
    await web.TCPSite(runner, "127.0.0.1", port).start()
    try:
        async with aiohttp.ClientSession() as session:
            with pytest.raises(LedError):
                await LedClient(session, "127.0.0.1", port, KEY).get_state()
    finally:
        await runner.cleanup()


def test_select_shows_unknown_colour_as_unknown() -> None:
    """A colour the integration does not know is not passed on as an option."""
    from types import SimpleNamespace

    from custom_components.sm08p_led.api import LedState
    from custom_components.sm08p_led.select import LedColorSelect

    coordinator = SimpleNamespace(
        data=LedState(device_id="T1", version="1.1.0", on=True, color="purple"),
        config_entry=SimpleNamespace(title="SM08P tablet"),
    )
    select = LedColorSelect(coordinator)
    assert select.current_option is None
    coordinator.data = LedState(device_id="T1", version="1.1.0", on=True, color="blue")
    assert select.current_option == "blue"
    coordinator.data = LedState(device_id="T1", version="1.1.0", on=False, color="purple")
    assert select.current_option == "off"
