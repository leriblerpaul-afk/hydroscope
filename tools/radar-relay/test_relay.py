"""Tests du relais radar sur un fichier ODIM fictif (données de test uniquement)."""
import json
import os
import sys
import tempfile
import unittest

import h5py
import numpy as np
from PIL import Image
from pyproj import Transformer

PROJ = "+proj=stere +lat_0=90 +lon_0=0 +lat_ts=45 +a=6378137 +b=6356752 +x_0=0 +y_0=0"


def fake_odim(path, end="181500", start="181000"):
    t = Transformer.from_crs("EPSG:4326", PROJ, always_xy=True)
    inv = Transformer.from_crs(PROJ, "EPSG:4326", always_xy=True)
    x0, y0 = t.transform(-9.97, 53.67)
    ny = nx = 240
    yy, xx = np.mgrid[0:ny, 0:nx]
    data = np.clip(400 - np.hypot(xx - 120, yy - 100) * 6, 0, None).astype(np.uint16)  # 1/100 mm en 5 min
    data[0:10, :] = 65535
    data[150:160, 150:160] = 65534
    with h5py.File(path, "w") as f:
        w = f.create_group("what"); w.attrs["date"] = np.bytes_("20261210"); w.attrs["time"] = np.bytes_(end)
        wh = f.create_group("where")
        wh.attrs["projdef"] = np.bytes_(PROJ); wh.attrs["xscale"] = 8000.0; wh.attrs["yscale"] = 8000.0
        ul = inv.transform(x0, y0); wh.attrs["UL_lon"] = ul[0]; wh.attrs["UL_lat"] = ul[1]
        d = f.create_group("dataset1"); dw = d.create_group("what")
        dw.attrs["startdate"] = np.bytes_("20261210"); dw.attrs["starttime"] = np.bytes_(start)
        dw.attrs["enddate"] = np.bytes_("20261210"); dw.attrs["endtime"] = np.bytes_(end)
        d1 = d.create_group("data1"); d1.create_dataset("data", data=data)
        w1 = d1.create_group("what"); w1.attrs["quantity"] = np.bytes_("ACRR")
        w1.attrs["gain"] = 0.01; w1.attrs["offset"] = 0.0; w1.attrs["nodata"] = 65535.0; w1.attrs["undetect"] = 65534.0


class RelayTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp()
        os.environ["OUT_DIR"] = os.path.join(self.tmp, "out")
        os.environ["STATE_DIR"] = os.path.join(self.tmp, "state")
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        import importlib, relay
        self.relay = importlib.reload(relay)

    def test_conversion_mm_h(self):
        raw = np.array([[400, 65535, 65534]], dtype=np.uint16)
        meta = {"gain": 0.01, "offset": 0.0, "nodata": 65535, "undetect": 65534, "quantity": "ACRR",
                "startdate": "20261210", "starttime": "181000", "enddate": "20261210", "endtime": "181500"}
        r = self.relay.to_rate(raw, meta)
        self.assertAlmostEqual(r[0, 0], 48.0)  # 4 mm en 5 min = 48 mm/h
        self.assertTrue(np.isnan(r[0, 1]))  # absence de donnée ≠ 0
        self.assertEqual(r[0, 2], 0.0)

    def test_cycle_image_et_index(self):
        h5 = os.path.join(self.tmp, "a.h5")
        fake_odim(h5)
        st = self.relay.cycle(local=h5)
        self.assertTrue(st["ok"], st)
        self.assertEqual(st["frame"], "2026-12-10T18:15:00Z")
        self.assertGreater(st["nodata_pixels"], 0)
        idx = json.load(open(os.path.join(os.environ["OUT_DIR"], "index.json")))
        self.assertEqual(idx["kind"], "observation")
        self.assertEqual(idx["projection"], "EPSG:3857")
        self.assertEqual([f["time"] for f in idx["frames"]], ["2026-12-10T18:15:00Z"])
        west, south, east, north = idx["bounds"]
        self.assertLess(west, -5); self.assertGreater(east, 8); self.assertLess(south, 42); self.assertGreater(north, 51)
        img = Image.open(os.path.join(os.environ["OUT_DIR"], idx["frames"][0]["url"]))
        self.assertEqual(img.mode, "RGBA")
        alphas = {a for (_, _, _, a) in img.getdata()}
        self.assertIn(235, alphas)  # pluie
        self.assertIn(90, alphas)  # pas de donnée, grisé

    def test_echec_conserve_les_images(self):
        h5 = os.path.join(self.tmp, "a.h5")
        fake_odim(h5)
        self.relay.cycle(local=h5)
        bad = os.path.join(self.tmp, "bad.h5")
        with open(bad, "wb") as fh:
            fh.write(b"pas un fichier")
        st = self.relay.cycle(local=bad)
        self.assertFalse(st["ok"])
        idx = json.load(open(os.path.join(os.environ["OUT_DIR"], "index.json")))
        self.assertEqual(len(idx["frames"]), 1)
        self.assertIsNotNone(idx["bounds"])
        status = json.load(open(os.path.join(os.environ["OUT_DIR"], "status.json")))
        self.assertFalse(status["ok"])

    def test_purge_relative_a_la_plus_recente(self):
        for end, start in (("150000", "145500"), ("170000", "165500"), ("181500", "181000")):
            h5 = os.path.join(self.tmp, end + ".h5")
            fake_odim(h5, end=end, start=start)
            self.relay.cycle(local=h5)
        with open(os.path.join(os.environ["OUT_DIR"], "index.json")) as fh:
            idx = json.load(fh)
        self.assertEqual([f["time"] for f in idx["frames"]], ["2026-12-10T17:00:00Z", "2026-12-10T18:15:00Z"])
        self.assertEqual(sorted(os.listdir(os.path.join(os.environ["OUT_DIR"], "frames"))), ["202612101700.png", "202612101815.png"])

    def test_identifiant_absent(self):
        os.environ.pop("MF_API_KEY", None)
        os.environ["MF_APPLICATION_ID"] = "COLLEZ_ICI_VOTRE_APPLICATION_ID"
        st = self.relay.cycle()
        self.assertFalse(st["ok"])
        self.assertIn("non renseigné", st["error"])


if __name__ == "__main__":
    unittest.main()
