#!/usr/bin/env python3
"""Join the parts in ss/ into the two programs: sovereign.zmy (terminal) and sovereign_web.zmy (browser engine)."""
import glob, os, sys
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
parts = sorted(glob.glob(os.path.join(root, 'ss', '[0-9][0-9]_*.zmy')))
def join(mode):
    out = []
    for p in parts:
        name = os.path.basename(p)
        if name.startswith('10_'):
            out.append(open(os.path.join(root, 'ss', mode)).read())
        out.append(open(p).read())
    return '\n'.join(out)
open(os.path.join(root, 'sovereign.zmy'), 'w').write(join('mode_term.zmy'))
open(os.path.join(root, 'sovereign_web.zmy'), 'w').write(join('mode_web.zmy'))
print('built sovereign.zmy and sovereign_web.zmy from', len(parts), 'parts')
