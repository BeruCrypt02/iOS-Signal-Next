# Sharing device presets

## Publishing to Community

In **Presets → Community**, choose to upload the current preset. Check the preview and device details. The preset name and public nickname can each contain up to 24 characters. Leave the nickname blank to appear as Anonymous. Nicknames are unverified. Avoid personal information. The app and server both check for prohibited words.

**What becomes public:** Your nickname, preset name, 19 layout values, device name and model number, short system version and display density. The app also publishes 25 display settings if the server supports them. Older servers receive only the layout values alongside the preset and device details.

**Managing uploads:** Community identifies authors and favorites using a random credential per installation. The server stores its fingerprint. Each installation can publish up to 30 presets. In **Presets → Mine**, manage your uploads: rename a preset, change your nickname, replace the layout with your current one or delete the preset. Updating preserves favorites and use counts but removes the preset from **Featured**. Deleting leaves other people's local copies intact.

**Clearing app data, uninstalling or changing phones removes your ability to manage past uploads.** You can't claim anonymous submissions from older versions that lack a credential.

**Moderation:** Authorized administrators can feature or unfeature presets from Community cards, with up to 20 featured at once. Administrators can delete any public preset, including legacy anonymous uploads. Check the preset name, author and ID before deleting. Only the publisher can edit a preset.

**Counts:** Community shows up to 100 presets, including featured and recent submissions. Each installation counts once per favorite. Removing a favorite reduces the count. A use counts only when applying a preset changes the layout and the app reports it successfully. Network interruptions and rate limits can cause undercounts. Each use event sends only the preset ID and a random event ID. The server keeps event IDs for one day to prevent double counting.

## Sharing a JSON file

Save your current layout in **Presets → Mine**, then choose **Share → Export JSON file**. Check the author nickname, model, system version and DPI. Remove keys from `values` to leave those settings unchanged. Keep at least one key. Supplying a default value resets that setting. Older files may omit `market`. The project uses [index.json](index.json) for format tests.

This example changes only the clock font size (15 dp) and left margin (8 dp):

```json
{
  "schema": 1,
  "name": "Left clock",
  "author": "BeruCrypt02",
  "model": "PLZ110",
  "market": "OnePlus 15T",
  "system": "ColorOS 17",
  "dpi": 560,
  "values": { "SIZE": 150, "LEFT": 80 }
}
```

| Keys in `values` | Integer range | Unit |
| --- | --- | --- |
| `SIZE` | 0–300 | 0.1 dp |
| `LEFT`, `TOP`, `RIGHT`, `BOTTOM` | 0–300, multiples of 10 | 0.1 dp |
| `WEIGHT` | 0–900 | Font weight |
| `ALL`, `SIGNAL`, `RAT`, `WIFI`, `BATTERY` | 70–130 | Percent |
| `SIGNAL_WIFI`, `WIFI_BATTERY`, `SIGNAL_RAT`, `RAT_BATTERY` | −30 to 100 | 0.1 dp |
| `ICON_TOP`, `ICON_BOTTOM`, `ICON_LEFT` | 0–100 | 0.1 dp |
| `ICON_RIGHT` | 0–300 | 0.1 dp |

For clock settings, zero keeps the original system value. `RAT` controls the size of the large 4G/5G label. If an older preset omits `RAT`, your current size stays in effect. Schema 2 can include the SF Pro switches and font weights in `settings`. These are public when shared with a compatible server and can be selected when applying a preset. Live device status stays on the device.

Local files support `SNOWFLAKE`, `PINE` and `PEAKS` for `settings.clock_custom`. On Community uploads, iOS-Signal-Next sends `NONE` for those three icons so older clients can read the preset. The saved file keeps the original icon.

Each file can be up to 16 KiB. Community responses can be up to 256 KiB and also include your own uploads and favorites. Never submit signatures, account details, device serial numbers or diagnostic logs with presets.
