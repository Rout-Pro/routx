#!/data/data/com.termux/files/usr/bin/bash
# RoutX Tools sidebar: one-tap install + guided run for safe, useful tools.
# Tools are fetched at runtime from their official repos/packages (not
# bundled). Educational use only: public information, your own systems, or
# systems you have clear permission to test. No phishing, no bombing, no
# brute-force tools are included in RoutX.
TOOL="${1:-}"
cd "$HOME" || exit 1
mkdir -p "$HOME/.routx/tools" "$HOME/osint-results"
LOG="$HOME/.routx/tool-install.log"
MARKER="$HOME/.routx/tools/$TOOL.installed"
VENV="$HOME/.routx/tools-venv"
export DEBIAN_FRONTEND=noninteractive

say() { printf '\n[RoutX] %s\n' "$*"; }
fail() {
    printf '\n[RoutX] ERROR: %s\n' "$*"
    echo "[RoutX] Last log lines ($LOG):"
    tail -n 25 "$LOG" 2>/dev/null
    echo "[RoutX] This tool could not be installed on this device/repo."
    [ -n "$FALLBACK" ] && echo "[RoutX] Honest alternative: $FALLBACK"
    echo "[RoutX] Check internet, close this session, then tap the tool to retry."
    exit 1
}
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
apt_install() { # apt_install pkg...
    pin_and_update || return 1
    setsid apt-get install -y "$@" </dev/null >> "$LOG" 2>&1
}
ensure_python() {
    command -v python3 >/dev/null 2>&1 || apt_install python openssl ca-certificates || return 1
    [ -x "$VENV/bin/python" ] || python3 -m venv "$VENV" >> "$LOG" 2>&1 || return 1
    "$VENV/bin/python" -m pip install --upgrade pip >> "$LOG" 2>&1 || true
}
pip_install() { # pip_install package
    ensure_python || return 1
    "$VENV/bin/python" -m pip install --upgrade "$1" >> "$LOG" 2>&1
}
git_tool() { # git_tool dir url
    command -v git >/dev/null 2>&1 || apt_install git || return 1
    if [ -d "$HOME/.routx/tools/$1/.git" ]; then
        git -C "$HOME/.routx/tools/$1" pull --ff-only >> "$LOG" 2>&1 || true
    else
        rm -rf "$HOME/.routx/tools/$1"
        git clone --depth 1 "$2" "$HOME/.routx/tools/$1" >> "$LOG" 2>&1 || return 1
    fi
}
git_python_tool() { # git_python_tool dir url
    git_tool "$1" "$2" || return 1
    ensure_python || return 1
    if [ -f "$HOME/.routx/tools/$1/requirements.txt" ]; then
        "$VENV/bin/python" -m pip install -r "$HOME/.routx/tools/$1/requirements.txt" >> "$LOG" 2>&1 || true
    fi
}
go_install() { # go_install module@latest binname
    command -v go >/dev/null 2>&1 || apt_install golang || return 1
    GOPATH="$HOME/.routx/gopath" GOBIN="$PREFIX/bin" go install "$1" >> "$LOG" 2>&1
    command -v "$2" >/dev/null 2>&1
}
valid() { printf '%s' "$1" | grep -Eq '^[A-Za-z0-9._:/@-]{1,128}$'; }
prompt_loop() { # prompt_loop label command-template-with-{}
    while true; do
        printf '\n%s (or q to quit): ' "$1"
        IFS= read -r input || break
        case "$input" in q|Q|"") break ;; esac
        valid "$input" || { echo "[RoutX] Invalid input characters."; continue; }
        eval "${2//\{\}/$input}"
    done
}

TITLE="$TOOL"; FALLBACK=""; WARN=""
case "$TOOL" in
    nixsint|webosint|helix|enola|userscanner|blackbird|mrholmes|recondog|ghosttrack|tookie|ipinfo)
        WARN="Public information only. Respect privacy: no harassment, no private data, no doxxing. A matching username is a lead, not proof of identity." ;;
    nikto|sqlmap|httpx|subfinder)
        WARN="Own-system security testing only: test only websites/systems you own or have clear written permission to test." ;;
esac

install_tool() {
    say "Installing $TITLE (one time, quiet, details in log)..."
    case "$TOOL" in
        nixsint)    FALLBACK="Sherlock (OSINT in dock)"; git_python_tool nixsint https://github.com/Unknownx007/NixSINT ;;
        webosint)   FALLBACK="DNS Lookup in Networking"; git_python_tool webosint https://github.com/C3n7ral051nt4g3ncy/WebOSINT ;;
        helix)      FALLBACK="Sherlock (OSINT in dock)"; pip_install helix-osint ;;
        enola)      FALLBACK="Sherlock (OSINT in dock)"; apt_install enola || go_install github.com/theyahya/enola@latest enola ;;
        userscanner) FALLBACK="Sherlock (OSINT in dock)"; pip_install user-scanner || git_python_tool user-scanner https://github.com/kaifcodec/user-scanner ;;
        blackbird)  FALLBACK="Sherlock (OSINT in dock)"; pip_install blackbird-osint || git_python_tool blackbird https://github.com/antoniaci/blackbird ;;
        mrholmes)   FALLBACK="Sherlock (OSINT in dock)"; git_python_tool mrholmes https://github.com/Lucksi/Mr.Holmes ;;
        recondog)   FALLBACK="DNS Lookup / Nmap in Networking"; git_python_tool recondog https://github.com/s0md3v/ReconDog ;;
        ghosttrack) FALLBACK="IP Info / Sherlock in OSINT"; git_python_tool ghosttrack https://github.com/HunxByts/GhostTrack ;;
        tookie)     FALLBACK="Sherlock (OSINT in dock)"; git_python_tool tookie https://github.com/Alfredredbird/tookie-osint ;;
        ipinfo)     apt_install curl jq ;;
        dns)        apt_install dnsutils ;;
        httpx)      FALLBACK="curl -I for one site"; apt_install httpx || go_install github.com/projectdiscovery/httpx/cmd/httpx@latest httpx ;;
        subfinder)  FALLBACK="DNS Lookup in Networking"; apt_install subfinder || go_install github.com/projectdiscovery/subfinder/v2/cmd/subfinder@latest subfinder ;;
        cloudflared) apt_install cloudflared || go_install github.com/cloudflare/cloudflared/cmd/cloudflared@latest cloudflared ;;
        wget)       apt_install wget ;;
        nikto)      FALLBACK="Nmap service scan of your own server"; apt_install nikto || git_tool nikto https://github.com/sullo/nikto ;;
        sqlmap)     FALLBACK="manual testing of your own app"; apt_install sqlmap || git_tool sqlmap https://github.com/sqlmapproject/sqlmap ;;
        bottom)     FALLBACK="Htop in Utilities"; apt_install bottom ;;
        gnupg)      apt_install gnupg ;;
        htop)       apt_install htop ;;
        weather)    apt_install curl ;;
        fastfetch)  FALLBACK="Neofetch in Utilities"; apt_install fastfetch ;;
        neofetch)   FALLBACK="Fastfetch in Utilities"; apt_install neofetch ;;
        cmatrix)    apt_install cmatrix ;;
        lolcat)     FALLBACK="plain echo"; apt_install lolcat || { ensure_python && pip_install lolcat; } ;;
        python)     apt_install python ;;
        php)        apt_install php ;;
        ubuntu)     apt_install proot-distro && proot-distro install ubuntu >> "$LOG" 2>&1 ;;
        *) echo "Unknown tool: $TOOL"; exit 1 ;;
    esac
}

printf '\033[1;31mRoutX - %s\033[0m\n' "$TOOL"
[ -n "$WARN" ] && printf '%s\n' "Educational use only. $WARN"

if [ ! -f "$MARKER" ]; then
    install_tool || fail "Could not install $TOOL."
    touch "$MARKER"
    say "$TOOL installed."
fi

case "$TOOL" in
    nixsint)    prompt_loop "Username to search" "\"$VENV/bin/python\" \"$HOME/.routx/tools/nixsint/NixSINT.py\" -u {} 2>/dev/null || \"$VENV/bin/python\" \"$HOME/.routx/tools/nixsint\"/*.py -u {}" ;;
    webosint)   prompt_loop "Domain to check" "\"$VENV/bin/python\" \"$HOME/.routx/tools/webosint/webosint.py\" -d {} 2>/dev/null || \"$VENV/bin/python\" \"$HOME/.routx/tools/webosint\"/*.py -d {}" ;;
    helix)      prompt_loop "Username to search" "\"$VENV/bin/helix-osint\" -u {}" ;;
    enola)      prompt_loop "Username to search" "enola {}" ;;
    userscanner) prompt_loop "Username to search" "\"$VENV/bin/user-scanner\" -u {} 2>/dev/null || \"$VENV/bin/python\" \"$HOME/.routx/tools/user-scanner/user_scanner.py\" -u {}" ;;
    blackbird)  prompt_loop "Username to search" "\"$VENV/bin/blackbird\" --username {} 2>/dev/null || (cd \"$HOME/.routx/tools/blackbird\" && \"$VENV/bin/python\" blackbird.py --username {})" ;;
    mrholmes)   (cd "$HOME/.routx/tools/mrholmes" && "$VENV/bin/python" MrHolmes.py 2>/dev/null || "$VENV/bin/python" *.py) ;;
    recondog)   (cd "$HOME/.routx/tools/recondog" && "$VENV/bin/python" dog.py 2>/dev/null || "$VENV/bin/python" *.py) ;;
    ghosttrack) (cd "$HOME/.routx/tools/ghosttrack" && "$VENV/bin/python" GhostTrack.py 2>/dev/null || "$VENV/bin/python" *.py) ;;
    tookie)     (cd "$HOME/.routx/tools/tookie" && "$VENV/bin/python" tookie-osint.py 2>/dev/null || "$VENV/bin/python" *.py) ;;
    ipinfo)     prompt_loop "Public IP address" "curl -s https://ipapi.co/{}/json/ | jq . 2>/dev/null || curl -s https://ipapi.co/{}/json/" ;;
    dns)        prompt_loop "Domain name" "dig {} +short; dig {} MX +short; dig {} TXT +short" ;;
    httpx)      prompt_loop "Website URL (your own site)" "echo {} | httpx -silent -title -status-code" ;;
    subfinder)  prompt_loop "Your domain" "subfinder -d {} -silent" ;;
    cloudflared) echo "[RoutX] Cloudflare Tunnel. Example: cloudflared tunnel --url http://localhost:8080"; echo "[RoutX] Type exit to close."; bash ;;
    wget)       prompt_loop "File URL to download" "wget {}" ;;
    nikto)      prompt_loop "Your own website URL" "nikto -h {} 2>/dev/null || perl \"$HOME/.routx/tools/nikto/program/nikto.pl\" -h {}" ;;
    sqlmap)     prompt_loop "Your own test URL with parameter" "sqlmap -u {} --batch --level=1 2>/dev/null || python3 \"$HOME/.routx/tools/sqlmap/sqlmap.py\" -u {} --batch --level=1" ;;
    bottom)     btm ;;
    gnupg)      echo "[RoutX] GnuPG ready. Examples: gpg --gen-key | gpg -c file | gpg file.gpg"; bash ;;
    htop)       htop ;;
    weather)    prompt_loop "City name" "curl -s wttr.in/{}?format=3" ;;
    fastfetch)  fastfetch ;;
    neofetch)   neofetch ;;
    cmatrix)    echo "[RoutX] Matrix rain. Press q to stop."; cmatrix -s ;;
    lolcat)     echo "RoutX by Gyan - rainbow text" | lolcat 2>/dev/null || echo "RoutX by Gyan" | "$VENV/bin/lolcat" ;;
    python)     python3 ;;
    php)        echo "[RoutX] PHP ready. Example: php -S localhost:8080"; php -v; bash ;;
    ubuntu)     proot-distro login ubuntu ;;
esac
echo "[RoutX] $TOOL closed."
