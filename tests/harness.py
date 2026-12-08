"""Test helpers: build SS-FEN positions and ask the terminal engine for its legal moves."""
import os, re, subprocess, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BIN = os.environ.get('SS_BIN', os.path.join(ROOT, 'build', 'sovereign'))
ANSI = re.compile(r'\x1b\[[0-9;]*m')

def sq(name):
    f = ord(name[0].lower()) - 97
    r = int(name[1:]) - 1
    return r * 11 + f

def fen(pieces, turn='w', pool='[4C4A4R]', seals=(5, 5), extras='-', hc=0):
    """pieces: dict square -> letter (upper = White, lower = Black).  Kings default to F1 / F11."""
    pieces = dict(pieces)
    if not any(v == 'L' for v in pieces.values()):
        pieces.setdefault('f1', 'L')
    if not any(v == 'l' for v in pieces.values()):
        pieces.setdefault('f11', 'l')
    rows = []
    for r in range(10, -1, -1):
        s, empty = '', 0
        for f in range(11):
            name = chr(97 + f) + str(r + 1)
            if name in pieces:
                if empty:
                    s += str(empty); empty = 0
                s += pieces[name]
            else:
                empty += 1
        if empty:
            s += str(empty)
        rows.append(s)
    return '/'.join(rows) + ' %s %d %d %s %s %d 1' % (pool, seals[0], seals[1], turn, extras, hc)

def run(lines):
    p = subprocess.run([BIN], input='\n'.join(lines) + '\nquit\n', capture_output=True, text=True, timeout=60)
    return ANSI.sub('', p.stdout)

def moves_of(fenstr, sqname=None, pre=()):
    """Legal moves (SSN, check marks removed) in the position, optionally only those of one square."""
    cmd = 'moves' + (' ' + sqname if sqname else '')
    out = run(['load ' + fenstr] + list(pre) + [cmd])
    lines = out.split('\n')
    res = []
    grab = False
    for ln in lines:
        ln = re.sub(r'^(White|Black|game over)> ', '', ln)
        if ln.startswith('  ') and ('moves)' in ln):
            grab = False
        if grab or (cmd in out and False):
            pass
    m = re.search(r'(?:White|Black)> ((?:  .*\n)+?)\s*\((\d+) moves\)', out)
    if not m:
        return None
    txt = m.group(1)
    res = [t for t in re.split(r'\s+', txt.strip()) if t]
    return set(x.rstrip('+#') for x in res)

def play(fenstr, seq):
    """Load a position, play the SSN moves in seq; return the full terminal output."""
    return run(['load ' + fenstr] + list(seq) + ['fen'])

def fen_after(fenstr, seq):
    out = play(fenstr, seq)
    last = [l for l in out.split('\n') if re.search(r'(White|Black)> .* [0-9]+ [0-9]+$', l)]
    return re.sub(r'^(White|Black)> ', '', last[-1]) if last else None

class T:
    ok = 0
    bad = 0
    @staticmethod
    def eq(name, got, want):
        if got == want:
            T.ok += 1
        else:
            T.bad += 1
            print('FAIL', name)
            if isinstance(got, set) and isinstance(want, set):
                print('   extra  :', sorted(got - want))
                print('   missing:', sorted(want - got))
            else:
                print('   got ', got); print('   want', want)
    @staticmethod
    def done():
        print('%d passed, %d failed' % (T.ok, T.bad))
        return 1 if T.bad else 0
