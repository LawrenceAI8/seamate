# SeaMate

An Android app that shows the world's ships live on a map, coloured by type. For personal, non-commercial use.

Copyright © 2026 LawrenceAI. All rights reserved. See [LICENSE](LICENSE).

**Not for navigation.** Ships can be missing, late or in the wrong place.

## What it does

- **Map**: ships in 8 colours and shapes, turned the way they head. World view, numbered groups, and single ships with names close up. Dark and light. Optional sea marks.
- **Ship types**: switch them on and off one by one or all at once, with an explanation of the symbols (the funnel button).
- **Search**: by name, IMO number (its check digit is tested) or MMSI.
- **Ship card**: tap a ship to see its name, speed, destination and the track of the last 24 hours. Pull the card up for identity, voyage, position, register facts and a free photo with its credit.
- **Port names** next to the port codes that crews enter, such as "NLRTM, Rotterdam".
- **Company logos** above ships and on their card, for 189 companies with 3,840 ships. They can be switched off.
- **Near me**: the captain cat marks where you are, and a list shows the ships around you, the nearest first. Your exact position never leaves the phone.
- **Offline**: every ship seen on the map is remembered and shown, faded when old.
- **Settings**: theme, units (metric, nautical or imperial), logos, keys, and how many calls each service still allows.

## Data

| Service | Key | Used for |
|---|---|---|
| [Open Waters AIS](https://openwaters.io/ais/) | not needed; a [free token](https://openwaters.io/account) raises the live area from 100 to 400 square degrees | positions, live stream, world view, tracks, details, name search |
| [Wikidata](https://www.wikidata.org) and Wikimedia Commons | not needed | IMO numbers, photos |
| [Pelyr](https://dashboard.pelyr.com/stream) | free account | more ships on the map from its own stations, up to 12 million km² at once; IMO search (both together 2 calls a minute) |
| [VesselAPI](https://vesselapi.com) | free account | IMO search (150 a month) |

Add keys in the app under **Settings** (the gear at the right end of the search bar). They are stored encrypted with the Android Keystore and sent only to the service they belong to.

### How an IMO number is found

Free services refuse to look up positions by IMO number, so the app asks in steps and stops at the first confirmed answer:

1. ships this phone has seen before
2. Wikidata, by its MMSI and by the ship's name
3. Pelyr, with a key
4. VesselAPI, with a key

An answer counts as confirmed when the ship itself sends that IMO number, or when two registers agree. Otherwise it is marked "unconfirmed".

## Build it

Needs JDK 17 or newer and the Android SDK (platform 37).

1. Create `local.properties` with the path of your SDK, such as `sdk.dir=D:/Android/Sdk`.
2. In `gradle.properties`, set `seamate.contact` to a public page where you can be reached. It is sent with every request, because Open Waters requires apps to say who runs them.
3. Build:

```
./gradlew :app:installDebug                       # on a connected phone or emulator
./gradlew :core:test :app:testDebugUnitTest       # all tests
./gradlew :app:assembleRelease                    # signed APK in dist/, needs the signing folder
```

`dist/` is never overwritten: raise `versionCode` and `versionName` in `app/build.gradle.kts` for each release. Without `signing/keystore.properties`, the release build works but its APK is unsigned.

Debug builds can show made-up ships, to test the map under load: `adb shell am start -n app.seamate/.MainActivity --ei ships 10000`. `--ei second 300` stands in for Pelyr.

## How it is built

Kotlin, Compose, Material 3, one activity, MVVM with StateFlow, Hilt, Room, MapLibre, OkHttp, Retrofit.

- `core`: plain Kotlin without Android. Ship types, IMO and MMSI rules, message formats, area planning, IMO search.
- `app`: `data` (feed, storage, services), `map` (map layers), `ui` (screens).

Providers sit behind `VesselDataSource` and `ImoRegister`, so another one can be added without touching the screens.

## Known limits

- Positions come from receivers on the shore and arrive 1 to 5 minutes late. Far out at sea, ships are often missing.
- The live area is limited, so the world view uses ready-made dots that are up to a minute older. With a Pelyr key, its ships are added to them for up to 12 million km², such as the whole Red Sea: 1,000 at most, new every minute. Its live stream follows the middle 3.3 million km².
- The free stream carries 20 reports a second. In busy waters, the full refresh every 1 to 3 minutes fills in the rest.
- An IMO number that no register in use knows can't be found until that ship has appeared on your map.
- Open Waters is a young service without a promise of uptime.
- Pelyr and VesselAPI are built from their documentation and sample answers. Their first real test is your key.

## Port names and logos

Both are part of the app and cost no requests. To renew them, delete the cache folder and run:

```
python tools/build-ports.py <code-list.csv from github.com/datasets/un-locode>
python tools/build-logos.py <cache folder>          # needs numpy and pillow
```

Only logo files listed in `tools/logos-checked.txt` are used, because each has to be looked at first: some files are photos or belong to companies that no longer exist. AIS doesn't say who runs a ship. That comes from Wikidata, by IMO number, or from the way some fleets name their ships ("MSC ...", "CMA CGM ..."). A ship that changed hands can keep an old logo until Wikidata knows.

## Before you publish it

- **Put a server of your own between the app and the services.** Then keys stay on the server and never on users' phones, one allowance serves everyone, and answers can be cached. Pelyr's terms ask for this.
- **Check the terms again.** This version is meant for one person: Pelyr's free plan is for non-commercial use, and VesselAPI wants to agree before its data is shown to others.

## Credits

See [NOTICE.md](NOTICE.md).
