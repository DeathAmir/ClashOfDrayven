#!/bin/sh
set -eu
cd "$(dirname "$0")"
test "$(id -u)" = 0 || { echo "Run sudo sh install.sh"; exit 1; }
/usr/bin/python3 -c 'import sys,sqlite3; assert sys.version_info >= (3,10)'
install -d -m 755 /opt/drayven
install -m 644 server.py catalog.json /opt/drayven/
if [ -f update.apk ]; then
    install -m 644 update.apk /opt/drayven/update.apk.new
    mv /opt/drayven/update.apk.new /opt/drayven/update.apk
fi
install -m 644 drayven.service /etc/systemd/system/
systemctl daemon-reload
systemctl enable drayven
systemctl restart drayven
sleep 2
systemctl is-active --quiet drayven
/usr/bin/python3 -c 'import urllib.request,json; assert json.load(urllib.request.urlopen("http://127.0.0.1:8456/health",timeout=5))["ok"]; print("Drayven HTTP ready on port 8456")'
