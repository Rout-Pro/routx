# RoutX

**RoutX by Gyan** — a black & red premium Android terminal and Linux environment.

> **v1.0.2 (stable signing):** RoutX is now signed with one permanent release
> key, so future updates install over the top. One time only: if updating
> from v1.0.1 or older shows a package/signature conflict, uninstall the old
> RoutX once, then install v1.0.2 (uninstalling removes the old terminal
> home, including any Kali install inside it). v1.0.2 also repairs broken
> `wget`/`libssl` before the Kali install, keeps package noise in a log,
> and shows the Kali header on every Linux tap.

Tap the small **Tools** button on the left edge to open the searchable,
categorized **Tools sidebar** (Linux, OSINT, Networking, Security (own
system), Utilities, Programming): every tool is listed with its installed
status, and tapping one installs it automatically the first time (official
packages/repos at runtime, not bundled) and runs it in the terminal.
Included: Kali, KaliGPT, Ubuntu (proot-distro); Sherlock, NixSINT, WebOSINT,
IP Info, Helix, Enola, User-Scanner, Blackbird, Mr.Holmes, ReconDog,
GhostTrack, Tookie-OSINT; Nmap, Netcat, Ping, Traceroute, RustScan, DNS
Lookup, Httpx, Subfinder, Cloudflared, Wget; Nikto and SQLMap (own-system
testing only, with warnings); Bottom, GnuPG, Htop, Weather, Fastfetch,
Neofetch, CMatrix, Lolcat; Python and PHP. Educational/public-information
and own-system use only. **No phishing, bombing or brute-force tools.**
Also added from the termuxcommands.com inventory: Aliens Eye, CB
UserHunter, OPRecon, PhoneXtract, pHunter, PhoneInfoga, PhoneScope (original RoutX metadata lookup using the
phonenumbers library; public metadata only, no live location), UserFinder,
UserRecon, TikOSINT, GRIM, WebInfo, WebSift, Subdump, Recon-ng, GitGhost
(own-repo secret scan), Apache, Black Encrypto and Jarvis Welcome.
Excluded on purpose: Zphisher (phishing), TBomb (bombing), Joker/Hydra
(brute force), CUPP/Pydictor (password wordlists), Hashcat (password
cracking), LeakSearch (leaked passwords), Metasploit/PHP2Shell/DarkFly
(exploitation/installer bundles) and spam tools.
New tools are added as one entry in the `routxTools()` config list in
`TermuxActivity` plus a case in `res/raw/routx_tool.sh`.

## RoutX dock: Terminal, Linux (Kali), KaliGPT, OSINT, Settings

- **Terminal** goes to your normal shell session. New installs and existing
  installs show a **Welcome to RoutX** message (a customized MOTD is preserved).
- **Linux** one-tap installs Kali Linux using the official
  [Kali NetHunter Rootless](https://www.kali.org/docs/nethunter/nethunter-rootless/)
  method (proot, no root): the real commands run automatically in a terminal session
  with visible progress, then the Kali shell (`nh`) opens by itself. Later taps open
  Kali directly.
- **KaliGPT** one-tap fetches and runs the official upstream installer of
  [KaliGPT](https://github.com/SudoHopeX/KaliGPT) by **Krishna Dwivedi | SudoHopeX**,
  under the **SudoHopeX Non-Commercial Software License 2025** (non-commercial use
  only, attribution required). KaliGPT code is **not** bundled or copied into RoutX;
  it is downloaded from upstream at runtime when you tap Install. You enter your own
  API key in the terminal (`kaligpt --setup-keys`); until then it is NOT CONFIGURED.
- **OSINT** one-tap installs [Sherlock](https://github.com/sherlock-project/sherlock)
  (MIT) from PyPI into a private Python venv and prompts for a username. It
  checks only public profiles. Educational use only: respect privacy, no
  harassment, no private data, no doxxing; a matching username is a lead, not
  proof of identity. Results are saved under `~/osint-results/`.
- **Networking tools** in the Tools sidebar: Nmap, Netcat, Ping, Traceroute
  and RustScan one-tap install and prompt for a target. Educational use on
  your own network only. If RustScan is unavailable for the device/repo,
  RoutX honestly falls back to a fast Nmap top-ports scan.
- Use Kali and KaliGPT only for lawful, ethical security work on systems you own or
  have permission to test.

## Working with packages

- Search packages: `pkg search <query>`
- Install a package: `pkg install <package>`
- Upgrade packages: `pkg upgrade`

## Help

Report RoutX issues at https://github.com/Rout-Pro/routx/issues

## License

RoutX is based on [Termux](https://github.com/termux/termux-app) and is released
under the **GPLv3 only** license, same as the original Termux app. Terminal
emulator/view libraries keep their Apache 2.0 exception (see `LICENSE.md` and
`termux-shared/LICENSE.md`). All original copyright and license notices are kept
intact, and the full source of this build is in this repository.

> Note: the Android package name intentionally stays `com.termux`, because the
> bootstrap binaries have the `/data/data/com.termux` path hardcoded. If the
> official Termux app is already installed, uninstall it first if Android reports
> a signature conflict. Internal package, path and command names from the
> bootstrap are kept unchanged so packages keep working; everything you see in
> the app is RoutX.
