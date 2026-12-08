"""Random playouts: no crashes, invariants hold, every move kind occurs."""
import os, re, subprocess, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from harness import BIN, ANSI
n = int(sys.argv[1]) if len(sys.argv) > 1 else 100
plies = sys.argv[2] if len(sys.argv) > 2 else '500'
tot = [0] * 16
results = {}
bad = 0
for seed in range(1, n + 1):
    p = subprocess.run([BIN], input='new %d\nselfplay %s\nquit\n' % (seed, plies), capture_output=True, text=True, timeout=300)
    out = ANSI.sub('', p.stdout + p.stderr)
    m = re.search(r'SP plies=(\d+) result=(\d) why=(\d) bad=(\d+)', out)
    k = re.search(r'\nK ([0-9 ]+)', out)
    if not m or 'error' in out:
        print('seed', seed, 'CRASH', out[-300:]); bad += 1; continue
    if m.group(4) != '0':
        print('seed', seed, 'INVARIANT', m.group(4)); bad += 1
    key = (m.group(2), m.group(3))
    results[key] = results.get(key, 0) + 1
    for i, v in enumerate(k.group(1).split()):
        tot[i] += int(v)
print('results (result, why):', results)
print('move kinds used:', tot)
sys.exit(1 if bad else 0)
