#!/data/data/com.termux/files/usr/bin/bash
# RoutX Kali launcher: shows the Kali header on every Linux tap, then
# execs the official NetHunter launcher (nh). Idempotent.
cd "$HOME" || exit 1

if [ ! -x "$PREFIX/bin/nh" ] && [ ! -x "$PREFIX/bin/nethunter" ]; then
    echo "[RoutX] Kali is not installed yet. Close this session and tap Linux to install."
    exit 1
fi

# Keep a Kali MOTD inside the rootfs (only create/refresh our own file,
# never overwrite a user-customized one).
for d in kali-arm64 kali-armhf; do
    if [ -d "$HOME/$d/etc" ]; then
        if [ ! -f "$HOME/$d/etc/motd" ] || grep -q "RoutX" "$HOME/$d/etc/motd" 2>/dev/null; then
            printf '%s\n' \
                "Kali Linux (NetHunter Rootless) via RoutX" \
                "Type 'exit' to leave Kali and return to RoutX." \
                > "$HOME/$d/etc/motd" 2>/dev/null || true
        fi
    fi
done

printf '\033[1;31m'
printf '%s\n' \
    '  _  __     _ _   _     _' \
    ' | |/ /__ _| (_) | |   (_)_ __  _   ___  __' \
    ' |   // _` | | | | |   | |  _ \| | | \ \/ /' \
    ' | . \ (_| | | | | |___| | | | | |_| |>  <' \
    ' |_|\_\__,_|_|_| |_____|_|_| |_|\__,_/_/\_\'
printf '\033[0m'
printf '%s\n' \
    ' Kali Linux - NetHunter Rootless (proot, no root) via RoutX' \
    ' Type exit to leave Kali and return to RoutX.' \
    ''

if [ -x "$PREFIX/bin/nh" ]; then
    exec nh
else
    exec nethunter
fi
