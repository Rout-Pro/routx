#!/data/data/com.termux/files/usr/bin/bash
# RoutX networking tools: one-tap install + guided run.
# Educational use on your own network / systems you may test only.
TOOL="${1:-}"
cd "$HOME" || exit 1
mkdir -p "$HOME/.routx"
LOG="$HOME/.routx/nettool-install.log"
export DEBIAN_FRONTEND=noninteractive

say() { printf '\n[RoutX] %s\n' "$*"; }
fail() {
    printf '\n[RoutX] ERROR: %s\n' "$*"
    tail -n 30 "$LOG" 2>/dev/null
    echo "[RoutX] Check internet, close this session, then tap the tool to retry."
    exit 1
}

case "$TOOL" in
    nmap)       PKG="nmap";            BIN="nmap";       TITLE="Nmap" ;;
    netcat)     PKG="netcat-openbsd";  BIN="nc";         TITLE="Netcat" ;;
    ping)       PKG="inetutils";       BIN="ping";       TITLE="Ping" ;;
    traceroute) PKG="traceroute";      BIN="traceroute"; TITLE="Traceroute" ;;
    rustscan)   PKG="rustscan";        BIN="rustscan";   TITLE="RustScan" ;;
    *) echo "Unknown tool: $TOOL"; exit 1 ;;
esac

printf '\033[1;31m%s\033[0m\n' "RoutX - $TITLE"
printf '%s\n' "Educational use only: test only your own network and devices,"
printf '%s\n' "or systems you have clear permission to test."

pin_and_update() {
    mkdir -p "$PREFIX/etc/apt" 2>/dev/null
    for repo in "https://packages.termux.dev/apt/termux-main" "https://packages-cf.termux.dev/apt/termux-main"; do
        printf 'deb %s stable main\n' "$repo" > "$PREFIX/etc/apt/sources.list"
        if setsid apt-get update -o Acquire::Retries=3 </dev/null >> "$LOG" 2>&1; then
            return 0
        fi
    done
    return 1
}

if ! command -v "$BIN" >/dev/null 2>&1; then
    say "Installing $TITLE (one time, quiet, details in log)..."
    pin_and_update || fail "Package update failed on official mirrors."
    if ! setsid apt-get install -y "$PKG" </dev/null >> "$LOG" 2>&1; then
        if [ "$TOOL" = "rustscan" ]; then
            # RustScan lives in the root repository on Termux. Adding that
            # repo is just package config; the scan itself is a normal
            # connect scan and needs no root.
            say "RustScan not in main repo, trying root repository..."
            setsid apt-get install -y root-repo </dev/null >> "$LOG" 2>&1 || true
            setsid apt-get update </dev/null >> "$LOG" 2>&1 || true
            setsid apt-get install -y rustscan </dev/null >> "$LOG" 2>&1 || true
        fi
    fi
    if ! command -v "$BIN" >/dev/null 2>&1; then
        if [ "$TOOL" = "rustscan" ]; then
            say "RustScan is not available for this device/repo."
            say "Honest alternative: fast Nmap top-ports scan instead."
            setsid apt-get install -y nmap </dev/null >> "$LOG" 2>&1 \
                || fail "Could not install Nmap alternative."
            TOOL="rustscan-alt"; BIN="nmap"
        else
            fail "Could not install $TITLE."
        fi
    else
        say "$TITLE installed."
    fi
fi

valid_host() { printf '%s' "$1" | grep -Eq '^[A-Za-z0-9._:/-]{1,128}$'; }

while true; do
    case "$TOOL" in
        netcat)
            printf '\nHost and port, example: 192.168.1.1 80  (or q to quit): '
            IFS= read -r host port || break
            [ "$host" = "q" ] || [ -z "$host" ] && break
            valid_host "$host" || { echo "[RoutX] Invalid host."; continue; }
            printf '%s' "$port" | grep -Eq '^[0-9]{1,5}$' || { echo "[RoutX] Invalid port."; continue; }
            say "Checking TCP connection to $host:$port (Ctrl+C to stop)..."
            nc -vz -w 5 "$host" "$port" ;;
        *)
            printf '\nTarget host/IP, example: 192.168.1.1  (or q to quit): '
            IFS= read -r host || break
            [ "$host" = "q" ] || [ -z "$host" ] && break
            valid_host "$host" || { echo "[RoutX] Invalid host."; continue; }
            case "$TOOL" in
                nmap)       say "Nmap connect scan of $host ..."; nmap -sT -Pn "$host" ;;
                ping)       say "Pinging $host (4 packets)..."; ping -c 4 "$host" ;;
                traceroute) say "Tracing route to $host ..."; traceroute "$host" ;;
                rustscan)   say "RustScan of $host ..."; rustscan -a "$host" ;;
                rustscan-alt) say "Fast Nmap top-ports scan of $host ..."; nmap -sT -Pn --top-ports 100 "$host" ;;
            esac ;;
    esac
done
echo "[RoutX] $TITLE closed."
