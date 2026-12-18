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

# --- RoutX mirror repair -------------------------------------------------
# The default sources use a placeholder that makes pkg pick a RANDOM mirror
# on every update; a bad mirror (invalid GPG signature) then breaks the whole
# install and floods the screen with mirror URLs. Pin the official repo,
# fall back to the official Cloudflare mirror, keep everything in the log.
OFFICIAL_REPOS="https://packages.termux.dev/apt/termux-main https://packages-cf.termux.dev/apt/termux-main"
pin_repo() {
    mkdir -p "$PREFIX/etc/apt" "$PREFIX/etc/apt/sources.list.d" 2>/dev/null
    printf 'deb %s stable main\n' "$1" > "$PREFIX/etc/apt/sources.list"
    # Repair root/x11 lists only if they already exist, same host.
    host="${1%/apt/termux-main}"
    [ -f "$PREFIX/etc/apt/sources.list.d/root.list" ] && \
        printf 'deb %s/apt/termux-root root stable\n' "$host" > "$PREFIX/etc/apt/sources.list.d/root.list"
    [ -f "$PREFIX/etc/apt/sources.list.d/x11.list" ] && \
        printf 'deb %s/apt/termux-x11 x11 main\n' "$host" > "$PREFIX/etc/apt/sources.list.d/x11.list"
}
apt_update() {
    for repo in $OFFICIAL_REPOS; do
        pin_repo "$repo"
        rm -rf "$PREFIX/var/lib/apt/lists/partial" 2>/dev/null
        mkdir -p "$PREFIX/var/lib/apt/lists/partial" 2>/dev/null
        echo "[RoutX] apt update via $repo" >> "$LOG"
        if setsid apt-get update -o Acquire::Retries=3 </dev/null >> "$LOG" 2>&1; then
            return 0
        fi
        echo "[RoutX] update failed via $repo (GPG/mirror), trying alternate..." >> "$LOG"
        # Clear possibly-poisoned lists before the alternate attempt.
        rm -f "$PREFIX/var/lib/apt/lists/"*InRelease "$PREFIX/var/lib/apt/lists/"*Release* 2>/dev/null
    done
    return 1
}
apt_quiet() { setsid apt-get "$@" </dev/null >> "$LOG" 2>&1; }

curl_ok() { command -v curl >/dev/null 2>&1 && curl --version >/dev/null 2>&1; }
wget_ok() { command -v wget >/dev/null 2>&1 && wget --version >/dev/null 2>&1; }

printf '\033[1;31m%s\033[0m\n' "RoutX - KaliGPT installer"
say "Installing KaliGPT (official upstream installer, non-commercial use)."

say "Updating package lists (quiet, details in log)..."
apt_update || fail "Package update failed on official mirrors."
say "Upgrading base packages (repairs broken curl/openssl)..."
apt_quiet upgrade -y -o Dpkg::Options::=--force-confold \
    || apt_quiet upgrade -y || fail "Package upgrade failed."
say "Installing download tools (openssl, curl, wget)..."
apt_quiet install -y openssl libcurl curl wget \
    || fail "Could not install download tools."
if ! curl_ok; then
    say "curl is broken, reinstalling openssl + curl..."
    apt_quiet install -y --reinstall openssl curl libcurl || true
fi
if ! wget_ok; then
    say "wget is broken, reinstalling openssl + wget..."
    apt_quiet install -y --reinstall openssl wget libcurl || true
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
