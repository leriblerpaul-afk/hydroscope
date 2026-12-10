#!/bin/bash
# Installation du relais radar HydroScope sur Ubuntu 22.04/24.04 (Oracle Always Free).
# Lancé automatiquement par cloud-init ; peut être relancé sans risque.
set -euxo pipefail
SRC=/opt/hydroscope-radar
export DEBIAN_FRONTEND=noninteractive

apt-get update
apt-get install -y python3 python3-numpy python3-h5py python3-pyproj python3-pil \
  debian-keyring debian-archive-keyring apt-transport-https curl gnupg iptables-persistent

# Caddy (dépôt officiel)
if ! command -v caddy >/dev/null; then
  curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
  curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' > /etc/apt/sources.list.d/caddy-stable.list
  apt-get update
  apt-get install -y caddy
fi

# Pare-feu interne des images Oracle : ouvrir 80 et 443.
for port in 80 443; do
  iptables -C INPUT -p tcp --dport $port -m state --state NEW -j ACCEPT 2>/dev/null || \
    iptables -I INPUT 5 -p tcp --dport $port -m state --state NEW -j ACCEPT
done
netfilter-persistent save

id hydroradar >/dev/null 2>&1 || useradd --system --home /var/lib/hydroscope-radar --shell /usr/sbin/nologin hydroradar
install -d -o hydroradar -g hydroradar -m 750 /var/lib/hydroscope-radar
install -d -o hydroradar -g hydroradar -m 755 /var/www/radar /var/www/radar/frames
chmod 600 /etc/hydroscope-radar.env && chown root:root /etc/hydroscope-radar.env

# Adresse publique → nom HTTPS gratuit <a-b-c-d>.sslip.io
IP=$(curl -s --max-time 10 https://checkip.amazonaws.com || curl -s --max-time 10 https://api.ipify.org)
IP=$(echo "$IP" | tr -d '[:space:]')
HOST="$(echo "$IP" | tr . -).sslip.io"
sed "s/__HOST__/$HOST/" $SRC/Caddyfile.template > /etc/caddy/Caddyfile
echo "https://$HOST/" > /var/www/radar/adresse.txt

cp $SRC/hydroscope-radar.service $SRC/hydroscope-radar.timer /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now hydroscope-radar.timer
systemctl restart caddy
systemctl start hydroscope-radar.service || true
echo "Relais radar installé : https://$HOST/index.json"
