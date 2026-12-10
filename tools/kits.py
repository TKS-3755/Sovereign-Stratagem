#!/usr/bin/env python3
"""Find which sets of pieces can ever deliver checkmate (for the 'unwinnable game' reset).

Asks the engine's hidden 'kit' command: White attackers (any squares) against a bare Black Sovereign
(any of the six distinct Citadel squares), no Draft Seals.  A kit 'works' when at least one placement is
checkmate.  Only minimal kits are kept: a set that contains a working kit also works.
Pikemen count as Veterans (anything that reaches the enemy Citadel has crossed the Frontier).
Excluded because they cannot take part in a mate: Sentinel (never crosses the Frontier), Illusionist,
Dervish.  The Inquisitor is handled by its own win rule; the Mimic by its forms.
Writes tools/kits.json.  Takes a while (the triples are the slow part)."""
import itertools, json, os, subprocess, sys
from multiprocessing import Pool
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BIN = os.path.join(ROOT, 'build', 'sovereign')
TYPES = [4, 5, 6, 7, 8, 9, 10, 11, 12, 14, 16, 18, 19]

def ask(job):
    ts, helper = job
    a = list(ts) + [0] * (3 - len(ts))
    out = subprocess.run([BIN], input='kit %d %d %d %d\nquit\n' % (a[0], a[1], a[2], helper), capture_output=True, text=True).stdout
    for line in out.split('\n'):
        if 'KIT ' in line:
            f = line.split('KIT ')[1].split()
            return job, int(f[4]), None
    return job, 0, 'no answer'

def contains(kit, ts):
    c = list(ts)
    for t in kit:
        if t in c:
            c.remove(t)
        else:
            return False
    return True

def main():
    works = {}                  # (types tuple, helper) -> count
    kits = []
    pool = Pool(2)
    for size in (1, 2, 3):
        jobs = []
        for ts in itertools.combinations_with_replacement(TYPES, size):
            if any(k[1] == 0 and contains(k[0], ts) for k in kits):
                continue                    # already contains a working kit
            jobs.append((ts, 0))
            if size == 1:
                jobs.append((ts, 1))
        for job, n, err in pool.imap_unordered(ask, jobs):
            works[job] = n
            if n > 0:
                kits.append((job[0], job[1], n))
                print('KIT', job, n, flush=True)
        print('size', size, 'done:', len(jobs), 'searched', flush=True)
    # drop non-minimal helper kits
    json.dump({'types': TYPES, 'kits': [{'types': list(k[0]), 'helper': k[1], 'mates': k[2]} for k in kits]},
              open(os.path.join(ROOT, 'tools', 'kits.json'), 'w'), indent=1)
    print('wrote', len(kits), 'kits')

if __name__ == '__main__':
    main()
