#!/usr/bin/env python3
"""Compile the browser engine to WebAssembly and fold it into one self-contained page: web/sovereigns-stratagem.html"""
import base64, os, subprocess, sys
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
zoomy_dir = os.environ.get('ZOOMY_DIR', '/home/claude/zoomy')
sys.path.insert(0, zoomy_dir)
subprocess.check_call([sys.executable, os.path.join(root, 'tools', 'build.py')])
os.makedirs(os.path.join(root, 'build'), exist_ok=True)
wasm = os.path.join(root, 'build', 'sovereign_web.wasm')
subprocess.check_call([sys.executable, os.path.join(zoomy_dir, 'zoomy.py'), os.path.join(root, 'sovereign_web.zmy'), '--wasm', '-o', wasm])
from zoomy_wasm import WORKER_JS
page = open(os.path.join(root, 'web', 'template.html')).read()
page = page.replace('__WORKER__', WORKER_JS.replace('\\', '\\\\').replace('`', '\\`').replace('${', '\\${'))
page = page.replace('__WASM__', base64.b64encode(open(wasm, 'rb').read()).decode())
out = os.path.join(root, 'web', 'sovereigns-stratagem.html')
open(out, 'w').write(page)
print('wrote', out, len(page), 'bytes')
