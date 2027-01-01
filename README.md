# Smart Home Touch Control Panel YC-SM08P LED Bridge

[![HACS](https://img.shields.io/badge/HACS-Custom-orange.svg?style=for-the-badge&logo=homeassistantcommunitystore&logoColor=white)](https://hacs.xyz/)
[![Home Assistant](https://img.shields.io/badge/Home%20Assistant-Custom%20Integration-blue.svg?style=for-the-badge&logo=homeassistant&logoColor=white)](https://www.home-assistant.io/)
[![Buy Me A Coffee](https://img.shields.io/badge/Buy%20Me%20A%20Coffee-Andries%20Muylaert-ffdd00?style=for-the-badge&logo=buy-me-a-coffee&logoColor=black)](https://www.buymeacoffee.com/AndriesMuylaert)

> **This integration was made possible with the help of [Claude](https://claude.ai) from Anthropic.**

> This project is not made or supported by the manufacturer.
> *Android* is a trademark of Google LLC. *SM08P* and *YC-SM08P* are product names of Portworld (Sunworld) Technology Co., Ltd. This project is independent and is not affiliated with or endorsed by Google or Portworld. Use it at your own risk.

![Preview of the app: seven colour buttons and Off, wired to a house, next to a panel that says Home Assistant connected](docs/app.png)

*Preview with example values. The app can look slightly different on your tablet.*

Control the LED light bar of an SM08P Android™ tablet from Home Assistant. There are two parts, and you need both:

- **SM08P LED Bridge** (`SM08P-LED-Bridge.apk`), a small app that runs on the tablet and controls the light bar.
- **Smart Home Touch Control Panel YC-SM08P LED Bridge** (`custom_components/sm08p_led`), the Home Assistant integration, installable with HACS, that talks to the app over your local network.

The light bar can show red, green, blue, yellow, cyan, magenta and white, or be off.
The manufacturer's interface only switches each colour channel on or off, so dimming and in-between colours are not possible.

## The tablet

| | |
|---|---|
| Model | SM08P, also sold as YC-SM08P |
| Manufacturer | [Portworld (Sunworld) Technology Co., Ltd](https://portworld-solu.com/) |
| Product page | [YC-SM08P 8 inch PoE touch control panel](https://portworld-solu.com/portfolio-item/sm08p-8-poe-touch-control-panel/) |

Specifications according to the manufacturer:

| | |
|---|---|
| Processor | Rockchip RK3566 |
| Memory and storage | 2 GB and 16 GB, optionally 4 GB and 32 GB |
| Android | 11 |
| Screen | 8 inch IPS touchscreen, 800 x 1280 |
| LED | Light bars on two sides, RGB optional |
| Network | 10/100 Mbps Ethernet, Wi-Fi, Bluetooth |
| Power | PoE (IEEE 802.3at/af), or 12 V / 24 V DC |
| Other connections | RS485, USB-C, TF card slot |
| Wall mounting | 86-type, US-type and EU-type boxes |

**Before you buy, ask the seller for the version with controllable RGB light bars.** This project needs them, and some versions are sold without any LED.

## 1. Install the app on the tablet

1. Download [SM08P-LED-Bridge.apk](SM08P-LED-Bridge.apk) and copy it to the tablet and open it, or run `adb install SM08P-LED-Bridge.apk`. Allow installing from this source if Android asks.
2. Open **SM08P LED Bridge** once. After that it starts by itself when the tablet boots.
3. Tap a colour to test the light bar.
4. Tap **Keep running in the background** if that link is shown, and allow it.

![Preview of the app before setup: it shows the IP address, port and access key, and two setup buttons](docs/app-setup.png)

The app shows an IP address, a port and an access key. You need them for Home Assistant.
The access key stays the same when you update the app. It only changes if you uninstall the app or clear its data.
Give the tablet a fixed IP address in your router, so the address does not change.

## 2. Install the integration in Home Assistant

You need Home Assistant 2026.2 or newer; that is the version this was tested with.

With HACS:

1. [![Open this repository in HACS](https://my.home-assistant.io/badges/hacs_repository.svg)](https://my.home-assistant.io/redirect/hacs_repository/?owner=AndriesMuylaert&repository=android-sm08p-controllable-led&category=integration)
   Or in HACS, open the three-dot menu, choose **Custom repositories**, and add `https://github.com/AndriesMuylaert/android-sm08p-controllable-led` with type **Integration**.
2. Download **Smart Home Touch Control Panel YC-SM08P LED Bridge** and restart Home Assistant.

Without HACS: copy `custom_components/sm08p_led` into the `custom_components` folder next to your `configuration.yaml`, and restart Home Assistant.

Then connect the tablet:

1. [![Add the integration to Home Assistant](https://my.home-assistant.io/badges/config_flow_start.svg)](https://my.home-assistant.io/redirect/config_flow_start/?domain=sm08p_led)
   Or go to **Settings > Devices & services > Add integration** and search for **Smart Home Touch Control Panel YC-SM08P LED Bridge**.
2. Enter the IP address, port and access key from the app.

The app has buttons for the same links. The first time, the link asks for the address of your Home Assistant.
Once connected, the app shows a green **Home Assistant connected**. If Home Assistant stops asking for the state, that changes to **Waiting for Home Assistant** after about 25 seconds.

To change the IP address, port or key later, open the integration and choose **Reconfigure** in its three-dot menu.
Add the integration once for each tablet.

## 3. Use it

You get two entities (the exact names can differ on your system):

| Entity | What it does |
|---|---|
| `light.sm08p_tablet_light_bar` | A normal colour light. A colour you pick jumps to the nearest of the seven. The brightness slider has no effect. |
| `select.sm08p_tablet_light_bar_color` | A list with Off and the seven exact colours. |

Example: red while the front door is open, green when it is closed.

```yaml
alias: Tablet light shows front door
triggers:
  - trigger: state
    entity_id: binary_sensor.front_door
    to: ["on", "off"]
actions:
  - action: select.select_option
    target:
      entity_id: select.sm08p_tablet_light_bar_color
    data:
      option: "{{ 'red' if trigger.to_state.state == 'on' else 'green' }}"
```

## Problems

- **The app says "Permission denied".** The tablet's firmware blocks normal apps from the LED files. Check whether the manufacturer's demo app can switch the colours on the same tablet, and ask the manufacturer for firmware that allows it.
- **The app says "LED file not found".** The firmware uses other file names than the manufacturer's document, or hides them from normal apps.
- **Home Assistant cannot reach the tablet.** Check that the app is running and shows the same IP address, and that both are on the same network. Guest Wi-Fi often blocks this.
- **You reinstalled the app.** It then has a new key and identity. Remove the tablet from Home Assistant and add it again.

## API

The app has a small REST API. Home Assistant checks it every 10 seconds, and sends changes immediately.

| Request | What it does |
|---|---|
| `GET /api/state` | Returns the state, for example `{"id":"...","version":"1.1.0","on":true,"color":"red"}` |
| `POST /api/state?on=true&color=red` | Changes the light. Both parameters are optional. |

Every request needs the header `Authorization: Bearer YOURKEY`. For example, with your own address and key:

```
curl -X POST -H "Authorization: Bearer YOURKEY" "http://192.168.1.50:8127/api/state?on=true&color=red"
```

The connection is plain HTTP and is meant for your home network only. Do not forward the port to the internet.

## Building the app

The source is in `android-app`. Android only installs an update over the existing app if both are signed with the same key, so put the key as `signing.p12` in `android-app`. It is not in this repository, and must never be. To make a new key instead (you then have to uninstall the old app first):

```
keytool -genkeypair -keystore signing.p12 -storetype PKCS12 -storepass sm08p-led -alias led -keyalg RSA -validity 10950 -dname "CN=SM08P LED Bridge"
```

`build.sh` builds the APK on Ubuntu or Debian, and is how the included APK was made.
The Gradle files are for Android Studio and have not been tested.

## Running the tests

The tests run the app's own server code against the integration in Home Assistant. You need Python 3.13 and a Java development kit.

```
pip install -r requirements_test.txt
pytest
```

## Credits

**Author:** [Andries Muylaert](https://github.com/AndriesMuylaert)

This integration was made possible with the help of **[Claude](https://claude.ai)** from [Anthropic](https://www.anthropic.com).

## Support

Do you enjoy this project? You can support me by buying me a coffee ☕ Scan the QR code or click it. Thank you!

[![QR code to buy Andries Muylaert a coffee](docs/buymeacoffee-qr.png)](https://www.buymeacoffee.com/AndriesMuylaert)
