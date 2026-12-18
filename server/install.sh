#!/bin/sh
set -eu
cd "$(dirname "$0")"
test "$(id -u)" = 0 || { echo "Run sudo sh install.sh"; exit 1; }
/usr/bin/python3 -c 'import sys,sqlite3; assert sys.version_info >= (3,10)'
install -d -m 755 /opt/drayven
python3 -m venv /opt/drayven/venv
/opt/drayven/venv/bin/pip install lupa==2.6 cryptography
install -m 644 wire.py combat.py payments.py gameplay.lua payments.example.json server.py content_packs.py catalog.json /opt/drayven/
install -d -m 755 /opt/drayven/content
install -m 644 content/*.webp content/rules.lua /opt/drayven/content/
install -m 644 drayven.service /etc/systemd/system/
systemctl daemon-reload
systemctl enable drayven
systemctl restart drayven
sleep 2
systemctl is-active --quiet drayven
/usr/bin/python3 -c 'import urllib.request,json; assert json.load(urllib.request.urlopen("http://127.0.0.1:8456/health",timeout=5))["ok"]; print("Drayven HTTP ready on port 8456")'
