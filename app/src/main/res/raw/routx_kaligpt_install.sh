#!/data/data/com.termux/files/usr/bin/bash
# RoutX one-tap KaliGPT install. KaliGPT by Krishna Dwivedi | SudoHopeX,
# SudoHopeX Non-Commercial Software License 2025. Not bundled in RoutX:
# the official upstream installer is fetched at runtime. The user enters
# their own API key in the terminal during --setup-keys.
cd "$HOME" || exit 1
mkdir -p "$HOME/.routx"
LOG="$HOME/.routx/kaligpt-install.log"
: >> "$LOG"
export DEBIAN_FRONTEND=noninteractive

say() { printf '\n[RoutX] %s\n' "$*"; }
fail() {
    printf '\n[RoutX] ERROR: %s\n' "$*"
    echo "[RoutX] Last log lines ($LOG):"
    tail -n 30 "$LOG" 2>/dev/null
    echo "[RoutX] Check internet, close this session, then tap KaliGPT to retry."
    exit 1
}
curl_ok() { command -v curl >/dev/null 2>&1 && curl --version >/dev/null 2>&1; }
wget_ok() { command -v wget >/dev/null 2>&1 && wget --version >/dev/null 2>&1; }

printf '\033[1;31m%s\033[0m\n' "RoutX - KaliGPT installer"
say "Installing KaliGPT (official upstream installer, non-commercial use)."

say "Updating package lists (quiet, details in log)..."
pkg update -y >> "$LOG" 2>&1 || fail "Package update failed."
say "Upgrading base packages (repairs broken curl/openssl)..."
pkg upgrade -y -o Dpkg::Options::=--force-confold >> "$LOG" 2>&1 \
    || pkg upgrade -y >> "$LOG" 2>&1 || fail "Package upgrade failed."
say "Installing download tools (openssl, curl, wget)..."
pkg install -y openssl libcurl curl wget >> "$LOG" 2>&1 \
    || fail "Could not install download tools."
if ! curl_ok; then
    say "curl is broken, reinstalling openssl + curl..."
    apt-get install -y --reinstall openssl curl libcurl >> "$LOG" 2>&1 || true
fi
if ! wget_ok; then
    say "wget is broken, reinstalling openssl + wget..."
    apt-get install -y --reinstall openssl wget libcurl >> "$LOG" 2>&1 || true
fi

URL="https://raw.githubusercontent.com/SudoHopeX/KaliGPT/refs/heads/hackerx/install.sh"
say "Downloading official KaliGPT installer..."
got=0
if curl_ok && curl -fsSL --retry 3 --connect-timeout 30 -o kaligpt-install.sh "$URL" >> "$LOG" 2>&1 && [ -s kaligpt-install.sh ]; then
    got=1
elif wget_ok && wget -q --tries=3 --timeout=30 -O kaligpt-install.sh "$URL" >> "$LOG" 2>&1 && [ -s kaligpt-install.sh ]; then
    got=1
fi
[ "$got" = "1" ] || fail "Could not download the official KaliGPT installer."

say "Running official KaliGPT installer - live progress below:"
bash kaligpt-install.sh || fail "KaliGPT installer script failed."
[ -f kaligptinstaller.sh ] || fail "kaligptinstaller.sh not found after download step."
bash kaligptinstaller.sh || fail "KaliGPT setup failed."

if [ -x "$PREFIX/bin/kaligpt" ] || command -v kaligpt >/dev/null 2>&1; then
    say "KaliGPT installed. Opening key setup - enter your own API key in this terminal only."
    kaligpt --setup-keys
    exec kaligpt
else
    fail "KaliGPT command not found after install."
fi
