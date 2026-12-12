# ViMaps

A personal Android map app in Kotlin that shows Bengaluru in 3D, with detailed directions and clear flyover guidance.
It is built on [MapLibre Native](https://github.com/maplibre/maplibre-native) and costs nothing to run: every map, imagery, routing and search service it uses is free and needs no API key.

| Splash | Opening: Photo 3D | City 3D | Night 3D | Map style picker | Nearest metro (City) | Route with flyover | Tapped place | Place card (City) |
|---|---|---|---|---|---|---|---|---|
| ![](docs/screenshots/0_splash.png) | ![](docs/screenshots/1_opening_photo_3d.png) | ![](docs/screenshots/2_opening_city_3d.png) | ![](docs/screenshots/3_opening_night_3d.png) | ![](docs/screenshots/20_layers_picker.png) | ![](docs/screenshots/24_nearest_metro_open.png) | ![](docs/screenshots/4_route_flyover.png) | ![](docs/screenshots/5_tapped_place.png) | ![](docs/screenshots/21_place_card_city.png) |

| Route options | Leave at, avoid tolls | Your usual way | Commute card | Walking route | Metro directions | Stops in between | Auto for the last mile | 3D flyovers (Silk Board) | Next trains at a station | Food nearby | Petrol & more nearby | Metro navigation | Full-screen 3D preview | Saved places | Driving: lanes, speed, camera | Arrived | Settings & offline map | Trip history |---|
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| ![](docs/screenshots/8_route_options.png) | ![](docs/screenshots/28_leave_at.png) | ![](docs/screenshots/31_usual_way.png) | ![](docs/screenshots/29_commute.png) | ![](docs/screenshots/23_walk_route.png) | ![](docs/screenshots/13_metro_directions.png) | ![](docs/screenshots/25_metro_stops.png) | ![](docs/screenshots/26_metro_auto.png) | ![](docs/screenshots/flyovers_3d.png) | ![](docs/screenshots/17_station_next_trains.png) | ![](docs/screenshots/18_food_nearby.png) | ![](docs/screenshots/19_nearby_petrol.png) | ![](docs/screenshots/15_metro_navigating.png) | ![](docs/screenshots/14_3d_preview_full_screen.png) | ![](docs/screenshots/9_saved_places.png) | ![](docs/screenshots/10_navigating.png) | ![](docs/screenshots/27_navigating_traffic.png) | ![](docs/screenshots/30_nav_parking_speed.png) | ![](docs/screenshots/11_arrived.png) | ![](docs/screenshots/12_settings_offline.png) | ![](docs/screenshots/16_trip_history.png) |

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
- Since 1.0.8, metro rides use BMRCL's published timetable (see below). Walks and buses are estimates. The station order comes from OpenStreetMap, downloaded once and cached.

**New in 1.0.25: learns from all your drives**
- **Learn from all my drives** (Settings → Learning, off by default). ViMaps notices when you're driving, even without directions, and learns how fast each road really goes for you, the same way it learns during navigation. Idle, it uses only occasional low-power location; once you're clearly in a vehicle (over about 18 km/h, or 500 m in 2 minutes) it uses GPS every second until 8 minutes after you last moved faster than 9 km/h. After the drive, the GPS trace is matched to roads with the OSRM routing server (in pieces of about 1.5 km, as the free server takes at most 10 points per request), then each stretch is timed from your fixes.
- **What's skipped:** walks and slow rides (under 10 km/h on average), trips under 1.5 km or 3 minutes, metro rides (trips that stop only at metro stations), stretches the router can't match confidently, and long stops. While ViMaps is navigating, navigation does the learning.
- **Costs:** a quiet "Learning your roads" notification is always shown while it's on (Android requires one), and GPS during drives uses battery. Drives wait on the phone until there's internet. Nothing is uploaded except the GPS points sent to the routing server for matching, the same server ViMaps uses for directions.
- **Limits:** Android only lets ViMaps start this while the app is open. After the phone restarts, or if Android stops the service, open ViMaps once to resume. Tap Stop in the notification to turn it off.

**New in 1.0.24: learns your roads**
- **Your own speeds, road by road.** While you navigate a drive, ViMaps notes how long each short stretch of road actually took, separately for the weekday morning rush (7–11), daytime, the weekday evening rush (4–9 pm) and night. Once you've driven a stretch twice in that part of the day, routes over it are timed from your drives instead of the city-wide traffic guess; the route sheet says how much ("6.4 km timed from your drives"). The first and last 100 m of a drive and long stops (over 4 minutes without moving on) aren't counted. It works on any route the router gives, including the commute card.
- **Your usual way.** After a drive, the parts where you left the suggested route and rejoined it later (at least 300 m, and not just out and back to the same spot, like a fuel stop) are remembered. Once you've taken the same way twice, and more often than you've passed it up, ViMaps asks the router for a route along it on trips where it fits and shows it as "★ Your usual way". It's chosen for you if it costs at most 5 minutes (or 15%) more than the fastest. The "My usual roads" chip turns this off. If you stop taking a way, it's dropped.
- **All on the phone.** Your learnt data is never uploaded. "Forget learnt roads" in the trip history clears road speeds, usual ways and the hour-by-hour traffic tuning.

Only navigated drives teach it (not drives without directions, walks or metro trips). Not yet tested on a phone.

**New in 1.0.23: when to leave, and steadier navigation**
- **Leave at / Arrive by.** Tap "Leave now" on the route sheet to pick a time. Drive times then use that hour's typical traffic, and with "Arrive by" ViMaps works out when to leave. Metro directions use the timetable for that time.
- **A quieter time to leave.** If leaving within the next 2 hours would save at least 5 minutes of typical traffic, the route sheet says so ("Leave at 8:15 pm to save about 16 min"); tap it to plan for that time.
- **Route options ranked after traffic.** Options are now sorted by their time with traffic, so "fastest" really is the fastest at that hour.
- **Avoid tolls, fewer jams.** "Avoid tolls" picks a toll-free option when there is one. Tolls are recognised by road name (Electronic City Flyover, NICE Road, the Mysuru expressway…); the free router can't be told to avoid them, so if every option it finds uses a toll, the sheet says so. "Fewer jams" picks the option through the fewest well-known jam spots (Silk Board, Hebbal, KR Puram…) if it costs at most 5 minutes more.
- **Traffic for autos and buses too.** In metro directions, the auto and bus parts now use the same hour-of-day and jam-spot estimate as driving, instead of one fixed speed all day. (The auto fare's night rate is unchanged.)
- **Better metro times.** Changing lines at Majestic now allows 6 minutes (two levels and big crowds), RV Road 4. Near the end of service, the trip says when the last train leaves and how much time you'd have to spare. Weekday rush hours get a note that trains are usually packed.
- **Steadier arrow.** GPS fixes are smoothed (carried forward at your speed and heading, then blended by accuracy), a single wild jump is ignored, and the heading is held while you're stopped at a signal, so the arrow doesn't jitter or spin.
- **Commute card.** If Home or Work is saved, the home screen shows the drive there right now, e.g. "Home · 42 min now". After you've driven it twice, it also shows your usual time and says when it's slower than usual. Tap to go.
- **Speed warning.** More than 10 km/h over the posted limit (where OpenStreetMap has one), the speed readout turns red with "SLOW DOWN" and a soft beep, at most every 30 seconds.
- **Parking.** The route sheet has a Parking button for the destination. While driving, within 1.5 km of the end, ViMaps offers the nearest car park within about 600 m of the destination; tap it to drive there instead.
- **Share ETA.** While driving, "Share ETA" sends "On my way to X. Reaching around 6:45 pm" with any app (WhatsApp, SMS…). It's a message, not live tracking.

As before, this was checked with unit tests and screenshots only, not yet on a phone.

**New in 1.0.22: smarter estimates and a better nav screen**
- **Arrival time learns your real pace.** After about 45 seconds of driving, ViMaps compares how far you've actually got with what the route planned, and adjusts the remaining time, mostly for the next 3 km and partly beyond. In a jam the time goes up; on clear roads it comes down. The bottom bar says "heavy traffic" or "clear roads" when your pace is clearly off the plan.
- **Traffic estimates tuned to your drives.** At the end of each drive over 2 km, ViMaps saves how long it really took compared with the estimate, by hour of day. Once it has at least 2 drives around a given hour, it uses them to adjust that hour's estimates (by at most −30 % to +60 %), and the route says "tuned to your drives".
- **Turn announcements timed by speed.** The early announcement now comes about 25 seconds before the turn (35 s for flyovers), and the "turn now" about 6 seconds before, instead of at fixed distances. The phone vibrates briefly at each turn.
- **Arrives on the left side of the road.** Drive routes now ask to end on the kerb side (the left in India), so you don't have to cross the road or U-turn at the end. This is used only if it adds 3 minutes or less; otherwise you get the normal route.
- **Keeps moving through GPS gaps.** If the GPS drops (tunnels, underpasses, tall buildings) while you're driving, the arrow keeps moving along the route at your last speed for up to 12 seconds instead of freezing.
- **More honest metro times and night auto fares.** Metro trips now add about 3 minutes to get into a station and through the gates, and 1.5 minutes to get out. Auto fares for the last mile show the night rate (1.5×) between 10 pm and 5 am.
- **Nav screen.** The progress bar under the instruction now covers the whole leg. While the map follows you, an **Overview** button shows the rest of the route; tap Re-centre to go back. After sunset the map switches to the Night style during navigation and back afterwards.
- **Better search results.** Each result has an icon for its kind (food, café, hospital, pharmacy, fuel, metro, bus, school, shop, hotel, park, bank) and its distance from you. Home, Work and your favourites are pinned at the top when they match what you type.

None of this has been tested on a phone yet; it was built and checked with unit tests and screenshots only.

**New in 1.0.21: navigation accuracy**
- **Knows which road you're really on.** GPS alone can't tell Outer Ring Road from its service road 20 m away, or one cross road from the next. While you drive, ViMaps now checks your last few GPS positions against the road network every 5 seconds, using the OSRM routing server's map matching. If you're on a different road from the route twice in a row, it reroutes from the road you're actually on ("You're on 18th Cross Road. Recalculating."). Before, it could keep telling you to turn onto the road you were already on.
- **Notices sooner when you take the next street over.** The off-route distance is tighter, about 37 m with normal GPS instead of about 44 m, so taking a parallel cross road (about 60 m away) now triggers a reroute.
- **Routes start the way you're moving.** Asking for directions while moving now sends your direction of travel, so the route doesn't begin on the road beside yours or with a U-turn.
- **Steadier arrow.** While you're on the route, your arrow sits on the route line instead of wobbling 5–20 m into buildings or the next road. It shows your raw GPS position again as soon as you leave the route.
- **Better navigation camera.**
  - Your arrow sits lower on the screen, so more of the road ahead is visible.
  - The camera zooms in at low speeds and out on fast roads.
  - If you touch the map, it follows you again by itself after 8 seconds. Re-centre still works straight away.
  - The route line is slimmer when zoomed in, so it no longer covers the road beside it.

**New in 1.0.20**
- **Faster search.** While you type, places whose names match within about 3 km of you (shops, restaurants, offices) appear in a fraction of a second. They come from the map data, before the online search service answers. The search service then adds addresses and places farther away.
- **Instant details when you tap the map.** A tapped spot shows "Near *road*, *area*" straight away, worked out from the map. The full street address replaces it once the address service answers.
- **Works offline from saved map data.** Nearby searches and the name search in the search bar fall back to map areas the phone has already saved when there's no internet (in a metro station or a basement, say). Areas you haven't viewed yet need a connection the first time.
- **Traffic-aware drive times.** Drive times now include the typical traffic for the time of day: weekday evenings are slowest, Sundays lightest. Known jam spots (Silk Board, Hebbal, KR Puram, Marathahalli, Bellandur, Electronic City, Majestic and others) are slowed down more. The route sheet says what was added and where, for example "Includes typical 6 pm traffic (+12 min) · slowest near Silk Board". This is an estimate from typical patterns, not live traffic: there's no free live-traffic feed.
- **Auto for the last mile of a metro trip.** When the walk to or from a station is over 1.2 km, or the trip already needs an auto to reach the metro, the leg shows an auto fare estimate and Uber and Rapido buttons with the drop point filled in. The fare is from the Bengaluru meter (₹36 for the first 2 km, then ₹18 a km), up to about 30% more for what apps and drivers usually charge.
- **Better battery life.**
  - While navigating, GPS slows from a fix every second to one every 4 seconds after you've been stopped for 20 seconds, and speeds back up when you move.
  - Browsing the map uses a fix every 3 seconds.
  - The map draws at up to 30 frames per second while navigating, and 24 in battery-saver mode.
  - The slow rotation on the home screen stops after a quarter turn, about a minute, instead of running forever. It doesn't run at all in battery saver.

**New in 1.0.19**
- **Opens on your location.** The opening flight now ends at your location instead of Vidhana Soudha. If GPS needs a moment, the map flies there as soon as the first fix arrives, unless you've already moved the map. Coming back to the app from the background also recentres on you when no place or route is open. The Locate button works outside Bengaluru too.
- **Food, petrol, hospital and the other Nearby searches load in under a second** (about 0.2–0.8 s in tests, down from about 30 s). Places are now read straight from the map's own OpenFreeMap tiles, which are cached on the phone, so repeat searches in the same area need no download. The free search server (Photon) is only a fallback now. The list is also more complete, because Photon returned at most 50 places per search. Cuisine, opening hours and phone numbers still come from OpenStreetMap's Overpass servers and fill in a few seconds later in the background. The 5 km petrol and EV circle is downloaded when you pick it.

**New in 1.0.18**
- **Drive directions are much faster.** The route now appears as soon as the road router answers, usually in about a second, like Walk and Metro. Before, ViMaps also waited for an OpenStreetMap flyover lookup that could take tens of seconds when its servers were busy. Flyovers are first marked from the map's own data. The OpenStreetMap lookup then runs in the background with a 15-second limit, and if it finds more, the flyover markings and voice prompts update without redrawing the route. If you've already started navigating, the route is left as it is.

**New in 1.0.17**
- **Stops in between on metro directions.** Each train leg has a "N stops in between" link that opens a timeline of every station in the line's colour. On the map, every stop on your trip is a dot. The first and last stops are always labelled, and the stops in between get labels from zoom 13 up.
- **3D flyovers.** Zoom in to about 14.5 or closer and every flyover in view rises off the ground as a concrete deck on piers. It climbs up from each end and sits higher for each level stacked above another; the metro viaduct is at least 12 m up. Your route's own flyover is an amber strip laid on top of the deck. The flat amber line underneath fades to a shadow as you zoom in. OpenStreetMap doesn't record deck heights, so the heights are estimates (6.5 m for a flyover, plus 4.5 m for each level above).
- **More realistic buildings.** Buildings mapped as several parts (a tower on a podium, stepped floors) are now drawn piece by piece, each part at its own height. Before, they were one box. Buildings reach their real height sooner as you zoom in. City 3D buildings are a neutral stone grey instead of blue. Shapes are the real OpenStreetMap outlines, but roofs aren't modelled: every building has a flat top.

**New in 1.0.16**
- **The home screen is just the map.** The bottom panel (Explore Bengaluru, the landmark cards, and the saved and recent lists) is gone. Home and Work are in the top chips, and your saved and recent places still appear when you tap the search bar.
- **Nearest metro is now a small button** at the bottom left: the station and the next train, in the line's colour. Tap it to see the next train each way, with the distance and walking time. Tap the station or **All departures** for its full board. The button only appears when a station is within about 1.5 km of your GPS location.

**New in 1.0.15: focused polish**
- **Easier to read in daylight.** City 3D has calmer colours: main roads are a soft sand, other roads white, and water and parks are gentler, so your route stands out. Photo 3D tones the satellite imagery down slightly and gives labels a stronger outline. While driving, the distance and road name in the banner are bigger, and so are the time, arrival and distance in the bottom bar.
- **Nearest metro on the home sheet.** When a Namma Metro station is within about 1.5 km, the home sheet shows it with the distance, the walking time and the next train each way, in line colours. Tap it for the full station board. The times come from the bundled BMRCL timetable, so the card works offline, but they are scheduled times, not live positions.
- **Older screens restyled to match:** About and settings (now a draggable sheet with grouped cards), trip history (30-day totals as tiles, an icon per trip), metro navigation (a solid line-colour banner and the same slim bottom bar as driving, with arrival time), the update banner and the arrival card. Text on Yellow Line colours is dark so it stays readable.
- **New app icon and splash:** a white pin with the teal navigation arrow inside, over an amber flyover arc, on a teal background. The Photo / City / Night picker previews were updated to the new map colours.

**New in 1.0.14**
- **New location marker.** While navigating you're a teal-and-white arrow that points the way you're going. Otherwise you're a dot with a small heading notch, both on a soft teal glow.
- **Faster, smarter rerouting.** The old rule only rerouted once you were 70 m from the route. In Bengaluru's grid layouts the next cross road is often closer than that, so a wrong turn could go unnoticed. Now it reroutes after about 4 seconds more than 35–65 m off the route (the limit grows when GPS accuracy is poor), or after about 6 seconds driving the wrong way along it, or straight away when clearly far off. Walking allows 8 seconds. The new route continues in the direction you're heading, and it skips the slow flyover lookup on the Overpass server (flyovers come from the map tiles), so it usually appears within a couple of seconds.
- **Navigation graphics:** the part of the route you've covered fades to grey, the next turn gets a white arrow painted on the road, and a bar in the banner fills up over the last 400 m to the turn. New instructions slide in, and the banner colour fades between turn, flyover and stay-below.
- **Top chips:** Home, Work and the Nearby chips are now all the same size.
- **Polish:** buttons and chips shrink slightly while pressed. The MapLibre logo no longer sits in the middle of the map; the map data credit is now a small (i) on the right edge, and in full in About. Sunrise and sunset lighting no longer turns City 3D buildings brown.

**New in 1.0.13**
- **Walk mode.** The route sheet has a third tab, **Walk**, next to Drive and Metro. Walking routes come from the free FOSSGIS walking router (routing.openstreetmap.de), which uses footpaths and ignores one-way rules. Navigation works like driving, with voice and the turn banner, but turns are announced closer (about 120 m and 25 m ahead), the camera is lower and closer, and there's no speed sign. Walks longer than 4 km suggest the metro or an auto. If the walking router doesn't answer, ViMaps uses the car route timed at walking pace and says so. Walks aren't added to trip history.
- **Book a ride with Uber or Rapido** from the route sheet. **Uber** opens with the destination already filled in (and your chosen start, or your current location), using Uber's official deep link. Without the Uber app it opens Uber's website. **Rapido** has no public link for this, so ViMaps copies the destination to the clipboard and opens Rapido, ready to paste into the Drop box (or the Play Store if Rapido isn't installed).

**New in 1.0.12: design refresh**
- **More map, less clutter.** The top is just the search bar and one chip row. The Photo / City / Night switch moved behind the layers button in the search bar, which opens a picker with a preview of each style.
- **One bottom sheet for everything.** Home, place, route and Nearby panels share one draggable sheet. Drag the handle (or tap it) to switch between a slim peek, half height and nearly full screen. When nothing is selected, the sheet shows Explore, your saved places and recent searches.
- **Light panels on City 3D**, dark panels on Photo and Night. One accent colour (teal), amber for flyovers, rose for alerts, and fewer gradients.
- **Clearer driving screen.** A big solid-colour banner shows the distance and the road, with a "Then…" line when the next turn is close. A slim bottom bar shows the time left, arrival time and distance. The junction view and speed sign stay in fixed spots, and the map buttons move to the bottom right so they don't cover the banner.
- **Place cards** show a photo and a short summary from Wikipedia when the place has an article nearby with the same name. Most landmarks do; shops and roads usually don't, and then the card just has no photo. Every card has the same actions: Directions, Save, Share (an OpenStreetMap link) and Nearby.
- **Nearby markers group together** into a numbered bubble when they're close; tap a bubble to zoom in on it. The selected place never disappears into a group.
- Bigger buttons and chips, a light vibration on taps, and smoother sheet transitions.

**New in 1.0.11**
- The top bar is now one row: Home, Work, then the Nearby chips (Petrol, EV charging, Food, Toilets, ATM, Hospitals, Pharmacy, Parking). The Metro toggle and quick places moved out. Turn the Metro overlay on or off in About → Namma Metro.

**New in 1.0.10**
- **Fix: Nearby searches (food, petrol, …) found nothing.** The public Overpass server (overpass-api.de) now refuses most app traffic ("at capacity" / "banned"), so 1.0.9's retries couldn't help. Nearby places now come from [Photon](https://photon.komoot.io), the OpenStreetMap search service ViMaps already uses for the search box. It lists places of a type around a point, nearest first, in about a second. Cuisine, veg, opening hours, brand and fuel details are still filled in from Overpass when it answers. When it doesn't, the list shows names, types and distances only.
- Petrol pumps, EV chargers and toilets *along the route* fall back to Photon the same way. Speed limits and speed cameras still need Overpass, so they only appear when it answers.

**New in 1.0.9**
- **Nearby chips on the main screen:** ⛽ Petrol, 🔌 EV charging, 🍽 Food, 🚻 Toilets, 🏧 ATM, 🏥 Hospitals, 💊 Pharmacy and 🅿️ Parking. They search around you, or around the area on screen if you've moved the map more than 2 km away. Petrol pumps show the brand, CNG/diesel and "24 hours". EV chargers show the operator, socket types and number of points. Toilets show free/paid and wheelchair access. Hospitals show whether they have an emergency department. You can switch category inside the panel, for example from Food to Petrol near your destination.
- **Fix: "Food near the destination" failed.** All OpenStreetMap lookups went to one free server (overpass-api.de), which allows about 2 requests at a time from one phone. Opening directions already used those slots for flyovers and the along-route search, so the food request was refused. Lookups now share a gateway that limits requests per server, rests a busy server briefly, and falls back to other public servers with the same data (overpass.private.coffee, maps.mail.ru). The panel also has a **Try again** button.

**New in 1.0.8**
- **Next trains at every metro station.** Tap any Namma Metro station (Purple, Green, Yellow and Pink lines) to see the next three trains in each direction, minutes to the next one, and that day's first and last train. Short-turn trains show where they end, e.g. "(Peenya Industry)".
- **Metro directions use the timetable.** Each ride shows the train you'd catch ("Train at 9:10 am, about 2 min wait, arrives 9:15 am") and the real direction it's heading. Changes wait for the actual connecting train. Warnings appear when it's the last train of the day or when the metro isn't running yet.
- **Disruption alerts.** Delays and closures posted by BMRCL on X appear in Metro directions and on station cards for the lines affected. This comes from a community feed and is marked "Unofficial".
- **Food nearby.** Available from any place card, the route sheet, the Metro tab and the "You have arrived" screen. Lists restaurants, cafés, quick bites, food courts, bakeries and ice-cream/juice shops within 500 m or 1 km. Each shows its distance and walking time, cuisine, a pure-veg badge, and "Open now" or "Closed" when OpenStreetMap has its hours. Filters: Open now, Veg only, Cafés, Meals, Quick bites. Tap one to see it on the map, then get directions, call it or open its website.
- **About the times:** BMRCL publishes no live train data, so these are *scheduled* times, transcribed from BMRCL's published timetables by the community [bmrcl-gtfs](https://github.com/Vonter/bmrcl-gtfs) project. A late-running train isn't reflected. The timetable ships with the app and refreshes weekly.

**New in 1.0.7**
- **Metro times and fares.** Shows the arrival time and an approximate fare (token and smart-card prices, from the BMRCL distance slabs). Warns when the metro isn't running (about 5 am–11 pm; Sundays from 7 am) or when you'd reach the station close to the last train. Waits are based on typical frequency for the time of day: Purple and Green every 4–10 minutes, newer lines every 10–15.
- **Metro and bus navigation.** Tap **Start** on a metro trip and ViMaps follows you along it: "Take the Purple Line towards …, get off at …", "Next station: …", "Get off at the next station". This also works in the background.
- **BMTC buses.** With the **Buses** chip on, trips can include bus rides where they're faster, for example bus to the metro, or bus only. Bus routes come from OpenStreetMap, so coverage is incomplete and there are no timetables (an average 8-minute wait is assumed).
- **Real walking routes.** Walks to and from stations follow footpaths and roads (using the OpenStreetMap foot router), not a straight line. Auto legs use the car router.
- **Speed limit and speed cameras.** While driving, a speed sign shows the posted limit where OpenStreetMap has one, along with your GPS speed (red when you're over the limit). Speed cameras get a banner, plus a voice alert about 400 m before.
- **Junction picture.** Within 800 m of a junction that has lane data, the lane strip becomes a large picture of the road with your lanes highlighted.
- **Along the route.** Petrol pumps, EV chargers and public toilets within about 150 m of the route are marked on the map. While driving, the distance to the next one is shown.
- **Trip history.** About → Trip history lists your recent drives (time, distance, top speed), with 30-day totals. It's stored only on the phone and can be cleared.
- **Sun-driven light.** In the 3D modes, buildings are lit from the sun's actual position for Bengaluru, warmer near sunrise and sunset. MapLibre can't cast shadows, so this is shading only.
- **Landmark buildings.** Vidhana Soudha, Vikasa Soudha, Attara Kacheri, Bangalore Palace, the High Court and other landmarks are drawn from their real OpenStreetMap outlines in sandstone. Vidhana Soudha gets a stepped dome on top. These are approximations: MapLibre has no 3D-model layer.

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
| Sunset time, sun position | Calculated on the phone | `util/SunTimes.kt` |
| Metro times, frequency, fares | Built-in approximate tables | `routing/MetroInfo.kt` |
| Metro/bus navigation | On the phone | `routing/MetroNavigator.kt` |
| Bus routes | Overpass API (OpenStreetMap) | `data/Bus.kt` |
| Walking routes (Walk mode, metro walks) | [FOSSGIS OSRM foot](https://routing.openstreetmap.de) | `routing/WalkPlanner.kt`, `routing/TripRefiner.kt` |
| Speed limits, cameras, fuel/EV/toilets | Overpass API (OpenStreetMap) | `routing/RouteExtras.kt` |
| Landmark shapes | Overpass API (OpenStreetMap) | `data/Landmarks.kt` |
| Trip history | On the phone (SharedPreferences) | `data/SavedPlaces.kt` |
| Metro timetable (all lines) | [bmrcl-gtfs](https://github.com/Vonter/bmrcl-gtfs) (ODbL), from BMRCL's published timetables; bundled, refreshed weekly | `data/MetroTimetable.kt`, `routing/TimetableTrip.kt` |
| Place photos and summaries | [Wikipedia](https://en.wikipedia.org) API (text CC BY-SA; photos from Wikimedia Commons under their own licences) | `data/Wiki.kt` |
| Metro disruption alerts | Community GTFS-Realtime feed ([India_GTFS](https://github.com/reclaimchennai/India_GTFS)), from BMRCL's posts on X; unofficial | `data/MetroAlerts.kt` |
| Food, petrol, EV, toilets, ATMs, hospitals, pharmacies, parking nearby | Photon (OpenStreetMap), details from Overpass when available | `data/Eats.kt`, `ui/FoodAndTrains.kt` |
| OpenStreetMap lookups (all of the above) | overpass-api.de, with overpass.private.coffee and maps.mail.ru as fallbacks; at most 2 requests per server at a time | `data/Overpass.kt` |

### Flyover detection

1. The router returns the OpenStreetMap node ID of every point on the route. ViMaps asks Overpass which bridge roads contain those nodes; that gives the exact stretches where you are on a flyover. The same query also finds flyovers within 28 m of the route that it does not climb, which become "Stay BELOW" steps.
2. If Overpass can't be reached, ViMaps uses the bridge lines in the map's own vector tiles (`brunnel=bridge`) instead, joins pieces that the tiles cut apart, and matches them to the route by shape.
3. As a last resort, roads named "… Flyover" or "… Elevated …" are treated as flyovers.

Bridges shorter than 140 m are ignored, because they are usually small bridges over storm drains rather than flyovers.

## Limitations

- **3D style:** "Photorealistic" here means real aerial photos combined with 3D building shapes from OpenStreetMap. It is not Google-Earth-style 3D models of every building. True 3D meshes (Google Photorealistic 3D Tiles) need a billed Google Cloud key, and MapLibre Native can't display them.
- **Metro times:** scheduled, not live. BMRCL publishes no real-time train data. Times at intermediate stations are estimated by the timetable feed and can be a couple of minutes off. Fares are approximate. Alerts are unofficial and only as complete as BMRCL's posts.
- **Food nearby:** OpenStreetMap has no ratings, reviews, photos or menus, and many small eateries and darshinis aren't mapped. Opening hours are shown only when mapped, and may be out of date.
- **Bus data:** Bus routes depend on what OpenStreetMap mappers have added.
- **Speed limits and cameras:** only where they're tagged in OpenStreetMap. Many Bengaluru roads have no limit tag, so the sign shows just your speed.
- **Building heights:** these come from OpenStreetMap. Buildings without a height tag appear as low boxes.
- **Fair use and attribution:** the public OSRM, Overpass and Photon servers are shared community services with fair-use limits. They are fine for personal use but not for heavy traffic. The imagery is © Esri, Maxar and Earthstar Geographics, and the map data is © OpenStreetMap contributors. The app shows this attribution on the map.
