import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from scene import *
d = sys.argv[1]
src = Src(d, os.path.join(HERE, "direction_" + d))
if len(sys.argv) > 2:
    grid(src).convert("RGB").save(os.path.join(HERE, "dbg_%s.png" % d))
else:
    pass
