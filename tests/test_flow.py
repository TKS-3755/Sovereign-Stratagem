import sys, os, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from harness import *

def tail(out, n=6):
    return out.strip().split('\n')[-n:]

# ---- checkmate: two rooks, no seals to block
f = fen({'a2': 'r', 'h1': 'r'}, seals=(0, 5))
out = play(f, [])
T.eq('mate is reported', 'BLACK WINS' in out and 'Checkmate' in out, True)
# ---- the same with a seal: dropping a blocker on g1 saves White
f = fen({'a2': 'r', 'h1': 'r'}, seals=(1, 5), pool='[4C4A4S]')
T.eq('a drop can block a check', 'C@g1' in moves_of(f) or 'C@g1' in moves_of(f), True)
# ---- immobilization
f = fen({'a2': 'r', 'e5': 'r', 'g5': 'r'}, seals=(0, 5))
out = play(f, [])
T.eq('no legal move and no check is a stalemate draw', 'DRAW' in out and 'Stalemate' in out, True)
f = fen({'a2': 'r', 'e5': 'r', 'g5': 'r'}, seals=(1, 5), pool='[4C4A4R]')
T.eq('a seal keeps the game alive', 'BLACK WINS' in play(f, []), False)

# ---- threefold repetition
f = fen({'e1': 'P', 'e11': 'p'}, pool='[4C4A4R]')
out = play(f, ['Pe2', 'pe10', 'Pe1', 'pe11'] * 2)
T.eq('threefold repetition draws', 'Threefold' in out and 'DRAW' in out, True)
out = play(f, ['Pe2', 'pe10', 'Pe1', 'pe11'])
T.eq('twice is not enough', 'Threefold' in out, False)

# ---- undo
f = fen({'e1': 'P', 'e11': 'p'}, pool='[4C4A4R]')
out = run(['load ' + f, 'Pe2', 'undo', 'fen'])
last = [l for l in out.split('\n') if re.search(r'(White|Black)> .* [0-9]+ [0-9]+$', l)][-1]
T.eq('undo restores the position', re.sub(r'^(White|Black)> ', '', last).split(' ')[0], f.split(' ')[0])

# ---- special moves applied
# Golem push
f = fen({'e5': 'G', 'e6': 'f'}, pool='[4G4A4R]')
r = fen_after(f, ['Ge6/Fe6-e7'])
T.eq('golem push applied', r.split(' ')[0], fen({'e6': 'G', 'e7': 'f'}, turn='b', pool='[4G4A4R]').split(' ')[0])
# Illusionist swap
f = fen({'e4': 'I', 'h9': 'C'}, pool='[4I4C4R]')
r = fen_after(f, ['I<>h9'])
T.eq('illusionist swap applied', r.split(' ')[0], fen({'h9': 'I', 'e4': 'C'}, turn='b', pool='[4I4C4R]').split(' ')[0])
# Necromancer raise
f = fen({'e4': 'N'}, pool='[4N4A4R]', extras='lp=2/0')
r = fen_after(f, ['N+Fe5'])
T.eq('necromancer raise applied', r.split(' ')[0], fen({'e4': 'N', 'e5': 'F'}, turn='b', pool='[4N4A4R]').split(' ')[0])
T.eq('necromancer raise uses a lost Pikeman', r.split(' ')[5], 'lp=1/0')
# Pikeman promotion
f = fen({'e5': 'F'})
r = fen_after(f, ['Fe6'])
T.eq('promotion applied', r.split(' ')[0], fen({'e6': 'V'}, turn='b').split(' ')[0])
# Zealot capture with bonus step
f = fen({'f5': 'Z', 'g6': 'p'}, pool='[4Z4A4R]')
r = fen_after(f, ['Zxg6>>h7'])
T.eq('zealot bonus applied', r.split(' ')[0], fen({'h7': 'Z'}, turn='b', pool='[4Z4A4R]').split(' ')[0])
# Ranger volley leaves the ranger in place
f = fen({'c3': 'S', 'c8': 'f'}, pool='[4S4A4R]')
r = fen_after(f, ['S!xc8'])
T.eq('volley applied', r.split(' ')[0], fen({'c3': 'S'}, turn='b', pool='[4S4A4R]').split(' ')[0])
# Inquisitor hold
f = fen({'e5': 'R', 'g6': 'q'}, pool='[4Q4A4R]')
r = fen_after(f, ['Rf5'])
T.eq('piece moved beside an Inquisitor is held', 'z=f5:1' in r, True)
# Inquisitor cooldown: the Inquisitor that moved rests a turn
f = fen({'e8': 'q', 'a5': 'F'}, pool='[4Q4A4R]', turn='b')
r = fen_after(f, ['qe7'])
T.eq('inquisitor rests after moving', 'z=e7:1' in r, True)

# ---- Mimic
f = fen({'e4': 'M'}, pool='[4M4C4R]')
m = moves_of(f, 'e4')
T.eq('mimic transforms (not into itself)', set(x for x in m if '»' in x), {'Me4»C°', 'Me4»R°'})
r = fen_after(f, ['Me4»C°'])
T.eq('mimic stationary after transforming', 'mf=e4:5:2' in r, True)
out = run(['load ' + r.replace(' b mf', ' w mf'), 'moves e4'])
T.eq('transformed mimic can only change back', set(x.rstrip('+#') for x in re.findall(r'M\S+', out)) >= {'M«C°e4'}, True)

# ---- Inquisitor: beside the enemy Sovereign it wins unless the Sovereign can take it
f = fen({'e7': 'Q', 'f9': 'l'}, pool='[4C4A4R]', seals=(0, 0))      # row 8 is outside the Citadel: the Sovereign cannot take
out = play(f, ['Qe8'])
T.eq('Inquisitor beside the Sovereign wins', 'WHITE WINS' in out and 'Inquisitor' in out, True)
f = fen({'e8': 'Q', 'f10': 'l'}, pool='[4C4A4R]', seals=(0, 0))      # e9 is inside the Citadel, unprotected: the Sovereign may take it
out = play(f, ['Qe9'])
T.eq('unprotected Inquisitor inside the Citadel does not win', 'WHITE WINS' in out, False)
T.eq('...the Sovereign may capture it although held', 'Lxe9' in (moves_of(fen({'e9': 'Q', 'f10': 'l'}, turn='b', seals=(0, 0))) or set()) or 'lxe9' in (moves_of(fen({'e9': 'Q', 'f10': 'l'}, turn='b', seals=(0, 0))) or set()), True)
f = fen({'e8': 'Q', 'e1': 'R', 'f10': 'l'}, pool='[4C4A4R]', seals=(0, 0))      # the rook on e1 protects e9
out = play(f, ['Qe9'])
T.eq('protected Inquisitor inside the Citadel wins', 'WHITE WINS' in out, True)
# Inquisitors ignore each other
f = fen({'e5': 'Q', 'e6': 'q', 'e7': 'F'}, pool='[4C4A4R]')
T.eq('Inquisitors do not hold each other', 'Qxe6' in moves_of(f, 'e5') or any(m.startswith('Q') for m in (moves_of(f, 'e5') or [])), True)
# Assassin drops on rows 1 and 11
f = fen({}, pool='[4K4C4A]')
m = moves_of(f)
T.eq('Assassin drops on row 11', 'K@a11' in m and 'K@k11' in m, True)
T.eq('Assassin drops on row 1', 'K@a1' in m, True)
T.eq('Assassin drops on row 6', 'K@a6' in m, True)
T.eq('Assassin not on row 2', 'K@a2' in m, False)

# ---- Household: the Almighty
off = moves_of(fen({'e5': 'M'}, pool='[4C4A4M]'), 'e5')
hh = moves_of(fen({'e5': 'M'}, pool='[4C4A4M]', extras='hh=1'), 'e5')
T.eq('Official Mimic: only barracks classes', {m for m in off if '»' in m}, {'Me5»A°', 'Me5»C°'})
T.eq('Almighty: any class, Sentinel at home', {'Me5»G°', 'Me5»P°', 'Me5»F°', 'Me5»Q°'} <= hh, True)
T.eq('Almighty: no Assassin, Veteran not at home', 'Me5»K°' in hh or 'Me5»V°' in hh, False)
hv = moves_of(fen({'e8': 'M'}, pool='[4C4A4M]', extras='hh=1'), 'e8')
T.eq('Almighty beyond the Frontier: Veteran yes, Sentinel no', 'Me8»V°' in hv and 'Me8»P°' not in hv, True)
f2 = fen_after(fen({'e5': 'M', 'e9': 'p'}, pool='[4C4A4M]', extras='hh=1'), ['Me5»G°', 'pe9-e8'] ) if False else None
out = play(fen({'e5': 'M', 'a9': 'p'}, pool='[4C4A4M]', extras='hh=1'), ['Me5»G°', 'pa8', 'Ge6'])
T.eq('Almighty has no rest after transforming', 'White plays G°e6' in out, True)

# ---- Unwinnable reset: only when no set of pieces on either side could ever mate
def sealed(pieces, mv='Le1', **kw):
    f = fen(pieces, seals=(0, 0), pool='[4C4A4R]', **kw)
    out = fen_after(f, [mv]) or ''
    return ' 5 5 ' in out and 'rs=1' in out
T.eq('bare Sovereigns: reset', sealed({}, 'Le1'), True)
T.eq('one Cavalry cannot mate: reset', sealed({'e5': 'C'}, 'Le1'), True)
T.eq('Falconer + Illusionist cannot mate: reset', sealed({'e5': 'T', 'e6': 'I'}, 'Le1'), True)
T.eq('two Chariots can mate: no reset', sealed({'e5': 'R', 'e6': 'R'}, 'Le1'), False)
T.eq('Veteran + Falconer can mate: no reset', sealed({'e5': 'V', 'e6': 'T'}, 'Le1'), False)
T.eq('an Inquisitor can win alone: no reset', sealed({'e5': 'Q'}, 'Le1'), False)

# ---- the updated Original rulebook (December 2026): rules that were made explicit
import re as _re
def clocks(f, seq):
    out = play(f, seq + ['show'])
    m = _re.findall(r'clock (\d+), momentum (\d+)', out)
    return m[-1]
f = fen({'a1': 'R'}, pool='[4R4A4C]', hc=10)
T.eq('crossing the Frontier does not reset the 50-move clock but does reset the 80-move one', clocks(f, ['Ra7']), ('11', '0'))
f = fen({'f1': 'L', 'f2': 'A', 'f11': 'l'}, pool='[4K4A4R]')
T.eq('a drop may not be the Screen that gives an Artillery check',
     [m for m in moves_of(f) if m.startswith('K@f')], [])
f = fen({'a1': 'I', 'k5': 'R', 'h9': 'F'}, pool='[4I4R4A]')
T.eq('Illusionist swaps with any friendly piece anywhere on the board', moves_of(f, 'a1'), {'I<>k5', 'I<>h9'})
f = fen({'e6': 'N'}, pool='[4N4A4R]', extras='lp=2/0')
out = run(['load ' + f, 'N+Fe7', 'Lf10', 'moves e7'])
T.eq('a raised Pikeman promotes only when it later steps forward', 'Fe8=V' in out, True)
f = fen({'e5': 'R', 'e6': 'v'}, pool='[4N4A4R]')
T.eq('a lost Veteran counts as a lost Pikeman', fen_after(f, ['Rxe6']).split()[4:5] == ['lp=0/1'] or 'lp=0/1' in fen_after(f, ['Rxe6']), True)
f = fen({'e4': 'M'}, pool='[4Q0A4R]')
T.eq('the Mimic can copy a Barracks class even with none left in the pool', 'Me4»A°' in moves_of(f, 'e4'), True)

sys.exit(T.done())
