"""Fetches real OSRM routes + bridge geometries (OpenMapTiles z14 vector tiles) for unit-test fixtures.

Usage: python3 -I tools/fetch_test_fixtures.py <outdir>
"""
import json, math, sys, urllib.request
import mapbox_vector_tile

OUT = sys.argv[1]
UA = {"User-Agent": "ViMaps-dev"}
TILES = json.load(urllib.request.urlopen(urllib.request.Request("https://tiles.openfreemap.org/planet", headers=UA)))["tiles"][0]
ROUTES = {
    "silkboard_ecity": ((12.9172, 77.6229), (12.8450, 77.6700)),
    "mekhri_manyata": ((13.0140, 77.5843), (13.0450, 77.6200)),
}

def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60).read()

def tile_xy(lat, lon, z):
    n = 2 ** z
    x = int((lon + 180) / 360 * n)
    y = int((1 - math.asinh(math.tan(math.radians(lat))) / math.pi) / 2 * n)
    return x, y

def to_lonlat(z, x, y, px, py, extent):
    n = 2 ** z
    lon = (x + px / extent) / n * 360 - 180
    lat = math.degrees(math.atan(math.sinh(math.pi * (1 - 2 * (y + 1 - py / extent) / n))))
    return lat, lon

for name, (a, b) in ROUTES.items():
    url = f"https://router.project-osrm.org/route/v1/driving/{a[1]},{a[0]};{b[1]},{b[0]}?steps=true&overview=full&geometries=geojson&annotations=nodes"
    rj = get(url)
    open(f"{OUT}/route_{name}.json", "wb").write(rj)
    coords = json.loads(rj)["routes"][0]["geometry"]["coordinates"]
    tiles = set()
    for lon, lat in coords:
        x, y = tile_xy(lat, lon, 14)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                tiles.add((x + dx, y + dy))
    bridges = []
    for x, y in sorted(tiles):
        d = mapbox_vector_tile.decode(get(TILES.replace("{z}", "14").replace("{x}", str(x)).replace("{y}", str(y))))
        t = d.get("transportation")
        if not t:
            continue
        ext = t.get("extent", 4096)
        for f in t["features"]:
            if f["properties"].get("brunnel") != "bridge":
                continue
            if f["properties"].get("class") in ("path", "rail", "transit", "track"):
                continue
            g = f["geometry"]
            lines = [g["coordinates"]] if g["type"] == "LineString" else g["coordinates"] if g["type"] == "MultiLineString" else []
            for line in lines:
                bridges.append({"cls": f["properties"].get("class"),
                                "coords": [to_lonlat(14, x, y, px, py, ext) for px, py in line]})
    json.dump(bridges, open(f"{OUT}/bridges_{name}.json", "w"))
    print(name, len(coords), "route pts,", len(tiles), "tiles,", len(bridges), "bridge lines")
