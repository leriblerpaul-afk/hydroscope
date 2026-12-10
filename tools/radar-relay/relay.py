#!/usr/bin/env python3
"""
Relais radar HydroScope (serveur du propriétaire, jamais dans l'application).

Toutes les 5 minutes (minuteur systemd) :
  1. récupère la dernière mosaïque « lame d'eau » 500 m de Météo-France (API DPRadar, Licence
     Ouverte, clé gardée sur ce serveur uniquement) ;
  2. la convertit en intensité (mm/h), la reprojette en Web Mercator (EPSG:3857) et l'enregistre
     en PNG transparent ;
  3. met à jour index.json (2 h d'images, dates réelles d'observation) et purge les anciennes.

Rien n'est inventé : pixel sans donnée = transparent et compté ; échec = status.json l'indique,
les images précédentes restent servies avec leur date.

Variables d'environnement (fichier /etc/hydroscope-radar.env) :
  MF_APPLICATION_ID  identifiant d'application du portail Météo-France (« Basic » client credentials)
  ou MF_API_KEY      clé d'API longue durée (en-tête « apikey »)
  OUT_DIR            dossier servi en HTTPS (défaut /var/www/radar)
  STATE_DIR          dossier de travail (défaut /var/lib/hydroscope-radar)

Usage : relay.py            (un cycle)
        relay.py --inspect FICHIER.h5   (affiche la structure d'un fichier, diagnostic)
        relay.py --render FICHIER.h5    (convertit un fichier local, sans réseau)
"""
import gzip
import hashlib
import io
import json
import os
import sys
import time
import traceback
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone

import h5py
import numpy as np
from PIL import Image
from pyproj import Transformer

API = "https://public-api.meteofrance.fr/public/DPRadar/v1/mosaiques/METROPOLE/observations/LAME_D_EAU/produit?maille=500"
TOKEN_URL = "https://portail-api.meteofrance.fr/token"
OUT_DIR = os.environ.get("OUT_DIR", "/var/www/radar")
STATE_DIR = os.environ.get("STATE_DIR", "/var/lib/hydroscope-radar")
KEEP = timedelta(hours=2, minutes=5)
OUT_WIDTH = 1600
USER_AGENT = "HydroScope-relais-radar/1.0"

# Classes d'intensité (mm/h) : couleurs HydroScope, reprises telles quelles par l'application.
LEGEND = [
    (0.1, "#A6DCF2", "0,1"),
    (1.0, "#4FB3E8", "1"),
    (2.0, "#1F78C8", "2"),
    (5.0, "#2DB34A", "5"),
    (10.0, "#F2D024", "10"),
    (20.0, "#F28C1E", "20"),
    (50.0, "#D7301F", "50"),
    (100.0, "#8E1A7A", "100"),
]


NODATA_COLOR = "#9AA3AD"
NODATA_RGBA = (0x9A, 0xA3, 0xAD, 90)


def log(*a):
    print(datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"), *a, flush=True)


# --------------------------------------------------------------------------- téléchargement

def _token(force=False):
    path = os.path.join(STATE_DIR, "token.json")
    if not force and os.path.exists(path):
        with open(path) as fh:
            t = json.load(fh)
        if t.get("expires", 0) > time.time() + 60:
            return t["access_token"]
    app_id = os.environ.get("MF_APPLICATION_ID", "").strip()
    if not app_id or app_id.startswith("COLLEZ_ICI"):
        raise RuntimeError("Identifiant Météo-France non renseigné dans /etc/hydroscope-radar.env")
    req = urllib.request.Request(
        TOKEN_URL + "?grant_type=client_credentials", data=b"grant_type=client_credentials",
        headers={"Authorization": "Basic " + app_id, "User-Agent": USER_AGENT}, method="POST",
    )
    with urllib.request.urlopen(req, timeout=30) as r:
        t = json.load(r)
    t["expires"] = time.time() + int(t.get("expires_in", 3600))
    _write_json(path, t)
    return t["access_token"]


def _auth_headers(force=False):
    if os.environ.get("MF_API_KEY", "").strip():
        return {"apikey": os.environ["MF_API_KEY"].strip()}
    return {"Authorization": "Bearer " + _token(force)}


def download():
    for attempt in (1, 2):
        req = urllib.request.Request(API, headers={**_auth_headers(force=attempt == 2), "accept": "*/*", "User-Agent": USER_AGENT})
        try:
            with urllib.request.urlopen(req, timeout=90) as r:
                data = r.read()
            break
        except urllib.error.HTTPError as e:
            if e.code == 401 and attempt == 1 and not os.environ.get("MF_API_KEY"):
                continue
            raise
    if data[:2] == b"\x1f\x8b":
        data = gzip.decompress(data)
    return data


# --------------------------------------------------------------------------- lecture ODIM HDF5

def _attrs(g):
    out = {}
    for k, v in g.attrs.items():
        if isinstance(v, bytes):
            v = v.decode("utf-8", "replace")
        elif isinstance(v, np.ndarray) and v.size == 1:
            v = v.item()
            if isinstance(v, bytes):
                v = v.decode("utf-8", "replace")
        elif isinstance(v, np.generic):
            v = v.item()
        out[k] = v
    return out


def inspect(f):
    lines = []

    def visit(name, obj):
        kind = "dataset %s %s" % (obj.shape, obj.dtype) if isinstance(obj, h5py.Dataset) else "groupe"
        lines.append("%s : %s %s" % (name, kind, _attrs(obj) if obj.attrs else ""))

    lines.append("/ : %s" % _attrs(f))
    f.visititems(visit)
    return "\n".join(lines)


def _find(f):
    """Premier tableau de données ODIM (datasetN/dataM/data) et ses attributs fusionnés."""
    for ds in sorted(k for k in f.keys() if k.startswith("dataset")):
        g = f[ds]
        for dk in sorted(k for k in g.keys() if k.startswith("data")):
            d = g[dk]
            if isinstance(d, h5py.Group) and "data" in d:
                meta = {}
                for grp in (f.get("what"), f.get("where"), g.get("what"), g.get("where"), d.get("what")):
                    if grp is not None:
                        meta.update(_attrs(grp))
                return np.asarray(d["data"][()]), meta
    raise ValueError("Aucun tableau ODIM datasetN/dataM/data trouvé")


def _time(meta):
    for dk, tk in (("enddate", "endtime"), ("date", "time")):
        if dk in meta and tk in meta:
            return datetime.strptime(str(meta[dk]) + str(meta[tk])[:6], "%Y%m%d%H%M%S").replace(tzinfo=timezone.utc)
    raise ValueError("Date d'observation absente du fichier")


def to_rate(raw, meta):
    """Valeurs physiques → intensité en mm/h ; NaN = pas de donnée (jamais 0 par défaut)."""
    gain = float(meta.get("gain", 1.0))
    offset = float(meta.get("offset", 0.0))
    nodata = meta.get("nodata")
    undetect = meta.get("undetect")
    v = raw.astype("float64") * gain + offset
    if nodata is not None:
        v[raw == nodata] = np.nan
    if undetect is not None:
        v[raw == undetect] = 0.0  # « non détecté » = pas de pluie mesurée, d'après la norme ODIM
    q = str(meta.get("quantity", "ACRR")).upper()
    if q in ("ACRR", "ACCUMULATION"):
        start = meta.get("startdate"), meta.get("starttime")
        minutes = 5.0
        try:
            t0 = datetime.strptime(str(start[0]) + str(start[1])[:6], "%Y%m%d%H%M%S").replace(tzinfo=timezone.utc)
            minutes = max(1.0, (_time(meta) - t0).total_seconds() / 60)
        except Exception:
            pass
        v = v * 60.0 / minutes
    return v


# --------------------------------------------------------------------------- reprojection

def _grid(meta, shape):
    projdef = meta.get("projdef")
    if not projdef:
        raise ValueError("projdef absent : projection inconnue")
    ny, nx = shape
    xs, ys = float(meta["xscale"]), float(meta["yscale"])
    to_src = Transformer.from_crs("EPSG:4326", projdef, always_xy=True)
    if "UL_lon" in meta:
        x0, y0 = to_src.transform(float(meta["UL_lon"]), float(meta["UL_lat"]))
    else:
        x0, yb = to_src.transform(float(meta["LL_lon"]), float(meta["LL_lat"]))
        y0 = yb + ny * ys
    # Emprise en Web Mercator à partir des quatre coins.
    to_ll = Transformer.from_crs(projdef, "EPSG:4326", always_xy=True)
    corners = [to_ll.transform(x, y) for x, y in ((x0, y0), (x0 + nx * xs, y0), (x0, y0 - ny * ys), (x0 + nx * xs, y0 - ny * ys))]
    lons = [c[0] for c in corners]
    lats = [c[1] for c in corners]
    west, east, south, north = min(lons), max(lons), min(lats), max(lats)
    return projdef, x0, y0, xs, ys, (west, south, east, north)


def mapping(meta, shape):
    key = hashlib.sha1(json.dumps([str(meta.get(k)) for k in ("projdef", "xscale", "yscale", "UL_lon", "UL_lat", "LL_lon", "LL_lat")] + list(shape)).encode()).hexdigest()[:16]
    cache = os.path.join(STATE_DIR, "map-%s.npz" % key)
    if os.path.exists(cache):
        z = np.load(cache)
        return z["idx"], tuple(z["bounds"].tolist()), tuple(z["size"].tolist())
    projdef, x0, y0, xs, ys, bounds = _grid(meta, shape)
    west, south, east, north = bounds
    merc = Transformer.from_crs("EPSG:4326", "EPSG:3857", always_xy=True)
    mx0, my0 = merc.transform(west, north)
    mx1, my1 = merc.transform(east, south)
    w = OUT_WIDTH
    h = int(round(w * (my0 - my1) / (mx1 - mx0)))
    mx = mx0 + (np.arange(w) + 0.5) * (mx1 - mx0) / w
    my = my0 - (np.arange(h) + 0.5) * (my0 - my1) / h
    MX, MY = np.meshgrid(mx, my)
    to_src = Transformer.from_crs("EPSG:3857", projdef, always_xy=True)
    X, Y = to_src.transform(MX, MY)
    col = np.floor((X - x0) / xs).astype(np.int64)
    row = np.floor((y0 - Y) / ys).astype(np.int64)
    ny, nx = shape
    ok = (col >= 0) & (col < nx) & (row >= 0) & (row < ny)
    idx = np.where(ok, row * nx + col, -1).astype(np.int64)
    np.savez_compressed(cache, idx=idx, bounds=np.array(bounds), size=np.array([w, h]))
    return idx, bounds, (w, h)


def colorize(rate, idx, size):
    w, h = size
    flat = rate.ravel()
    vals = np.where(idx >= 0, flat[np.clip(idx, 0, None)], np.nan)
    img = np.zeros((h, w, 4), dtype=np.uint8)
    for i, (lo, color, _) in enumerate(LEGEND):
        hi = LEGEND[i + 1][0] if i + 1 < len(LEGEND) else np.inf
        m = (vals >= lo) & (vals < hi)
        r, g, b = (int(color[k:k + 2], 16) for k in (1, 3, 5))
        img[m] = (r, g, b, 235)
    missing = np.isnan(vals) & (idx >= 0)
    img[missing] = NODATA_RGBA  # donnée absente : grisé visible, jamais « pas de pluie »
    nodata = int(np.count_nonzero(missing))
    return Image.fromarray(img, "RGBA"), nodata, int(np.count_nonzero(idx >= 0))


# --------------------------------------------------------------------------- cycle

def render(h5bytes_or_path):
    f = h5py.File(io.BytesIO(h5bytes_or_path), "r") if isinstance(h5bytes_or_path, (bytes, bytearray)) else h5py.File(h5bytes_or_path, "r")
    with f:
        raw, meta = _find(f)
        t = _time(meta)
        rate = to_rate(raw, meta)
        idx, bounds, size = mapping(meta, raw.shape)
        img, nodata, covered = colorize(rate, idx, size)
        diag = inspect(f)
    return t, img, bounds, nodata, covered, diag


def write_index(bounds, status):
    """Liste les images ; garde 2 h avant la plus récente (pas avant « maintenant » : si la source
    s'arrête, les dernières images restent listées avec leur vraie date et l'application l'indique)."""
    frames_dir = os.path.join(OUT_DIR, "frames")
    now = datetime.now(timezone.utc)
    names = sorted(n for n in os.listdir(frames_dir) if n.endswith(".png") and len(n) == 16)
    times = {n: datetime.strptime(n[:12], "%Y%m%d%H%M").replace(tzinfo=timezone.utc) for n in names}
    newest = max(times.values()) if times else None
    frames = []
    for name in names:
        t = times[name]
        if newest - t > KEEP:
            os.remove(os.path.join(frames_dir, name))
            continue
        frames.append({"time": t.strftime("%Y-%m-%dT%H:%M:00Z"), "url": "frames/" + name})
    index = {
        "version": 1,
        "kind": "observation",
        "product": "Météo-France, mosaïque radar « lame d'eau » 500 m (France métropolitaine), convertie en mm/h",
        "source": "Météo-France (Licence Ouverte Etalab)",
        "projection": "EPSG:3857",
        "bounds": list(bounds) if bounds else None,
        "legend": [{"min": lo, "color": c, "label": lbl} for lo, c, lbl in LEGEND],
        "nodata": {"color": NODATA_COLOR, "alpha": NODATA_RGBA[3], "label": "Pas de donnée radar"},
        "unit": "mm/h",
        "generated": now.strftime("%Y-%m-%dT%H:%M:%SZ"),
        "frames": frames,
    }
    tmp = os.path.join(OUT_DIR, "index.json.tmp")
    _write_json(os.path.join(OUT_DIR, "index.json"), index)
    _write_json(os.path.join(OUT_DIR, "status.json"), status)


def _write_json(path, obj):
    with open(path + ".tmp", "w") as fh:
        json.dump(obj, fh, ensure_ascii=False)
    os.replace(path + ".tmp", path)


def cycle(local=None):
    os.makedirs(os.path.join(OUT_DIR, "frames"), exist_ok=True)
    os.makedirs(STATE_DIR, exist_ok=True)
    status = {"time": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")}
    bounds = None
    bpath = os.path.join(STATE_DIR, "bounds.json")
    if os.path.exists(bpath):
        with open(bpath) as fh:
            bounds = json.load(fh)
    try:
        if local:
            with open(local, "rb") as fh:
                data = fh.read()
        else:
            data = download()
        t, img, bounds, nodata, covered, diag = render(data)
        _write_json(bpath, list(bounds))
        name = t.strftime("%Y%m%d%H%M") + ".png"
        path = os.path.join(OUT_DIR, "frames", name)
        if not os.path.exists(path):
            img.save(path + ".tmp", format="PNG", optimize=True)
            os.replace(path + ".tmp", path)
        with open(os.path.join(OUT_DIR, "inspect.txt"), "w") as fh:
            fh.write(diag[:20000])
        status.update(ok=True, frame=t.strftime("%Y-%m-%dT%H:%M:00Z"), nodata_pixels=nodata, covered_pixels=covered)
        log("image", name, "pixels sans donnée", nodata, "/", covered)
    except Exception as e:
        status.update(ok=False, error="%s: %s" % (type(e).__name__, e))
        log("ÉCHEC", status["error"])
        traceback.print_exc()
    write_index(bounds, status)
    return status


if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] == "--inspect":
        with h5py.File(sys.argv[2], "r") as f:
            print(inspect(f))
    elif len(sys.argv) == 3 and sys.argv[1] == "--render":
        print(cycle(local=sys.argv[2]))
    else:
        st = cycle()
        sys.exit(0 if st.get("ok") else 1)
