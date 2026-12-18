#!/data/data/com.termux/files/usr/bin/bash
# RoutX OSINT: Sherlock (MIT, sherlock-project) public username finder.
# Installed at runtime from PyPI into a private venv; not bundled.
cd "$HOME" || exit 1
mkdir -p "$HOME/.routx" "$HOME/osint-results"
LOG="$HOME/.routx/osint-install.log"
VENV="$HOME/.routx/osint-venv"
SHERLOCK="$VENV/bin/sherlock"
export DEBIAN_FRONTEND=noninteractive

say() { printf '\n[RoutX] %s\n' "$*"; }
fail() {
    printf '\n[RoutX] ERROR: %s\n' "$*"
    echo "[RoutX] Last log lines ($LOG):"
    tail -n 30 "$LOG" 2>/dev/null
    echo "[RoutX] Check internet, close this session, then tap OSINT to retry."
    exit 1
}

printf '\033[1;31m%s\033[0m\n' "RoutX - OSINT (Sherlock)"
printf '%s\n' "Public username profile finder. Educational use only."
printf '%s\n' "Only public profiles are checked. Respect privacy: no harassment,"
printf '%s\n' "no private data, no doxxing. A matching username is a lead,"
printf '%s\n' "not proof that accounts belong to the same person."

if [ ! -x "$SHERLOCK" ]; then
    say "Installing Sherlock (one time, quiet, details in log)..."
    # Pin official package repos so a random bad mirror cannot break install.
    mkdir -p "$PREFIX/etc/apt" 2>/dev/null
    ok=0
    for repo in "https://packages.termux.dev/apt/termux-main" "https://packages-cf.termux.dev/apt/termux-main"; do
        printf 'deb %s stable main\n' "$repo" > "$PREFIX/etc/apt/sources.list"
        if setsid apt-get update -o Acquire::Retries=3 </dev/null >> "$LOG" 2>&1; then ok=1; break; fi
    done
    [ "$ok" = "1" ] || fail "Package update failed on official mirrors."
    setsid apt-get install -y python openssl ca-certificates </dev/null >> "$LOG" 2>&1 \
        || fail "Could not install Python."
    python3 -m venv "$VENV" >> "$LOG" 2>&1 || fail "Could not create Python environment."
    "$VENV/bin/python" -m pip install --upgrade pip >> "$LOG" 2>&1 || true
    "$VENV/bin/python" -m pip install --upgrade sherlock-project >> "$LOG" 2>&1 \
        || fail "Could not install Sherlock from PyPI."
    [ -x "$SHERLOCK" ] || fail "Sherlock command not found after install."
    say "Sherlock installed."
fi

while true; do
    printf '\nUsername to search (or q to quit): '
    IFS= read -r username || break
    case "$username" in
        q|Q|"") break ;;
    esac
    # Usernames only: letters, numbers, dot, underscore, hyphen.
    if ! printf '%s' "$username" | grep -Eq '^[A-Za-z0-9._-]{1,64}$'; then
        echo "[RoutX] Use only letters, numbers, dot, underscore or hyphen."
        continue
    fi
    say "Checking public profiles for: $username"
    "$SHERLOCK" "$username" --folderoutput "$HOME/osint-results" \
        || echo "[RoutX] Search finished with errors; check internet and retry."
    echo "[RoutX] Results saved in ~/osint-results/"
done
echo "[RoutX] OSINT closed."
