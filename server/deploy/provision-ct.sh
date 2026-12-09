#!/usr/bin/env bash
set -euo pipefail

# Run inside the dedicated Debian 12 CT once. The public TLS endpoint lives in NPM.
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y ca-certificates curl gnupg
curl -fsSLo /tmp/packages-microsoft-prod.deb \
  https://packages.microsoft.com/config/debian/12/packages-microsoft-prod.deb
dpkg -i /tmp/packages-microsoft-prod.deb
rm /tmp/packages-microsoft-prod.deb
apt-get update
apt-get install -y aspnetcore-runtime-8.0

if ! id -u sornex >/dev/null 2>&1; then
  useradd --system --home-dir /var/lib/sornex --shell /usr/sbin/nologin sornex
fi
install -d -o sornex -g sornex -m 0750 /var/lib/sornex
install -d -o root -g root -m 0755 /opt/sornex/current
install -d -o root -g sornex -m 0750 /etc/sornex
if [ ! -f /etc/sornex/server.env ]; then
  install -o root -g sornex -m 0640 /dev/null /etc/sornex/server.env
  cat > /etc/sornex/server.env <<'EOF'
SORNEX_DB_PATH=/var/lib/sornex/sornex.sqlite
SORNEX_PUBLIC_URL=https://sornex.we4.online
SORNEX_PLAY_PACKAGE=dev.phoneagent
SORNEX_PLAY_PRODUCT_ID=
SORNEX_GOOGLE_SERVICE_ACCOUNT_PATH=
SORNEX_YOO_SHOP_ID=
SORNEX_YOO_SECRET_KEY=
SORNEX_YOO_AMOUNT_KOPECKS=0
SORNEX_YOO_VAT_CODE=0
EOF
fi

cat > /etc/systemd/system/sornex.service <<'EOF'
[Unit]
Description=Sornex landing and entitlement API
After=network-online.target
Wants=network-online.target

[Service]
Type=exec
User=sornex
Group=sornex
WorkingDirectory=/opt/sornex/current
EnvironmentFile=/etc/sornex/server.env
Environment=ASPNETCORE_URLS=http://0.0.0.0:5080
ExecStart=/usr/bin/dotnet /opt/sornex/current/Sornex.Server.dll
Restart=on-failure
RestartSec=5
NoNewPrivileges=true
ProtectSystem=strict
ProtectHome=true
PrivateTmp=true
ReadWritePaths=/var/lib/sornex
CapabilityBoundingSet=

[Install]
WantedBy=multi-user.target
EOF

systemctl daemon-reload
systemctl enable sornex.service
