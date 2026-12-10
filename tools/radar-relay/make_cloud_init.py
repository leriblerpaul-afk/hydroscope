#!/usr/bin/env python3
"""Fabrique cloud-init.yaml (à coller dans Oracle « Script d'initialisation »).

La clé Météo-France n'est JAMAIS écrite ici : le fichier produit contient un emplacement
« COLLEZ_ICI_VOTRE_APPLICATION_ID » que le propriétaire remplace dans la console Oracle.
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
FILES = ["relay.py", "install.sh", "Caddyfile.template", "hydroscope-radar.service", "hydroscope-radar.timer"]


def block(text, indent="      "):
    return "\n".join(indent + line if line else "" for line in text.splitlines())


def main(out):
    parts = ["#cloud-config", "# HydroScope : relais radar Météo-France (généré par tools/radar-relay/make_cloud_init.py)", "write_files:"]
    parts += [
        "  - path: /etc/hydroscope-radar.env",
        "    permissions: '0600'",
        "    content: |",
        "      # Remplacez la valeur ci-dessous par l'« Application ID » du portail Météo-France (sans guillemets).",
        "      MF_APPLICATION_ID=COLLEZ_ICI_VOTRE_APPLICATION_ID",
    ]
    for name in FILES:
        mode = "0755" if name.endswith((".py", ".sh")) else "0644"
        parts += ["  - path: /opt/hydroscope-radar/" + name, "    permissions: '%s'" % mode, "    content: |", block(open(os.path.join(HERE, name)).read())]
    parts += ["runcmd:", "  - [bash, /opt/hydroscope-radar/install.sh]", ""]
    open(out, "w").write("\n".join(parts))
    print("écrit", out)


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "cloud-init.yaml"))
