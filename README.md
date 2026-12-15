# Sovereign's Stratagem: Original (digital edition)

A two-player, one-screen digital version of the board game **Sovereign's Stratagem: Original**, written entirely in [Zoomy](https://github.com/TKS-3755/zoomy), the English-like programming language.

* **Terminal game**: a native, dependency-free executable (about 60 KB) with a coloured board.
* **Browser game**: one self-contained HTML file with a clickable board. The same Zoomy engine runs inside it as WebAssembly; nothing is sent anywhere.
* **Full rules**: 11x11 board, Citadels and Frontier, base units, Draft Seals and Call to Arms, all 16 mercenary classes (three random per game), chess-style check, checkmate and stalemate, repetition, an Inquisitor win rule, a once-per-game reset for unwinnable positions (computed from a table of which piece sets can ever mate: `tools/kits.py`), a Household mode (Almighty instead of Mimic), 50/80-move rules, the Unwinnable reset, SSN notation and SS-FEN.

No AI opponent yet: first milestone is 1-on-1 play.

> Rulebooks: [rules/Original.md](rules/Original.md) (the December 2026 revision; the engine follows it rule for rule, and `tests/test_flow.py` has a section for the rules it made explicit), [rules/Simplified.md](rules/Simplified.md).

## Play

Browser: open `web/sovereigns-stratagem.html` (no server needed). Click a piece, then a highlighted square; click a Barracks card to Call to Arms; or type SSN.

Terminal (needs Zoomy 8+):

```sh
tools/make.sh            # builds build/sovereign
build/sovereign
```

Commands: `moves [square]`, `show`, `cards`, `record`, `fen`, `load <SS-FEN>`, `undo`, `draw`, `resign`, `new [letters] [white|black] [official|household] [seed]`, `help`, `quit`. Moves are SSN (`Fe4`, `Axd5`, `K@e5`, `I<>e4`, `S!xc5`, `Zxd5>>e6`, `Dxd5d6`, `N+Fe4`, `Me5»Q°`, ...) or coordinates (`e3e4`). Case and the `x` are optional.

## Build

```sh
tools/make.sh            # terminal binary
python3 tools/build_web.py   # web/sovereigns-stratagem.html (needs a Zoomy checkout; set ZOOMY_DIR)
tests/run_all.sh         # build + all tests
```

`ZOOMY=...` / `ZOOMY_DIR=...` point at your Zoomy compiler (`zoomy.py`).

## How it is built

* `ss/*.zmy`: the engine in numbered parts (state, move generation, rules, game flow, notation, views, commands). `tools/build.py` joins them into `sovereign.zmy` (terminal) and `sovereign_web.zmy` (browser engine); only the seed and mode lines differ.
* The engine is number-only so it compiles to both native code and WebAssembly. The browser keeps the game history itself and replays it into a fresh engine on every click; the engine answers with the board, the legal moves and their SSN text.
* Web protocol, one line per fact: `G` game info, `B` barracks, `P` piece, `F` SS-FEN, `L` legal move (`index from to kind aux text`), `E` end.

## Tests

* `tests/test_rules.py`: per-piece scenarios (movement, captures, abilities, drops, Inquisitor, shield wall ...), run against the real engine through `load`.
* `tests/test_flow.py`: checkmate, stalemate, the Inquisitor win, the Almighty, repetition, undo, special moves applied, Mimic.
* `tests/fuzz.py`: random playouts across random Barracks, checking invariants (one Sovereign each, Citadel, Pikeman limit, no crashes) and that every move kind occurs.
* `tests/browser_check.js`: headless Chromium plays clicks, a typed move, a drop and an undo, and fails on any console error.
