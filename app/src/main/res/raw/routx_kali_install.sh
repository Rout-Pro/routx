#!/data/data/com.termux/files/usr/bin/bash
# RoutX one-tap Kali Linux install.
# Official method: Kali NetHunter Rootless (kali.org/docs/nethunter/
# nethunter-rootless) - the official installer script is downloaded from
# Kali (https://offs.ec/2MceZWr) and run unmodified; RoutX only repairs
# the base packages first, auto-answers its prompts (Kali Minimal), and
# verifies the result. Package-manager noise goes to a log file so mirror
# URLs do not flood the screen; real errors are shown with the log tail.
cd "$HOME" || exit 1
mkdir -p "$HOME/.routx"
LOG="$HOME/.routx/kali-install.log"
: >> "$LOG"
export DEBIAN_FRONTEND=noninteractive

say() { printf '\n[RoutX] %s\n' "$*"; }
fail() {
    printf '\n[RoutX] ERROR: %s\n' "$*"
    echo "[RoutX] Last log lines ($LOG):"
    tail -n 30 "$LOG" 2>/dev/null
    echo "[RoutX] Check internet and free space, close this session, then tap Linux to retry."
    exit 1
}
# run_quiet <description> <command...> : progress line only, details to log, 3 tries.
run_quiet() {
    desc="$1"; shift
    say "$desc"
    attempt=1
    while [ "$attempt" -le 3 ]; do
        if "$@" >> "$LOG" 2>&1; then
            return 0
        fi
        echo "[RoutX] Attempt $attempt failed, retrying..." >> "$LOG"
        attempt=$((attempt + 1))
        sleep 3
    done
    return 1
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

wget_ok() { command -v wget >/dev/null 2>&1 && wget --version >/dev/null 2>&1; }
curl_ok() { command -v curl >/dev/null 2>&1 && curl --version >/dev/null 2>&1; }

printf '\033[1;31m%s\033[0m\n' "RoutX - Kali Linux installer"
say "Installing Kali Linux (official NetHunter Rootless, no root). Keep Wi-Fi on."

# Storage permission (Android may show a permission dialog).
termux-setup-storage || true

# 1) Repair/refresh the base system first. A stale partial upgrade is what
#    breaks wget with: CANNOT LINK EXECUTABLE "wget": library
#    "libssl.so.4" not found - upgrading openssl + wget together fixes it.
say "Updating package lists (official mirror, quiet)..."
apt_update || fail "Package update failed on official mirrors."
run_quiet "Upgrading base packages (this repairs broken wget/openssl)..." \
    apt_quiet upgrade -y -o Dpkg::Options::=--force-confold \
    || apt_quiet upgrade -y || fail "Package upgrade failed."
say "Installing download tools (openssl, wget, curl, proot, tar)..."
apt_quiet install -y openssl libcurl wget curl proot tar axel xz-utils \
    || fail "Could not install download tools."

# 2) Verify the download tools actually execute; reinstall if broken.
if ! wget_ok; then
    say "wget is broken, reinstalling openssl + wget..."
    apt_quiet install -y --reinstall openssl wget libcurl || true
fi
if ! curl_ok; then
    say "curl is broken, reinstalling openssl + curl..."
    apt_quiet install -y --reinstall openssl curl libcurl || true
fi
if wget_ok; then
    DL="wget"
elif curl_ok; then
    DL="curl"
    say "wget still not working - using curl instead."
elif command -v python3 >/dev/null 2>&1; then
    DL="python3"
    say "wget/curl not working - using python3 to download the installer."
else
    say "Installing python as a download fallback..."
    apt_quiet install -y python \
        || fail "No working download tool (wget, curl or python3)."
    DL="python3"
fi
say "Download tool ready: $DL"

# 3) Download the official Kali installer, with retries + fallback tools.
download_installer() {
    case "$1" in
        wget)   wget -q --tries=3 --timeout=30 -O install-nethunter-termux https://offs.ec/2MceZWr ;;
        curl)   curl -fsSL --retry 3 --connect-timeout 30 -o install-nethunter-termux https://offs.ec/2MceZWr ;;
        python3) python3 -c "import urllib.request; urllib.request.urlretrieve('https://offs.ec/2MceZWr', 'install-nethunter-termux')" ;;
    esac
}
say "Downloading official Kali installer..."
got=0
for tool in "$DL" wget curl python3; do
    if [ "$tool" = "wget" ] && ! wget_ok; then continue; fi
    if [ "$tool" = "curl" ] && ! curl_ok; then continue; fi
    if [ "$tool" = "python3" ] && ! command -v python3 >/dev/null 2>&1; then continue; fi
    if download_installer "$tool" >> "$LOG" 2>&1 && [ -s install-nethunter-termux ]; then
        got=1
        break
    fi
    say "Download via $tool failed, trying next tool..."
done
[ "$got" = "1" ] || fail "Could not download the official Kali installer."
grep -q "NetHunter" install-nethunter-termux \
    || fail "Downloaded installer looks wrong (no NetHunter marker). Retry on a stable connection."
chmod +x install-nethunter-termux

# 4) Drop a corrupt leftover rootfs archive so the installer re-downloads it
#    (the installer skips its own SHA check when reusing an archive).
for archive in kali-nethunter-rootfs-*.tar.xz; do
    [ -f "$archive" ] || continue
    if [ -f "$archive.sha512sum" ] && ! sha512sum -c "$archive.sha512sum" >/dev/null 2>&1; then
        say "Removing corrupt leftover Kali archive: $archive"
        rm -f "$archive" "$archive.sha512sum"
    fi
done

# 5) Auto-answer the official installer's prompts, in its exact order:
#    image choice (2 = Kali Minimal), existing rootfs dir?, existing
#    archive?, delete archive at the end? A partial rootfs (dir exists but
#    no nh launcher) is deleted and recreated; a verified archive is kept.
answers="2"
if [ -d kali-arm64 ] || [ -d kali-armhf ]; then
    if [ -x "$PREFIX/bin/nh" ] || [ -x "$PREFIX/bin/nethunter" ]; then
        answers="$answers
n"
    else
        say "Found a partial Kali install - it will be recreated cleanly."
        answers="$answers
y"
    fi
fi
if ls kali-nethunter-rootfs-*.tar.xz >/dev/null 2>&1; then
    answers="$answers
n"
fi
answers="$answers
n"

say "Running official Kali installer (Kali Minimal). This downloads several hundred MB - live progress below:"
printf '%s\n' "$answers" | ./install-nethunter-termux
status=${PIPESTATUS[1]}
[ "$status" = "0" ] || fail "Official Kali installer exited with code $status."

# 6) Verify the launcher + rootfs really exist before claiming success.
if { [ -x "$PREFIX/bin/nh" ] || [ -x "$PREFIX/bin/nethunter" ]; } \
    && { [ -d kali-arm64 ] || [ -d kali-armhf ]; }; then
    say "Kali Linux installed successfully. Opening Kali..."
else
    fail "Installer finished but the Kali launcher (nh) was not found."
fi

if [ -f "$HOME/.routx/kali-launch.sh" ]; then
    exec bash "$HOME/.routx/kali-launch.sh"
else
    exec nh
fi
