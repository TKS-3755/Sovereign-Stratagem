import sys, os, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from harness import *

def tail(out, n=6):
    return out.strip().split('\n')[-n:]

# ---- checkmate: two rooks, no seals to block
f = fen({'a2': 'r', 'h1': 'r'}, seals=(0, 5))
out = play(f, [])
T.eq('mate is reported', 'BLACK WINS' in out and 'Sovereign taken' in out, True)
# ---- the same with a seal: dropping a blocker on g1 saves White
f = fen({'a2': 'r', 'h1': 'r'}, seals=(1, 5), pool='[4C4A4S]')
T.eq('a drop can block a check', 'C@g1' in moves_of(f) or 'C@g1' in moves_of(f), True)
# ---- immobilization
f = fen({'a2': 'r', 'e5': 'r', 'g5': 'r'}, seals=(0, 5))
out = play(f, [])
T.eq('immobilized side loses', 'BLACK WINS' in out and 'Immobilized' in out, True)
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
# Dragoon impale
f = fen({'c3': 'D', 'c4': 'f', 'c5': 'f', 'h8': 'f'}, pool='[4D4A4R]')
r = fen_after(f, ['Dxc4xc5c6'])
T.eq('dragoon impale applied', r.split(' ')[0], fen({'c6': 'D', 'h8': 'f'}, turn='b', pool='[4D4A4R]', extras='lp=0/2', hc=0).split(' ')[0])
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
sys.exit(T.done())
