import sys, glob
from PIL import Image
out, cols = sys.argv[1], int(sys.argv[2]); n = [f for p in sys.argv[3:] for f in sorted(glob.glob(p))]
c = Image.new('RGB', (400 * cols, 844 * -(-len(n) // cols)))
for i, f in enumerate(n):
    im = Image.open(f).convert('RGB'); c.paste(im.resize((400, 400 * im.height // im.width)), (400 * (i % cols), 844 * (i // cols)))
c.save(out)
