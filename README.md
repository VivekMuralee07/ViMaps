# ViMaps

A personal Android map app in Kotlin that shows Bengaluru in 3D, with detailed directions and clear flyover guidance.
It is built on [MapLibre Native](https://github.com/maplibre/maplibre-native) and costs nothing to run: every map, imagery, routing and search service it uses is free and needs no API key.

| Splash | Opening: Photo 3D | City 3D | Night 3D | Route with flyover | Tapped place |
|---|---|---|---|---|---|
| ![](docs/screenshots/0_splash.png) | ![](docs/screenshots/1_opening_photo_3d.png) | ![](docs/screenshots/2_opening_city_3d.png) | ![](docs/screenshots/3_opening_night_3d.png) | ![](docs/screenshots/4_route_flyover.png) | ![](docs/screenshots/5_tapped_place.png) |

| Route options | Metro directions | Full-screen 3D preview | Saved places | Driving (Re-centre) | Arrived | Settings & offline map |
|---|---|---|---|---|---|---|
| ![](docs/screenshots/8_route_options.png) | ![](docs/screenshots/13_metro_directions.png) | ![](docs/screenshots/14_3d_preview_full_screen.png) | ![](docs/screenshots/9_saved_places.png) | ![](docs/screenshots/10_navigating.png) | ![](docs/screenshots/11_arrived.png) | ![](docs/screenshots/12_settings_offline.png) |

## Features

**3D city view, starting with Bengaluru**
- **Photo 3D** (the default) lays free aerial imagery under 3D buildings that are shaded by height.
- **City 3D** is a clean daytime look; **Night 3D** is a dark look with glowing buildings.
- Every flyover and bridge in the city is outlined in amber in all three looks.
- The app opens with a camera sweep onto Vidhana Soudha and Cubbon Park, then slowly circles the view until you touch the map.

**Tap and search**
- Choose any starting point: the From / To panel lets you search for either end, start from "Your location", or swap the two.
- Tap any shop, bus stop, park, road or building on the map to open its card with a Directions button. The address is filled in from Nominatim a moment later.
- Search shows instant results from landmarks and from places already loaded on the map. Online results then come from Photon, or from Nominatim if Photon is down or finds nothing.

**Detailed directions (no traffic data)**
- Each step names the road and its NH/SH number and says how long you stay on it, in distance and time.
- Steps also give lane advice from the router's lane data, the signboards to follow, nearby landmarks ("This is at Silk Board Junction") and the side of the road your destination is on.
- A sample of real output is in [docs/sample-directions-silkboard-to-electronic-city.md](docs/sample-directions-silkboard-to-electronic-city.md).

**Flyover guidance**
- **"Take the flyover"** steps (amber) say which lanes to use, warn you not to drift onto the service road, give the flyover's length and say where you come down.
- **"Stay BELOW"** steps (pink) appear when a flyover starts on your route but your route stays at ground level. This is the most common wrong turn in Bengaluru.
- On the map, flyovers you take are drawn as a raised amber deck; flyovers you stay under are drawn as a dashed pink line.
- While driving, the instruction banner turns amber and shows "ON FLYOVER · STAY IN LANE".

**Animation and design**
- Animated splash: a skyline rises, the pin drops in with a bounce and a flyover arc draws itself.
- Frosted-glass controls, sheets that slide in, and a route line that draws itself with a gradient and a glow.
- Tapping a step flies the camera to it and pulses a ring around the spot.
- **3D preview** flies a low chase camera along the whole route, lifting the camera higher on flyovers. It plays full screen: the route sheet, buttons and the phone's status bar are hidden, leaving only a small progress card at the bottom.
- **Drive mode** follows your GPS position, speaks directions in Indian English using the phone's built-in voice (works offline), and reroutes when you leave the route.
- The 3D preview camera eases in and out, looks ahead into turns and rises smoothly onto flyovers. Famous landmarks have gold star markers.

**Navigation (new in 1.0.5)**
- Keeps going with the screen off or another app open: a notification shows the next instruction and has a Stop button. Voice keeps talking.
- The screen stays on while you drive. Moving the map by hand shows a **Re-centre** button.
- An arrival card appears when you reach the destination.

**Route options (new in 1.0.5)**
- Up to three routes, each showing time, distance, flyover count and the main road it uses. Tap a card, or tap a grey line on the map, to pick it.
- Preference: **Fastest**, **More flyovers** or **Fewer flyovers**. The router cannot be told to avoid flyovers, so "Fewer flyovers" picks the option with the least flyover distance among routes at most 25% slower than the fastest.

**Metro directions (new in 1.0.6)**
- The route sheet has **Drive** and **Metro** tabs. Metro gives door-to-door directions: walk to the station, which line to board and in which direction ("Purple Line towards …"), how many stops, where to change lines, and the walk at the end.
- If no station is within about 1.5 km, it suggests an auto or cab for that part instead. For short trips it says walking is quicker.
- Each step can be tapped to show it on the map. Rides are drawn in the line's colour, walks as dotted lines.
- Times are estimates from typical metro speeds and waits; there is no live timetable. The station order comes from OpenStreetMap, downloaded once and cached.

**Saved places (new in 1.0.5)**
- Save any place with the star, or set it as Home or Work. Home and Work chips sit on the main screen.
- An empty search box shows Home, Work, saved places and your last 8 searches.

**Bengaluru extras (new in 1.0.5)**
- Namma Metro lines in their own colours, with stations, from OpenStreetMap. Turn it on or off with the Metro chip. The data is cached for 30 days, so it also shows offline.
- Kannada map labels (About → Map labels). They use OpenStreetMap's Kannada names where mappers added them, drawn with the bundled Noto Sans Kannada font. If the phone can't load the font, the app switches back to English.
- Night 3D switches on automatically at sunset and off at sunrise; turn this off in About.
- Offline map: About → Offline map downloads Bengaluru's street map (zoom 10–14, roughly 60–120 MB) so City 3D and Night 3D work without internet. Satellite photos, search and directions still need a connection.

## Install

1. Build the APK (see below), or use one from the `dist/` folder of a local build. `ViMaps-1.0.0-arm64.apk` fits almost every phone from the last six years.
2. Copy the APK to your phone, open it, and allow "Install unknown apps" for your file manager.
3. Allow location access so the app can show where you are and run Drive mode.

## In-app updates

Tap the ViMaps logo in the search bar to open **About & updates**. The app also checks quietly on launch, at most every 12 hours, and shows a banner when a new version is out.

How it works:
- New versions are published as [GitHub releases](https://github.com/VivekMuralee07/ViMaps/releases) with the APKs attached (`tools/release.sh`).
- The app downloads the APK built for your phone's CPU, checks its SHA-256 checksum, and hands it to Android's installer.
- Android only installs an update signed with the same key as the installed app.

**Signing key.** Release builds are signed with `signing/vimaps-release.jks`, configured in `signing/keystore.properties`. Both files are git-ignored and must stay private. Back them up: without them you can't publish updates that install over the app.
- To use the key on another machine, put both files in `signing/`.
- Alternatively, set the `VIMAPS_KEYSTORE`, `VIMAPS_KEYSTORE_PASSWORD`, `VIMAPS_KEY_ALIAS` and `VIMAPS_KEY_PASSWORD` environment variables.

**Publishing an update with GitHub Actions** (recommended):
1. One-time setup: go to *Settings → Secrets and variables → Actions → New repository secret* and add four secrets:
   - `VIMAPS_KEYSTORE_BASE64`: the contents of `VIMAPS_KEYSTORE_BASE64.txt`, which is the keystore encoded as text.
   - `VIMAPS_KEYSTORE_PASSWORD` and `VIMAPS_KEY_PASSWORD`: the passwords from `keystore.properties`.
   - `VIMAPS_KEY_ALIAS`: `vimaps`.
2. For each release, bump `versionCode` and `versionName` in `app/build.gradle.kts`.
3. Open *Actions → Release → Run workflow* and type what's new.

The workflow runs the tests and builds the APKs. It checks they are signed with the ViMaps key, then publishes the release, and installed apps offer it as an update.

**One-time switch:** builds up to 1.0.3 were signed with a temporary debug key. Uninstall that version once and install 1.0.4. From then on, updates install over the app from inside ViMaps.

## Build

Requirements: JDK 17 or newer and the Android SDK (platform 35).

```bash
./gradlew :app:assembleRelease      # APKs: app/build/outputs/apk/release/
./gradlew :app:testDebugUnitTest    # routing, flyover and style tests on real Bengaluru data
```

The release build is signed with the debug key, which is fine for personal sideloading.

### Regenerating the screenshots

The MapLibre native GL map can't render inside the JVM screenshot tool. So the screenshots are made in three steps:
1. The unit tests write the app's generated style JSON to `app/build/vimaps-preview/`.
2. `tools/screenshots/render_map.js` renders those exact styles with MapLibre GL JS (the web version of MapLibre, which uses the same style format) in headless Chromium.
3. [Paparazzi](https://github.com/cashapp/paparazzi) draws the real Compose UI on top of those map images.

```bash
./gradlew :app:testDebugUnitTest
(cd tools/screenshots && npm install && node render_map.js ../../app/build/vimaps-preview)
./gradlew :app:recordPaparazziDebug   # images in app/src/test/snapshots/images/
```

## How it works

| Piece | Source (all free, no key) | Code |
|---|---|---|
| Map rendering | MapLibre Native Android 13.8 | `map/MapController.kt` |
| Vector map (roads, buildings with heights) | [OpenFreeMap](https://openfreemap.org) (OpenStreetMap data) | `map/StyleFactory.kt` |
| Aerial imagery | Esri World Imagery | `map/StyleFactory.kt` |
| Routing | Public [OSRM](https://project-osrm.org) demo server | `routing/OsrmClient.kt` |
| Flyover detection | [Overpass API](https://overpass-api.de), with fallbacks (see below) | `routing/FlyoverDetector.kt` |
| Directions text | ViMaps | `routing/RouteNarrator.kt` |
| Search | [Photon](https://photon.komoot.io) while typing; [Nominatim](https://nominatim.openstreetmap.org) on the Search key or when Photon is unreachable; plus a built-in landmark list. All limited to Bengaluru | `routing/Geocoder.kt`, `data/Bengaluru.kt` |
| Voice | Android text-to-speech | `LocationTracker.kt` |
| Background navigation | Android foreground service | `nav/NavigationService.kt` |
| Metro lines | Overpass API (OpenStreetMap) | `data/Metro.kt` |
| Metro directions | Calculated on the phone | `routing/MetroRouter.kt` |
| Offline map | MapLibre OfflineManager | `map/OfflineMaps.kt` |
| Saved places & settings | On the phone (SharedPreferences) | `data/SavedPlaces.kt` |
| Sunset time | Calculated on the phone | `util/SunTimes.kt` |

### Flyover detection

1. The router returns the OpenStreetMap node ID of every point on the route. ViMaps asks Overpass which bridge roads contain those nodes; that gives the exact stretches where you are on a flyover. The same query also finds flyovers within 28 m of the route that it does not climb, which become "Stay BELOW" steps.
2. If Overpass can't be reached, ViMaps uses the bridge lines in the map's own vector tiles (`brunnel=bridge`) instead, joins pieces that the tiles cut apart, and matches them to the route by shape.
3. As a last resort, roads named "… Flyover" or "… Elevated …" are treated as flyovers.

Bridges shorter than 140 m are ignored, because they are usually small bridges over storm drains rather than flyovers.

## Limitations

- **3D style:** "Photorealistic" here means real aerial photos combined with 3D building shapes from OpenStreetMap. It is not Google-Earth-style 3D models of every building. True 3D meshes (Google Photorealistic 3D Tiles) need a billed Google Cloud key, and MapLibre Native can't display them.
- **Building heights:** these come from OpenStreetMap. Buildings without a height tag appear as low boxes.
- **Fair use and attribution:** the public OSRM, Overpass and Photon servers are shared community services with fair-use limits. They are fine for personal use but not for heavy traffic. The imagery is © Esri, Maxar and Earthstar Geographics, and the map data is © OpenStreetMap contributors. The app shows this attribution on the map.
