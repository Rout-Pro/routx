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
    nixsint|webosint|helix|enola|userscanner|blackbird|mrholmes|recondog|ghosttrack|tookie|ipinfo|aliens|cbhunter|oprecon|phonextract|phunter|phoneinfoga|phonescope|userfinder|userrecon|tikosint)
        WARN="Public information only. Respect privacy: no harassment, no private data, no doxxing. A matching username is a lead, not proof of identity." ;;
    nikto|sqlmap|httpx|subfinder|grim|webinfo|websift|subdump|reconng|gitghost)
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
        aliens)     FALLBACK="Sherlock (OSINT in dock)"; git_python_tool aliens https://github.com/arxhr007/Aliens_eye ;;
        cbhunter)   FALLBACK="Sherlock (OSINT in dock)"; git_python_tool cbhunter https://github.com/ciberbrigada/cb-userhunter ;;
        oprecon)    FALLBACK="IP Info / PhoneInfoga in OSINT"; git_python_tool oprecon https://github.com/AbirHasan2005/OPRecon ;;
        phonextract) FALLBACK="PhoneInfoga in OSINT"; git_python_tool phonextract https://github.com/thakur2309/phonextract ;;
        phunter)    FALLBACK="PhoneInfoga in OSINT"; git_python_tool phunter https://github.com/N0rz3/Phunter ;;
        phoneinfoga) FALLBACK="PhoneXtract in OSINT"; apt_install phoneinfoga || go_install github.com/sundowndev/phoneinfoga@latest phoneinfoga ;;
        phonescope) FALLBACK="PhoneInfoga in OSINT"; pip_install phonenumbers ;;
        phonescope)
        cat > "$HOME/.routx/phonescope.py" <<'PYEOF'
import sys
import phonenumbers
from phonenumbers import carrier, geocoder, timezone, PhoneNumberType

raw = sys.argv[1].strip()
try:
    num = phonenumbers.parse(raw, None if raw.startswith("+") else "IN")
except Exception as e:
    print("[PhoneScope] Could not parse that number:", e)
    print("[PhoneScope] Use country code, example: +919876543210")
    raise SystemExit
types = {
    PhoneNumberType.FIXED_LINE: "Fixed line / landline",
    PhoneNumberType.MOBILE: "Mobile",
    PhoneNumberType.FIXED_LINE_OR_MOBILE: "Fixed line or mobile",
    PhoneNumberType.TOLL_FREE: "Toll free",
    PhoneNumberType.PREMIUM_RATE: "Premium rate",
    PhoneNumberType.SHARED_COST: "Shared cost",
    PhoneNumberType.VOIP: "VoIP",
    PhoneNumberType.PERSONAL_NUMBER: "Personal number",
    PhoneNumberType.PAGER: "Pager",
    PhoneNumberType.UAN: "UAN",
    PhoneNumberType.VOICEMAIL: "Voicemail",
    PhoneNumberType.UNKNOWN: "Unknown",
}
print("\n[PhoneScope] Public metadata only - no live location, no tracking, no owner name.")
print("  Possible number :", "yes" if phonenumbers.is_possible_number(num) else "no")
print("  Valid number    :", "yes" if phonenumbers.is_valid_number(num) else "no")
print("  Country / region:", geocoder.description_for_number(num, "en") or phonenumbers.region_code_for_number(num) or "unknown")
print("  Country code    : +{}".format(num.country_code))
print("  National number :", num.national_number)
print("  Carrier         :", carrier.name_for_number(num, "en") or "unknown (original carrier; ported numbers may differ)")
print("  Line type       :", types.get(phonenumbers.number_type(num), "Unknown"))
tz = timezone.time_zones_for_number(num)
print("  Time zone(s)    :", ", ".join(tz) if tz else "unknown")
print("  E.164 format    :", phonenumbers.format_number(num, phonenumbers.PhoneNumberFormat.E164))
print("  International   :", phonenumbers.format_number(num, phonenumbers.PhoneNumberFormat.INTERNATIONAL))
print("  National format :", phonenumbers.format_number(num, phonenumbers.PhoneNumberFormat.NATIONAL))
print("  RFC3966         :", phonenumbers.format_number(num, phonenumbers.PhoneNumberFormat.RFC3966))
PYEOF
        while true; do
            printf '\nPhone number with country code, example +919876543210 (or q to quit): '
            IFS= read -r input || break
            case "$input" in q|Q|"") break ;; esac
            if printf '%s' "$input" | grep -Eq '^\+?[0-9 ()-]{7,20}$'; then
                "$VENV/bin/python" "$HOME/.routx/phonescope.py" "$input"
            else
                echo "[RoutX] Invalid number. Use digits with country code, example +919876543210"
            fi
        done ;;
    userfinder) FALLBACK="Sherlock (OSINT in dock)"; git_tool userfinder https://github.com/mishakorzik/UserFinder ;;
        userrecon)  FALLBACK="Sherlock (OSINT in dock)"; git_tool userrecon https://github.com/wishihab/userrecon ;;
        tikosint)   FALLBACK="Sherlock (OSINT in dock)"; apt_install curl jq ;;
        grim)       FALLBACK="WebOSINT in OSINT"; apt_install php && git_tool grim https://github.com/nanotech22/grim-website ;;
        webinfo)    FALLBACK="DNS Lookup in Networking"; apt_install golang && go_install github.com/krishpranav/webinfo@latest webinfo ;;
        websift)    FALLBACK="WebOSINT in OSINT"; git_tool websift https://github.com/s-r-e-e-r-a-j/WebSift ;;
        subdump)    FALLBACK="Subfinder in Networking"; git_python_tool subdump https://github.com/HunxByts/SubDump ;;
        reconng)    FALLBACK="ReconDog in OSINT"; git_python_tool reconng https://github.com/lanmaster53/recon-ng ;;
        gitghost)   FALLBACK="gitleaks-style manual check of your own repo"; apt_install git ;;
        apache)     apt_install apache2 ;;
        encrypto)   FALLBACK="GnuPG in Utilities"; git_python_tool encrypto https://github.com/Cyber-Dioxide/Black-Encrypto ;;
        jarvis)     apt_install termux-api || apt_install espeak ;;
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
    aliens)     (cd "$HOME/.routx/tools/aliens" && "$VENV/bin/python" aliens_eye.py 2>/dev/null || "$VENV/bin/python" *.py) ;;
    cbhunter)   prompt_loop "Username to search" "(cd \"$HOME/.routx/tools/cbhunter\" && \"$VENV/bin/python\" cb-userhunter.py {} 2>/dev/null || \"$VENV/bin/python\" *.py {})" ;;
    oprecon)    (cd "$HOME/.routx/tools/oprecon" && "$VENV/bin/python" OPRecon.py 2>/dev/null || "$VENV/bin/python" *.py) ;;
    phonextract) prompt_loop "Phone number with country code" "(cd \"$HOME/.routx/tools/phonextract\" && \"$VENV/bin/python\" phonextract.py -n {} 2>/dev/null || \"$VENV/bin/python\" *.py {})" ;;
    phunter)    (cd "$HOME/.routx/tools/phunter" && "$VENV/bin/python" phunter.py 2>/dev/null || "$VENV/bin/python" *.py) ;;
    phoneinfoga) prompt_loop "Phone number with country code" "phoneinfoga scan -n {}" ;;
    phonescope)
        cat > "$HOME/.routx/phonescope.py" <<'PYEOF'
import sys
import phonenumbers
from phonenumbers import carrier, geocoder, timezone, PhoneNumberType

raw = sys.argv[1].strip()
try:
    num = phonenumbers.parse(raw, None if raw.startswith("+") else "IN")
except Exception as e:
    print("[PhoneScope] Could not parse that number:", e)
    print("[PhoneScope] Use country code, example: +919876543210")
    raise SystemExit
types = {
    PhoneNumberType.FIXED_LINE: "Fixed line / landline",
    PhoneNumberType.MOBILE: "Mobile",
    PhoneNumberType.FIXED_LINE_OR_MOBILE: "Fixed line or mobile",
    PhoneNumberType.TOLL_FREE: "Toll free",
    PhoneNumberType.PREMIUM_RATE: "Premium rate",
    PhoneNumberType.SHARED_COST: "Shared cost",
    PhoneNumberType.VOIP: "VoIP",
    PhoneNumberType.PERSONAL_NUMBER: "Personal number",
    PhoneNumberType.PAGER: "Pager",
    PhoneNumberType.UAN: "UAN",
    PhoneNumberType.VOICEMAIL: "Voicemail",
    PhoneNumberType.UNKNOWN: "Unknown",
}
print("\n[PhoneScope] Public metadata only - no live location, no tracking, no owner name.")
print("  Possible number :", "yes" if phonenumbers.is_possible_number(num) else "no")
print("  Valid number    :", "yes" if phonenumbers.is_valid_number(num) else "no")
print("  Country / region:", geocoder.description_for_number(num, "en") or phonenumbers.region_code_for_number(num) or "unknown")
print("  Country code    : +{}".format(num.country_code))
print("  National number :", num.national_number)
print("  Carrier         :", carrier.name_for_number(num, "en") or "unknown (original carrier; ported numbers may differ)")
print("  Line type       :", types.get(phonenumbers.number_type(num), "Unknown"))
tz = timezone.time_zones_for_number(num)
print("  Time zone(s)    :", ", ".join(tz) if tz else "unknown")
print("  E.164 format    :", phonenumbers.format_number(num, phonenumbers.PhoneNumberFormat.E164))
print("  International   :", phonenumbers.format_number(num, phonenumbers.PhoneNumberFormat.INTERNATIONAL))
print("  National format :", phonenumbers.format_number(num, phonenumbers.PhoneNumberFormat.NATIONAL))
print("  RFC3966         :", phonenumbers.format_number(num, phonenumbers.PhoneNumberFormat.RFC3966))
PYEOF
        while true; do
            printf '\nPhone number with country code, example +919876543210 (or q to quit): '
            IFS= read -r input || break
            case "$input" in q|Q|"") break ;; esac
            if printf '%s' "$input" | grep -Eq '^\+?[0-9 ()-]{7,20}$'; then
                "$VENV/bin/python" "$HOME/.routx/phonescope.py" "$input"
            else
                echo "[RoutX] Invalid number. Use digits with country code, example +919876543210"
            fi
        done ;;
    userfinder) (cd "$HOME/.routx/tools/userfinder" && bash UserFinder.sh 2>/dev/null || bash *.sh) ;;
    userrecon)  (cd "$HOME/.routx/tools/userrecon" && bash userrecon.sh 2>/dev/null || bash *.sh) ;;
    tikosint)   prompt_loop "TikTok username" "curl -s https://www.tiktok.com/@{} | grep -o '<title>[^<]*</title>' | head -1; echo '[RoutX] Public page title only. Open https://www.tiktok.com/@{} in browser for public profile.'" ;;
    grim)       prompt_loop "Your own website URL" "php \"$HOME/.routx/tools/grim\"/*.php {} 2>/dev/null || echo '[RoutX] GRIM entry not found; use WebOSINT instead.'" ;;
    webinfo)    prompt_loop "Your own website URL" "webinfo {}" ;;
    websift)    (cd "$HOME/.routx/tools/websift" && bash websift.sh 2>/dev/null || bash *.sh) ;;
    subdump)    prompt_loop "Your own domain" "(cd \"$HOME/.routx/tools/subdump\" && \"$VENV/bin/python\" subdump.py -d {} 2>/dev/null || \"$VENV/bin/python\" *.py -d {})" ;;
    reconng)    (cd "$HOME/.routx/tools/reconng" && "$VENV/bin/python" recon-ng) ;;
    gitghost)   prompt_loop "Your own GitHub repo URL" "rm -rf \"$HOME/.routx/gitghost-scan\"; git clone --depth 50 {} \"$HOME/.routx/gitghost-scan\" >>\"$LOG\" 2>&1 && grep -RInE '(api[_-]?key|secret|password|token)[[:space:]]*[:=]' \"$HOME/.routx/gitghost-scan\" --exclude-dir=.git | head -50; echo '[RoutX] Scan done. Review matches; rotate any real secret found.'" ;;
    apache)     echo "[RoutX] Apache ready. Start: httpd  Stop: httpd -k stop  Site: $PREFIX/share/apache2/default-site/htdocs"; bash ;;
    encrypto)   (cd "$HOME/.routx/tools/encrypto" && "$VENV/bin/python" *.py) ;;
    jarvis)     echo "Welcome back, Gyan. RoutX is ready."; termux-tts-speak "Welcome back, Gyan. RoutX is ready." 2>/dev/null || espeak "Welcome back, Gyan. RoutX is ready." 2>/dev/null || true ;;
esac
echo "[RoutX] $TOOL closed."
