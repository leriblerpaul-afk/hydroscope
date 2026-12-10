# Relais radar HydroScope

Programme qui tourne sur le serveur gratuit du propriétaire (Oracle Cloud « Always Free »), **pas
dans l'application**. Il garde la clé Météo-France et publie des images publiques :

- `https://<ip-avec-tirets>.sslip.io/index.json` : emprise, légende, liste des images datées ;
- `…/frames/AAAAMMJJHHMM.png` : image Web Mercator transparente (couleurs par classe de mm/h) ;
- `…/status.json` : résultat du dernier passage (ok / erreur) ; `…/inspect.txt` : structure du
  dernier fichier HDF5 reçu (diagnostic).

Fichiers : `relay.py` (un passage), `hydroscope-radar.service` + `.timer` (toutes les 5 min),
`Caddyfile.template` (HTTPS automatique), `install.sh` (installation Ubuntu), `make_cloud_init.py`
(fabrique le script à coller dans Oracle, clé à remplacer par le propriétaire), `test_relay.py`.

Tests : `python3 -m unittest -v test_relay` (fichier ODIM fictif). Diagnostic d'un fichier réel :
`relay.py --inspect fichier.h5` ; conversion locale : `relay.py --render fichier.h5`.

Radar mis de côté le 10/12/2026 : l'écran de l'application a été retiré (voir le commit 286adfd
pour le reprendre, avec `config/radar-relay-url.txt` et `RadarRelayApi`).
