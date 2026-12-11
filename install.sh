#!/usr/bin/env bash
# Run from a cloned repository: sudo bash install.sh
set -Eeuo pipefail
umask 077
trap 'unset OWNER_PASSWORD CONFIRM_PASSWORD; echo "Installation stopped at line $LINENO. Existing data volumes are preserved." >&2' ERR
[[ $EUID -eq 0 ]] || { echo 'Run: sudo bash install.sh' >&2; exit 1; }
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
[[ -f compose.yaml && -f server/deploy-init.mjs ]] || { echo 'Run this script from the complete repository.' >&2; exit 1; }
source /etc/os-release
[[ $ID == ubuntu ]] || { echo 'This installer supports Ubuntu.' >&2; exit 1; }
case "$VERSION_ID" in 22.04|24.04|26.04|26.10) ;; *) echo "Ubuntu $VERSION_ID is not supported by this installer. Supported versions: 22.04, 24.04, 26.04 and 26.10." >&2; exit 1;; esac
docker_codename=${UBUNTU_CODENAME:-${VERSION_CODENAME:-}}
[[ -n $docker_codename ]] || { echo 'Ubuntu release codename is missing from /etc/os-release.' >&2; exit 1; }
exec 3<>/dev/tty
echo 'Ledgerly — Ubuntu EC2 setup'
echo 'Point a domain at this EC2 server and allow inbound TCP 80/443 in its security group.'
echo 'Keep SSH restricted to your IP. Database port 8787 will remain internal.'
if [[ -f .env ]]; then
  APP_DOMAIN=$(sed -n 's/^APP_DOMAIN=//p' .env | head -n 1)
else
  read -r -p 'Domain [ledgerly.novaiq.in]: ' APP_DOMAIN <&3
  APP_DOMAIN=${APP_DOMAIN:-ledgerly.novaiq.in}
fi
[[ ${APP_DOMAIN:-} =~ ^([a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?\.)+[a-zA-Z]{2,63}$ ]] || { echo 'Enter a DNS hostname without https:// or a path.' >&2; exit 1; }
if [[ ! -f .env ]]; then printf 'APP_DOMAIN=%s\n' "$APP_DOMAIN" > .env; fi
chmod 600 .env
if ! command -v docker >/dev/null || ! docker compose version >/dev/null 2>&1; then
  # Official Docker apt repository; no remote shell execution.
  apt-get update
  apt-get install -y ca-certificates curl
  install -m 0755 -d /etc/apt/keyrings
  curl --fail --silent --show-error --location https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
  chmod a+r /etc/apt/keyrings/docker.asc
  printf 'deb [arch=%s signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu %s stable\n' "$(dpkg --print-architecture)" "$docker_codename" > /etc/apt/sources.list.d/ledgerly-docker.list
  apt-get update
  apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
fi
systemctl enable --now docker
compose=(docker compose --project-name ledgerly --env-file .env)
"${compose[@]}" config --quiet
if [[ -n $("${compose[@]}" ps --status running -q app) ]]; then
  echo 'Creating a database backup before updating…'
  "${compose[@]}" exec -T app node server/backup.mjs
fi
"${compose[@]}" build --pull app
status=$("${compose[@]}" run --rm --no-deps -T app node server/deploy-init.mjs --check)
if [[ $status == empty ]]; then
  read -r -p 'Administrator name: ' OWNER_NAME <&3
  read -r -p 'Administrator email: ' OWNER_EMAIL <&3
  read -r -p 'Organisation name: ' ORG_NAME <&3
  read -r -s -p 'Administrator password (12–128 characters): ' OWNER_PASSWORD <&3; echo
  read -r -s -p 'Confirm password: ' CONFIRM_PASSWORD <&3; echo
  [[ ${#OWNER_PASSWORD} -ge 12 && ${#OWNER_PASSWORD} -le 128 && $OWNER_PASSWORD == "$CONFIRM_PASSWORD" ]] || { unset OWNER_PASSWORD CONFIRM_PASSWORD; echo 'Passwords must match and contain 12–128 characters.' >&2; exit 1; }
  # Password travels over stdin, never command arguments or a saved .env.
  printf '%s\n' "$OWNER_NAME" "$OWNER_EMAIL" "$OWNER_PASSWORD" "$ORG_NAME" | "${compose[@]}" run --rm --no-deps -T app node server/deploy-init.mjs
  unset OWNER_PASSWORD CONFIRM_PASSWORD
elif [[ $status != ready ]]; then
  echo 'Unexpected database setup status; stopping without replacing data.' >&2; exit 1
fi
"${compose[@]}" up -d --wait --wait-timeout 180
"${compose[@]}" exec -T app node -e "fetch('http://127.0.0.1:8787/health').then(r=>{if(!r.ok)process.exit(1);console.log('Application health check passed')}).catch(()=>process.exit(1))"
echo "Ledgerly is running: https://$APP_DOMAIN"
echo 'Caddy obtains HTTPS automatically once DNS and ports 80/443 are reachable.'
echo 'Connect the Android app to this HTTPS address.'
echo 'For updates: git pull --ff-only && sudo bash install.sh'
echo 'Never run docker compose down -v: it deletes database volumes.'
