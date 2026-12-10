import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from harness import *

def S(letter, dests):
    return set(letter + d for d in dests)
def mv(f, sqn):
    return moves_of(f, sqn)
def sub(s, ch):
    return set(x for x in s if ch in x)
def nosub(s, ch):
    return set(x for x in s if ch not in x)

# ---- Cavalry
f = fen({'f5': 'C'})
T.eq('cavalry', mv(f, 'f5'), S('C', ['d6','h6','d4','h4','e7','g7','e3','g3']))
f = fen({'f5': 'C', 'g7': 'F', 'e7': 'f', 'd6': 'c'})
T.eq('cavalry capture/own', mv(f, 'f5'), S('C', ['xd6','h6','d4','h4','xe7','e3','g3']))

# ---- Chariot
f = fen({'c6': 'R', 'c9': 'f', 'e6': 'F'})
T.eq('chariot', mv(f, 'c6'), S('R', ['c7','c8','xc9','c5','c4','c3','c2','c1','b6','a6','d6']))

# ---- Artillery
rk = ['a3','b3','d3','e3','f3','g3','h3','i3','j3','k3','c4','c2','c1']
f = fen({'c3': 'A', 'c8': 'f'})
T.eq('artillery no screen', mv(f, 'c3'), S('A', rk + ['c5','c6','c7']))
f = fen({'c3': 'A', 'c5': 'P', 'c8': 'f'})
T.eq('artillery screen', mv(f, 'c3'), S('A', rk + ['xc8']))
f = fen({'c3': 'A', 'c5': 'P', 'c7': 'f', 'c8': 'f'})
T.eq('artillery first target only', mv(f, 'c3'), S('A', rk + ['xc7']))

# ---- Assassin
f = fen({'f5': 'K'}, pool='[4K4A4R]')
T.eq('assassin', mv(f, 'f5'), S('K', ['f6','f4','e5','g5','d7','h7','d3','h3']))
f = fen({}, pool='[4K4A4R]')
T.eq('assassin drop on the Frontier', set(x for x in moves_of(f) if x.startswith('K@')) >= set('K@%s6' % c for c in 'abcdefghijk'), True)
f = fen({}, pool='[4A4R4C]')
T.eq('only assassins drop on the Frontier', any(x.endswith('6') and '@' in x for x in moves_of(f)), False)

# ---- Zealot
f = fen({'f5': 'Z', 'g6': 'p'}, pool='[4Z4A4R]')
z = mv(f, 'f5')
T.eq('zealot plain', nosub(z, '>>'), S('Z', ['xg6','e6','e4','g4']))
T.eq('zealot bonus', sub(z, '>>'), set('Zxg6>>' + s for s in ['f5','g5','h5','f6','h6','f7','g7','h7']))
f = fen({'f5': 'Z', 'g6': 'p', 'h7': 'q'}, pool='[4Z4Q4R]')
T.eq('zealot bonus silenced by an Inquisitor', sub(mv(f, 'f5'), '>>'), set())
f = fen({'f5': 'Z', 'g6': 'p', 'h6': 'f'}, pool='[4Z4A4R]')
T.eq('zealot bonus may capture (chain kill)', 'Zxg6>>xh6' in mv(f, 'f5'), True)
T.eq('zealot may stop after the first capture', 'Zxg6' in mv(f, 'f5'), True)

# ---- Ranger
f = fen({'c3': 'S', 'c8': 'f', 'h3': 'f', 'c5': 'P'}, pool='[4S4A4R]')
T.eq('ranger volley blocked / ok', sub(mv(f, 'c3'), '!'), {'S!xh3'})
f = fen({'c3': 'S', 'c7': 'f'}, pool='[4S4A4R]')
T.eq('ranger wrong range', sub(mv(f, 'c3'), '!'), set())

# ---- Hoplite shield
f = fen({'e6': 'h', 'e4': 'R'}, pool='[4H4R4A]')
T.eq('Hoplite safe from the front', 'Rxe6' in mv(f, 'e4'), False)
f = fen({'e6': 'h', 'a6': 'R'}, pool='[4H4R4A]')
T.eq('Hoplite taken from the side', 'Rxe6' in mv(f, 'a6'), True)
f = fen({'e6': 'h', 'e9': 'R'}, pool='[4H4R4A]')
T.eq('Hoplite taken from behind', 'Rxe6' in mv(f, 'e9'), True)
f = fen({'e5': 'H'}, pool='[4H4R4A]')
T.eq('Hoplite moves', mv(f, 'e5'), S('H', ['e6','d5','f5']))

f = fen({'e6': 'h', 'd4': 'C'}, pool='[4H4C4A]')
T.eq('Hoplite taken by a leaper arriving from ahead', 'Cxe6' in mv(f, 'd4'), True)
f = fen({'e6': 'h', 'd5': 'F'}, pool='[4H4C4A]')
T.eq('Hoplite safe from a Pikeman on its front diagonal', 'Fxe6=V' in mv(f, 'd5'), False)
f = fen({'e6': 'h', 'e5': 'F'}, pool='[4H4C4A]')
T.eq('Pikeman cannot push into the front-attacked Hoplite anyway', 'Fxe6' in mv(f, 'e5'), False)

f = fen({'e6': 'h', 'a2': 'B'}, pool='[4H4B4A]')
T.eq('Hoplite safe from a Mystic on its front diagonal line', 'Bxe6' in mv(f, 'a2'), False)
f = fen({'e6': 'h', 'h3': 'B'}, pool='[4H4B4A]')
f = fen({'e6': 'h', 'h9': 'B', 'e11': 'l'}, pool='[4H4B4A]')
T.eq('Hoplite taken by a Mystic from behind-diagonal', 'Bxe6' in mv(f, 'h9'), True)

# ---- Mystic
f = fen({'f6': 'B', 'h8': 'f', 'd8': 'F'}, pool='[4B4A4R]')
T.eq('mystic', mv(f, 'f6'), S('B', ['e7','g7','xh8','e5','d4','c3','b2','a1','g5','h4','i3','j2','k1']))

# ---- Falconer: jumps, cannot capture
f = fen({'f6': 'T', 'f7': 'F', 'g7': 'f'}, pool='[4T4A4R]')
t = mv(f, 'f6')
T.eq('falconer cannot capture', sub(t, 'x'), set())
T.eq('falconer jumps pieces', 'Tf8' in t and 'Tf9' in t, True)

# ---- Falconer gives check
f = fen({'f8': 'T', 'f1': 'L', 'g1': 'P'}, turn='b', pool='[4T4A4R]')
f = fen({'c9': 'T', 'f11': 'l'}, turn='b', pool='[4T4A4R]')
f = fen({'f8': 'T'}, turn='b', pool='[4T4A4R]')

# ---- Golem
f = fen({'e5': 'G', 'e6': 'f'}, pool='[4G4A4R]')
g = mv(f, 'e5')
T.eq('golem push', g, {'Ge4','Gd5','Gf5','Ge6/Fe6-e7'})
f = fen({'e5': 'G', 'e6': 'f', 'e7': 'f'}, pool='[4G4A4R]')
T.eq('golem crush when blocked', mv(f, 'e5'), {'Ge4','Gd5','Gf5','GxFe6'})
f = fen({'e11': 'G', 'e10': 'f'}, pool='[4G4A4R]', turn='w')
f = fen({'e10': 'G', 'e11': 'f'}, pool='[4G4A4R]')
T.eq('golem crush at the edge', 'GxFe11' in mv(f, 'e10'), True)

# ---- Dervish
f = fen({'f5': 'W', 'f7': 'f', 'e6': 'F'}, pool='[4W4A4R]')
w = mv(f, 'f5')
T.eq('dervish cannot capture', any('Wxf7' in x for x in w), False)
f = fen({'f5': 'W', 'e8': 'f', 'g8': 'f', 'f8': 'f', 'h8': 'f', 'f9': 'f'}, pool='[4W4A4R]')
T.eq('dervish cleave notation', [x for x in mv(f, 'f5') if x.startswith('Wf7')][0].startswith('Wf7*x'), True)

def fen_of(f, seq):
    return fen_after(f, seq)

# ---- Dervish cleave
f = fen({'f5': 'W', 'e8': 'f', 'g8': 'f', 'f8': 'c', 'f7': 'f'}, pool='[4W4A4R]')
f = fen({'f5': 'W', 'e8': 'f', 'g8': 'f', 'e7': 'c', 'f9': 'f', 'g7': 'f', 'e6': 'F'}, pool='[4W4A4R]')
out = fen_after(f, ['Wf7'])
want = fen({'f7': 'W', 'e7': 'c', 'f9': 'f', 'e6': 'F'}, turn='b', pool='[4W4A4R]', extras='lp=0/3', hc=1).split(' ')[0]
T.eq('dervish cleave removes adjacent Pikemen only', out.split(' ')[0] if out else out, want)
T.eq('dervish cleave counts lost Pikemen', out.split(' ')[5] if out else out, 'lp=0/3')

# ---- Dragoon (checkers-style impale)
f = fen({'c3': 'D'}, pool='[4D4A4R]')
T.eq('dragoon slides 3', mv(f, 'c3'), S('D', ['c4','c5','c6','c2','c1','b3','a3','d3','e3','f3']))
f = fen({'c3': 'D', 'c4': 'f'}, pool='[4D4A4R]')
T.eq('dragoon impale adjacent foe lands right behind', sub(mv(f, 'c3'), 'x'), {'Dxc4c5'})
f = fen({'c3': 'D', 'c5': 'f'}, pool='[4D4A4R]')
T.eq('dragoon impale foe at distance 2 lands on 3rd', sub(mv(f, 'c3'), 'x'), {'Dxc5c6'})
f = fen({'c3': 'D', 'c6': 'f'}, pool='[4D4A4R]')
T.eq('dragoon cannot reach a foe at distance 3', sub(mv(f, 'c3'), 'x'), set())
f = fen({'c3': 'D', 'c4': 'f', 'c5': 'f'}, pool='[4D4A4R]')
T.eq('dragoon impales two', sub(mv(f, 'c3'), 'x'), {'Dxc4xc5c6'})
f = fen({'c3': 'D', 'c4': 'f', 'c5': 'f', 'c6': 'f'}, pool='[4D4A4R]')
T.eq('dragoon: square behind the 2nd occupied, no capture', sub(mv(f, 'c3'), 'x'), set())
f = fen({'c3': 'D', 'c4': 'f', 'c5': 'F'}, pool='[4D4A4R]')
T.eq('dragoon blocked by own piece behind a foe', sub(mv(f, 'c3'), 'x'), set())
f = fen({'c3': 'D', 'c4': 'f', 'c5': 'c4'[0:0] or 'f', 'h8': 'f'}, pool='[4D4A4R]')
r = fen_after(f, ['Dxc4xc5c6'])
T.eq('dragoon impale applied', r.split(' ')[0], fen({'c6': 'D', 'h8': 'f'}, turn='b', pool='[4D4A4R]').split(' ')[0])
f = fen({'c3': 'D', 'c4': 'f', 'h8': 'f'}, pool='[4D4A4R]')
r = fen_after(f, ['Dxc4c5'])
T.eq('single impale applied', r.split(' ')[0], fen({'c5': 'D', 'h8': 'f'}, turn='b', pool='[4D4A4R]').split(' ')[0])

# ---- Necromancer
f = fen({'e4': 'N'}, pool='[4N4A4R]', extras='lp=2/0')
n = mv(f, 'e4')
T.eq('necromancer raise squares', sub(n, '+F'), set('N+F' + c for c in ['d5','e5','f5','d4','f4','d3','e3','f3']))
T.eq('necromancer moves', nosub(n, '+'), S('N', ['d5','c6','b7','f5','g6','h7','d3','c2','b1','f3','g2','h1']))
f = fen({'e4': 'N'}, pool='[4N4A4R]')
T.eq('no raise without losses', sub(mv(f, 'e4'), '+'), set())
f = fen({'e4': 'N', 'a3': 'F', 'b3': 'F', 'c3': 'F', 'd3': 'F', 'a2': 'F', 'b2': 'F'}, pool='[4N4A4R]', extras='lp=2/0')
T.eq('no raise with six Pikemen', sub(mv(f, 'e4'), '+'), set())

# ---- Pikeman promotion, sentinel and sovereign limits
f = fen({'e5': 'F'})
T.eq('pikeman promotes on row 6', mv(f, 'e5'), {'Fe6=V'})
f = fen({'e6': 'V'})
T.eq('veteran moves', mv(f, 'e6'), {'Ve7','Vd6','Vf6'})
f = fen({'e4': 'F', 'd5': 'f', 'f5': 'f', 'e5': 'f'})
T.eq('pikeman captures diagonally only', mv(f, 'e4'), {'Fxd5','Fxf5'})
f = fen({'e5': 'P'})
p = mv(f, 'e5')
T.eq('sentinel never reaches row 6', any(x[2:].rstrip('+')[-1:] == '6' or x.endswith('7') for x in p), False)
f = fen({'f3': 'L', 'f1': 'P'})
T.eq('sovereign stays in the Citadel', mv(f, 'f3'), {'Lf2', 'Le2', 'Lg2', 'Le3', 'Lg3'} - set() | set())


# ---- Illusionist
f = fen({'e4': 'I', 'a3': 'F', 'h9': 'C', 'g2': 'P', 'd2': 'R'}, pool='[4I4C4R]')
i = mv(f, 'e4')
T.eq('illusionist targets (Chariot included, Sentinel not)', set(x for x in i if x.startswith('I<>')), {'I<>a3', 'I<>h9', 'I<>d2'})
f = fen({'e4': 'I', 'e10': 'C'}, pool='[4I4C4R]')
f = fen({'e10': 'I', 'c3': 'C'}, pool='[4I4C4R]')
T.eq('illusionist inside the enemy Citadel cannot swap', sub(mv(f, 'e10'), '<>'), set())
f = fen({'e4': 'I', 'c3': 'C', 'g5': 'q'}, pool='[4I4C4Q]')
f = fen({'e4': 'I', 'f2': 'L'}, pool='[4I4C4R]')
f = fen({'f2': 'I', 'f3': 'L'}, pool='[4I4C4R]')
f = fen({'e2': 'I', 'f2': 'L'}, pool='[4I4C4R]')
T.eq('illusionist swaps the Sovereign only inside the Citadel', sub(mv(f, 'e2'), '<>'), {'I<>f2'})
f = fen({'e4': 'I', 'f1': 'L'}, pool='[4I4C4R]')
T.eq('illusionist outside the Citadel cannot swap the Sovereign', sub(mv(f, 'e4'), '<>'), set())
# Mystic follow-up
f = fen({'e4': 'I', 'h7': 'B'}, pool='[4I4B4R]')
m = sub(mv(f, 'e4'), '<>')
T.eq('illusionist then Mystic moves again', set(x for x in m if '>>' in x) >= {'I<>h7>>d3', 'I<>h7>>f5'}, True)
T.eq('illusionist then Mystic: swapped piece blocks', 'I<>h7>>i8' in m, False)

# ---- Inquisitor
f = fen({'e5': 'F', 'e6': 'q'}, pool='[4Q4A4R]')
T.eq('pieces beside an Inquisitor are held for a turn', mv(f, 'e5') , set())
f = fen({'e5': 'R', 'g6': 'q'}, pool='[4Q4A4R]')
out = play(f, ['Rf5'])
T.eq('moving next to an Inquisitor holds your piece', 'f5' in out, True)
f = fen({'e5': 'R', 'e6': 'q'}, pool='[4Q4R4A]', extras='z=e5:0')
r = mv(f, 'e5')
T.eq('rook beside Inquisitor can act (no hold)', len(r) > 0, True)
f = fen({'f5': 'S', 'f10': 'f'}, pool='[4S4Q4R]')
T.eq('ranger volley works', 'S!xf10' in mv(f, 'f5'), True)
f = fen({'f5': 'S', 'f10': 'f', 'g5': 'q'}, pool='[4S4Q4R]', extras='-')
T.eq('ranger silenced beside an Inquisitor', 'S!xf10' in mv(f, 'f5'), False)
f = fen({'e3': 'F'}, pool='[4Q4A4R]')
T.eq('no drop beside an Inquisitor', set(x for x in moves_of(fen({'f2': 'q', 'f5': 'F'}, pool='[4Q4A4R]')) if '@' in x and x.endswith(('e1','g1','e2','g2','e3','g3','f3'))), set())

# ---- Drops
f = fen({}, pool='[4C4A4R]')
d = set(x for x in moves_of(f) if '@' in x)
f = fen({'f2': 'L', 'e2': 'P'}, pool='[4C4A4R]')
T.eq('drop adjacent to Sovereign or in the Citadel', set(x[2:] for x in moves_of(f) if x.startswith('C@')), {'e1','f1','g1','e3','f3','g3','g2'})
f = fen({'f3': 'L'}, pool='[4C4A4R]')
T.eq('drop next to Sovereign outside the Citadel', 'C@f4' in moves_of(f), True)
f = fen({'f1': 'L', 'f8': 'l'}, pool='[4R4A4C]')
T.eq('a drop may not give check', 'R@e1' in moves_of(f), True)
f = fen({'f1': 'L', 'a1': 'l', 'k5': 'R'}, pool='[4R4A4C]')
f = fen({'f1': 'L', 'f11': 'l'}, pool='[4R4A4C]')
T.eq('drop of a rook onto the open file is check: illegal', 'R@f2' in moves_of(f), False)
f = fen({'f1': 'L', 'f11': 'l'}, pool='[4R4A4C]', seals=(0, 5))
T.eq('no seals no drops', any('@' in x for x in moves_of(f)), False)

# ---- Zealot chain kills
f = fen({'f5': 'Z', 'g6': 'p', 'h7': 'p', 'i8': 'p'}, pool='[4Z4A4R]')
z = mv(f, 'f5')
T.eq('zealot chains three captures', 'Zxg6>>xh7>>xi8' in z, True)
out = fen_after(f, ['Zxg6>>xh7>>xi8'])
T.eq('zealot chain applied', out.split(' ')[0], fen({'i8': 'Z'}, turn='b', pool='[4Z4A4R]', extras='lp=0/3', hc=0).split(' ')[0])
f = fen({'f5': 'Z', 'g6': 'p', 'h7': 'p', 'i8': 'p', 'g8': 'q'}, pool='[4Z4Q4R]')
T.eq('zealot chain stops beside an Inquisitor', sub(mv(f, 'f5'), '>>xi8'), set())
f = fen({'f5': 'Z', 'g6': 'p', 'h6': 'F'}, pool='[4Z4A4R]')
T.eq('zealot cannot capture its own', 'Zxg6>>xh6' in mv(f, 'f5'), False)
f = fen({'f5': 'Z', 'g6': 'p', 'h7': 'h'}, pool='[4Z4H4A]')

# ---- Illusionist may swap with Chariots now
f = fen({'e4': 'I', 'a3': 'R'}, pool='[4I4R4A]')
T.eq('illusionist swaps with a Chariot', 'I<>a3' in mv(f, 'e4'), True)
f = fen({'e4': 'I', 'a3': 'P'}, pool='[4I4R4A]')
T.eq('illusionist still cannot swap a Sentinel', 'I<>a3' in mv(f, 'e4'), False)

# ---- Golem and the Sovereign
f = fen({'e5': 'G', 'e6': 'f'}, pool='[4G4A4R]')
T.eq('golem push still works', 'Ge6/Fe6-e7' in mv(f, 'e5'), True)
f = fen({'e10': 'G', 'e11': 'l'}, pool='[4G4A4R]', turn='b')
f = fen({'e10': 'G', 'e11': 'l', 'f1': 'L'}, pool='[4G4A4R]')
T.eq('golem never takes the Sovereign', any('e11' in x for x in mv(f, 'e10')), False)
f = fen({'e10': 'G', 'e11': 'l', 'f1': 'L'}, pool='[4G4A4R]', turn='b')
out = run(['load ' + fen({'e10': 'G', 'e11': 'l', 'f1': 'L'}, pool='[4G4A4R]', turn='b'), 'show'])
T.eq('golem check is announced', 'CHECK' in out, True)
f = fen({'e8': 'G', 'e7': 'p'}, pool='[4G4A4R]')
T.eq('golem crushes a Sentinel that would be pushed over the Frontier', 'GxPe7' in mv(f, 'e8'), True)

# ---- Falconer: threat, never a forcing check
f = fen({'f8': 'T', 'a9': 'f'}, turn='b', pool='[4T4A4R]')
tb = moves_of(f)
T.eq('Black may ignore a Falconer-only check (and move something else)', 'Fa8' in tb, True)
T.eq('Falconer covers the square in front of the Sovereign', 'Lf10' in tb, False)
T.eq('Sovereign still has the squares the Falconer does not cover', {'Le10', 'Lg10', 'Le11', 'Lg11'} <= tb, True)
out = run(['load ' + f, 'show'])
T.eq('a Falconer-only threat is not announced as CHECK', 'CHECK' in out, False)
f = fen({'f8': 'T', 'a9': 'f', 'f6': 'R'}, turn='b', pool='[4T4R4A]')

sys.exit(T.done())
