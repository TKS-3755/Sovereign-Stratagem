# Rules review: what is wrong, contradictory or ambiguous

You asked me to say what is wrong or ambiguous while building the digital edition. Everything below is a place where the rulebook (*Sovereign's Stratagem: Original*) needed a decision. For each one the game uses the **Default** shown. Most defaults live in one small function, so they are cheap to change if you disagree.

Items marked **(your answer)** were settled by you; the rest are my calls.

## A. Contradictions inside the rulebook

| # | Where | Problem | Default used |
|---|-------|---------|--------------|
| A1 | Sovereign "One Immobilized" vs. "Stalemate" | One says an immobilized side loses if the opponent could move; the other says no legal moves with zero seals is a draw. | **(your answer)** Immobilized side **loses** if the opponent has a legal move; if neither side can move it is a draw. |
| A2 | Illusionist | "swaps with any friendly piece **anywhere**" vs. "in the **5x5 range**". | **(your answer)** Anywhere on the board. |
| A3 | Inquisitor | "lose abilities **and movement**" and "cannot move for 1 full move" vs. "only lasts one turn after the Inquisitor moves". | **(your answer)** A piece beside an Inquisitor has no special abilities **for as long as it stays beside it**; a piece that becomes adjacent (either side moved) is **held for its owner's next turn**, after which it may move away. The Inquisitor that moved rests its next turn. |
| A4 | Perpetual Threat | "the game is a draw" but also "the player initiating the loop must alter their move, or forfeit". | Third occurrence of a position (same side to move, same pieces, forms and holds) is an **automatic draw**. No forfeit. |
| A5 | 80-move rule vs. Momentum | "80 moves with no capture/promotion/call to arms" vs. "Low Momentum after 30 full moves, then 80 more". Also the two definitions of momentum differ. | **80 full moves (160 plies)** without a capture, promotion, Call to Arms or a piece crossing the Frontier is an automatic draw. The 30-move "low momentum" state has no effect of its own. |
| A6 | Draw claim | "no capture, promotion or call to arms in 50 moves, the players can call a draw". | After **100 plies** (50 full moves) without a capture, promotion or drop either player may claim a draw (the **Claim draw** button / `draw`). |
| A7 | Setup step 4 / Turn Structure | The card-shuffling sentence ("the starting player shuffles the cards, then the opposite player pulls 3") sits under *Turn Structure*, and Setup says "Shuffle the 16 (See More rules…)" with nothing to see. | Digital edition draws the three classes at random (or you choose them in **New game**). |
| A8 | Win by capture | "the attacking player can capture the Sovereign" but a Sovereign with any escape cannot be taken. | A Sovereign is never actually captured. **Checkmate** (attacked and no legal reply) ends the game, exactly as you describe. |
| A9 | Pikeman promotion | "executing a standard forward Maneuver **step**" - does a diagonal *capture* onto row 6 count? | Yes: any forward step or forward capture onto the Frontier or beyond promotes. A swap, raise or push never promotes. |
| A10 | Unwinnable game | "No one has legal moves and no one has the advantage: Reset occurs" under the Sovereign rules, but the Unwinnable rule is about **insufficient material + no seals**. | The reset happens when neither side has "force" and both have 0 seals (see C3). Once. A second time is a draw. |

## B. Errors in the notation appendix

1. `Pe6=V` uses `P` (Sentinel) for a Pikeman. The Pikeman is **`F`**, so promotion is `Fe6=V`.
2. The example Startpos `4plp4/11/f1f1f1f1f/...` has only 9 files in row 9; the correct row is `f1f1f1f1f1f` (11 files), as in the SS-FEN breakdown.
3. The breakdown shows `f11f1f1f1f` for row 9, which is also wrong.
4. Golem push `Ge4/Fd5-d6`: a Golem moves orthogonally into the victim's square, so `e4` cannot be the Golem's destination when the victim stands on `d5`. The game writes `Gd5/Fd5-d6` (Golem lands on d5, the Fd5 piece is pushed to d6). Crush is `GxFd5` as written.
5. `#` is described as "capture or immobilize" and `=` is both promotion and draw; promotion is only used inside a move, a draw is written `1/2-1/2`, which is how the game prints them.
6. Missing from the notation: **Mystic follow-up** after an Illusionist swap, **drop of a held Mimic**, **Mimic transformation back**. Added: `I<>h7>>d3` (swap, then the Mystic moves), `Me5»Q°`, `M«Q°e5` as in your appendix.
7. The SS-FEN's sixth field is "unused (`-`)". The game needs to save more state, so it writes comma-separated tags there when needed: `lp=<white>/<black>` (lost Pikemen), `rs=1` (reset used), `mf=<square>:<form>:<rest>` (Mimic form and rest turns), `z=<square>:<turns>` (held pieces). `-` when there is nothing to save, so your sample FEN reads exactly as written.
8. The halfmove clock counts **plies** since the last capture, promotion or drop.

## C. Ambiguities and the decision taken

### Pieces
1. **Artillery** "land directly on the enemy piece": read as in Xiangqi: after the Screen, the first piece met must be an enemy and may be any distance behind the Screen. (Strict reading would only allow the square right behind the Screen.)
2. **Assassin** "exactly 1 square orthogonally and 2 squares diagonally": one step orthogonally **or** a two-square diagonal leap (jumping).
3. **Falconer** "moves 3 squares": any distance 1-3 in the eight directions, jumping, only onto empty squares. It never captures but gives check.
4. **Necromancer** "3 square diagonally": up to 3 squares diagonally, cannot jump, may capture. (If you meant *exactly* 3 or jumping, say so.)
5. **Dervish** "exactly 2 squares": leaps over the middle square. Cleave takes enemy Pikemen/Veterans on the eight squares around the landing square.
6. **Dragoon** is the most contradictory text. Implemented: it slides 1-3 squares over empty ground, and may also **charge exactly three squares** through 1 or 2 enemies, the third square must be empty; empty squares between may be crossed, a friendly piece in the first two squares blocks the charge. This follows your last bullet ("1st enemy, 2nd empty, 3rd enemy: cannot capture").
7. **Hoplite** "cannot be captured from the front (the square directly ahead)": immune to any attacker standing **on its file in front of it** (a rook, cannon, golem, dragoon, ranger volley coming down the file). Diagonal captures and leaps from the front side are allowed. If you want the whole front half-plane protected, change `can_cap` in `ss/01_core.zmy`.
8. **Ranger Volley**: exactly five squares orthogonally with four empty squares between; also bound by the Hoplite and Inquisitor rules.
9. **Golem** into an enemy: if the square behind is empty it **pushes**; if the push is impossible (occupied/off board) it **crushes**. A Sovereign is never pushed out of its Citadel (the move is then simply unavailable). A pushed piece does not promote.
10. **Zealot** Bloodlust: bonus step goes to an empty square next to the landing square (it may step back onto its starting square); optional. It is lost if an Inquisitor stands beside the landing square once the victim is gone.
11. **Mimic**: only the tournament Mimic is implemented (the Almighty is "household" and banned). Becoming a form takes the whole turn and then rests **2 of its owner's turns** (it can still turn back at once). Forms are the three Barracks classes except Assassin and itself. In base form it cannot give check. A transformed Mimic is written with a degree mark (`C°`).
12. **Illusionist**: neither piece may be in the enemy Citadel; not with a Sentinel, Chariot, Inquisitor, another Illusionist or a base Mimic; not if either piece is beside an Inquisitor; the Sovereign only when the Illusionist stands in its own Citadel. A swapped Mystic may move again immediately (optional, its path is blocked by the Illusionist's new square).
13. **Sentinel** "never step onto the Frontier or enemy territory": enforced for its own moves; a pushed or swapped Sentinel can still end up elsewhere because those are not "steps" (swapping is banned for Sentinels anyway).
14. **Veteran** at the last rank / unpromoted Pikeman at the last rank (reached by a swap): an unpromoted Pikeman on the last rank has no move forever. Allowed as written.
15. **Inquisitor**: also affects other Inquisitors and Mimics in Inquisitor form. A held Sovereign cannot move, but pieces that are not held can still answer a check.

### Drop rules
1. "Instant Threat": a drop is illegal if the enemy Sovereign is attacked **after** the drop for any reason (including an Artillery that gains a Screen). Drops that merely build a distant threat are fine.
2. A drop must also solve a check on your own Sovereign (the rulebook's "drop a shielding piece").
3. Drop squares are the empty squares of your Citadel and the 3x3 around your Sovereign (those may lie outside the Citadel); Assassins may also use any empty Frontier square. No drops beside an Inquisitor.
4. Class supply is shared; a class that is used up cannot be drafted.

### Game flow
1. **Who moves first**: the Elo rule cannot be automated for two people at one screen; you pick (default White).
2. **Check**: an attacked Sovereign must be resolved by moving, blocking, capturing the attacker or dropping a shield. A held (Inquisitor) attacker does not give check on the turn it is held.
3. **Insufficient force** (for the Unwinnable rule): a side has force if it has any Pikeman/Veteran or any mercenary except Illusionist, Falconer and a base Mimic (a Mimic counts if it can become a capturing class). Sentinels and Sovereigns cannot cross to the enemy Citadel.
4. **Reset**: seals go back to 5 for both and the three classes back to 4 pieces each; pieces already on the board stay.
5. **Momentum event "piece crossing the Frontier"**: any piece whose move ends on the other side of row 6, or on row 6.

## D. Things I would add to the rulebook
* A one-line definition of "threaten the Sovereign" for the Mimic, Illusionist and Falconer, and whether a Falconer attack makes a *discovered* check.
* A tie-break for a Pikeman that reaches the last rank unpromoted (stuck forever).
* Whether captured Veterans count as lost *Pikemen* for the Necromancer (they do here).
* A clear order of effects when several things happen in one move (Dervish landing beside an Inquisitor; Zealot capture beside one).
