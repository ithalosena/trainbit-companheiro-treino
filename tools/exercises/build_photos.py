"""Exercise photos in pixel style (item 17).

    python tools/exercises/build_photos.py [--variant A|B|C]

For each exercise in tools/exercises/mapping.json, takes the start and end photos of the free-exercise-db
(github.com/yuhonas/free-exercise-db; the Unlicense covers its data, not these photos, whose rights are unclear:
see CREDITS.md), downloads them once into tools/exercises/.cache, and makes a 2-frame pixel animation:

1. crop on the subject: the background is the same in both photos, so the region that changes between them is
   the person moving; the crop is that region with a margin, 4:3, the same box in both frames;
2. grayscale and contrast normalised (autocontrast cutting the extremes, then a light sharpening);
3. optionally a soft vignette: the edges of the crop lightened, so the person in the middle stands out;
4. reduced to FRAME_W x FRAME_H and quantised to the variant's tones with ordered (Bayer) dithering;
5. quality gate: frames with too little contrast, or with too little detail where the person moves (a blur at
   this size), are left out (the app shows its sprite and the "Ver execução no YouTube" link instead).

Variants (the contact sheet shows the three; --variant picks the one written to the app):
- A: 8 tones, Bayer 4x4 (default);
- B: 12 tones, Bayer 4x4, soft vignette;
- C: 16 tones, Bayer 8x8.

Outputs:
- app/src/main/assets/exercise_frames/<id>.png: the two frames side by side, tone i stored as gray
  i * 255 / (levels - 1); app/src/main/assets/exercise_frames/frames.json: {"levels": n, "width", "height"};
- build/previews/exercise_photos_sheet.png: every exercise in the three variants, start and end, for review;
- build/previews/exercise_photos_report.txt: the quality figures and what the gate left out;
- build/previews/exercise_gifs/<id>.gif: the chosen variant as a GIF, only as a preview.

Requires Pillow (pip install pillow) and internet access the first time.
"""
import argparse
import json
import os
import urllib.request

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont, ImageOps

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
HERE = os.path.dirname(os.path.abspath(__file__))
CACHE = os.path.join(HERE, '.cache')
DB_URL = 'https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/dist/exercises.json'
IMG_URL = 'https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises/'
OUT = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'exercise_frames')
PREVIEWS = os.path.join(ROOT, 'build', 'previews')
SHEET = os.path.join(PREVIEWS, 'exercise_photos_sheet.png')
REPORT = os.path.join(PREVIEWS, 'exercise_photos_report.txt')
GIFS = os.path.join(PREVIEWS, 'exercise_gifs')

FRAME_W, FRAME_H = 160, 120
FRAME_MS = 800
# Preview colours: the BEGE light ramp, from ink to highlight.
INK, HIGHLIGHT = (0x3E, 0x3D, 0x36), (0xEA, 0xE4, 0xD4)

VARIANTS = {
    'A': {'levels': 8, 'bayer': 4, 'fade': 0.0, 'label': 'A: 8 tons, 4x4'},
    'B': {'levels': 12, 'bayer': 4, 'fade': 0.35, 'label': 'B: 12 tons, 4x4, vinheta'},
    'C': {'levels': 16, 'bayer': 8, 'fade': 0.0, 'label': 'C: 16 tons, 8x8'},
}

# Quality gate on the final level grids (0..1 scale).
MIN_SPREAD = 0.18      # standard deviation of the tones: below it the frame is a grey blur
MIN_DETAIL = 0.09     # mean edge strength where the person moves: below it the body is a blur at this size
MOTION_MIN, MOTION_MAX = 0.004, 0.85  # share of the photo that changes; outside it the crop falls back to the centre


def fetch(url, path):
    if not os.path.exists(path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        req = urllib.request.Request(url, headers={'User-Agent': 'hybrid-coach-tools'})
        with urllib.request.urlopen(req, timeout=60) as r, open(path, 'wb') as f:
            f.write(r.read())
    return path


def bayer(n):
    """n x n Bayer matrix (n a power of 2), thresholds in [0, 1)."""
    m = [[0]]
    while len(m) < n:
        k = len(m)
        m = [[4 * m[y % k][x % k] + (0, 2, 3, 1)[(y // k) * 2 + (x // k)] for x in range(2 * k)] for y in range(2 * k)]
    return [[(v + 0.5) / (n * n) for v in row] for row in m]


def motion_mask(a, b):
    """Where the two photos differ (the person moving), as an L mask the size of the photos, and its share."""
    small = (a.width // 4, a.height // 4)
    da = a.resize(small, Image.BOX).filter(ImageFilter.GaussianBlur(2))
    db = b.resize(small, Image.BOX).filter(ImageFilter.GaussianBlur(2))
    diff = ImageChops.difference(da, db).point(lambda v: 255 if v > 28 else 0)
    diff = diff.filter(ImageFilter.MinFilter(3)).filter(ImageFilter.MaxFilter(9))  # drop specks, join the body
    share = sum(1 for v in diff.tobytes() if v) / (small[0] * small[1])
    return diff.resize(a.size, Image.NEAREST), share


def crop_box(mask, share, size):
    """The moving region with a margin, widened to 4:3 and kept inside the photo; the centre when unusable."""
    w, h = size
    box = mask.getbbox() if MOTION_MIN <= share <= MOTION_MAX else None
    if box is None:
        cw, ch = w, round(w * 3 / 4)
        if ch > h:
            ch, cw = h, round(h * 4 / 3)
        return ((w - cw) // 2, (h - ch) // 2, (w + cw) // 2, (h + ch) // 2), False
    x0, y0, x1, y1 = box
    mx, my = (x1 - x0) * 0.25 + 20, (y1 - y0) * 0.25 + 20
    x0, y0, x1, y1 = x0 - mx, y0 - my, x1 + mx, y1 + my
    bw, bh = x1 - x0, y1 - y0
    # At least 45% of the photo's width (a tight crop of a small move loses the body), 4:3, inside the photo.
    bw = max(bw, bh * 4 / 3, w * 0.45)
    bh = bw * 3 / 4
    if bh > h:
        bh, bw = h, h * 4 / 3
    if bw > w:
        bw, bh = w, w * 3 / 4
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    left = min(max(0, cx - bw / 2), w - bw)
    top = min(max(0, cy - bh / 2), h - bh)
    return (round(left), round(top), round(left + bw), round(top + bh)), True


def subject_box(mask, box):
    """The moving region (no margin) inside the crop, as a white rectangle on black, FRAME_W x FRAME_H."""
    out = Image.new('L', (box[2] - box[0], box[3] - box[1]), 0)
    b = mask.crop(box).getbbox()
    if b:
        ImageDraw.Draw(out).rectangle(b, fill=255)
    return out.resize((FRAME_W, FRAME_H), Image.BOX)


def vignette(size, strength):
    """Alpha that grows from 0 in the middle to [strength] at the corners (an ellipse, smooth)."""
    w, h = size
    small = Image.new('L', (64, 48))
    px = small.load()
    for y in range(48):
        for x in range(64):
            d = ((x - 31.5) / 32) ** 2 + ((y - 23.5) / 24) ** 2
            px[x, y] = round(255 * strength * min(1.0, max(0.0, (d - 0.35) / 0.65)))
    return small.resize((w, h), Image.BILINEAR)


def tones(photo, box, mask, v):
    """One frame as a FRAME_W x FRAME_H grid of levels 0 (dark) .. levels-1 (light), and the subject box."""
    g = photo.crop(box)
    g = ImageOps.autocontrast(g, cutoff=(1, 1))
    g = g.filter(ImageFilter.UnsharpMask(radius=2, percent=120, threshold=2))
    if v['fade'] > 0:
        g = Image.composite(Image.new('L', g.size, 255), g, vignette(g.size, v['fade']))
    g = g.resize((FRAME_W * 4, FRAME_H * 4), Image.LANCZOS).resize((FRAME_W, FRAME_H), Image.BOX)
    m = subject_box(mask, box)
    edges = g.filter(ImageFilter.FIND_EDGES)
    weights = list(m.tobytes())
    inside = sum(weights) or 1
    detail = sum(e * w for e, w in zip(edges.tobytes(), weights)) / inside / 255
    n, t = v['levels'], bayer(v['bayer'])
    k = v['bayer']
    px = g.load()
    out = Image.new('L', (FRAME_W, FRAME_H))
    op = out.load()
    for y in range(FRAME_H):
        row = t[y % k]
        for x in range(FRAME_W):
            q = px[x, y] / 255 * (n - 1) + row[x % k] - 0.5
            op[x, y] = min(n - 1, max(0, int(q + 0.5)))
    return out, detail


def spread(frame, n):
    """Standard deviation of the tones, 0..0.5."""
    vals = [p / (n - 1) for p in frame.tobytes()]
    mean = sum(vals) / len(vals)
    return (sum((x - mean) ** 2 for x in vals) / len(vals)) ** 0.5


def colour(level, n):
    t = level / (n - 1)
    return tuple(round(INK[c] + (HIGHLIGHT[c] - INK[c]) * t) for c in range(3))


def preview(frame, n):
    """A level grid in the preview colours."""
    return Image.merge('RGB', [frame.point(lambda v, c=c: colour(v, n)[c]) for c in range(3)])


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--variant', default='A', choices=sorted(VARIANTS))
    chosen = ap.parse_args().variant
    mapping = {k: v for k, v in json.load(open(os.path.join(HERE, 'mapping.json'), encoding='utf-8')).items() if not k.startswith('_')}
    db = {e['name']: e for e in json.load(open(fetch(DB_URL, os.path.join(CACHE, 'exercises.json')), encoding='utf-8'))}
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(GIFS, exist_ok=True)
    for f in os.listdir(OUT):
        if f.endswith('.png'):
            os.remove(os.path.join(OUT, f))
    sheet_rows, report, written = [], [], 0
    for ex_id, name in sorted(mapping.items()):
        entry = db.get(name)
        if not entry or len(entry.get('images', [])) < 2:
            report.append('%-28s SEM FOTOS (%s)' % (ex_id, name))
            continue
        photos = [Image.open(fetch(IMG_URL + rel, os.path.join(CACHE, 'img', rel.replace('/', '_')))).convert('L') for rel in entry['images'][:2]]
        if photos[1].size != photos[0].size:
            photos[1] = photos[1].resize(photos[0].size, Image.LANCZOS)
        mask, share = motion_mask(*photos)
        box, on_subject = crop_box(mask, share, photos[0].size)
        row = []
        for key in sorted(VARIANTS):
            v = VARIANTS[key]
            frames, figures = [], []
            for p in photos:
                f, detail = tones(p, box, mask, v)
                frames.append(f)
                figures.append((spread(f, v['levels']), detail))
            contrast = min(c for c, _ in figures)
            detail = min(d for _, d in figures)
            ok = contrast >= MIN_SPREAD and detail >= MIN_DETAIL
            row.append((key, frames, ok))
            if key == chosen:
                verdict = 'ok' if ok else 'REPROVADA'
                report.append('%-28s %s  contraste %.2f  detalhe %.3f  movimento %.1f%%  recorte %s' % (
                    ex_id, verdict, contrast, detail, share * 100, 'no sujeito' if on_subject else 'central'))
                if ok:
                    n = v['levels']
                    strip = Image.new('L', (FRAME_W * 2, FRAME_H))
                    for i, f in enumerate(frames):
                        strip.paste(f.point(lambda x, n=n: round(x * 255 / (n - 1))), (i * FRAME_W, 0))
                    strip.save(os.path.join(OUT, '%s.png' % ex_id), optimize=True)
                    gif = [preview(f, n).resize((FRAME_W * 3, FRAME_H * 3), Image.NEAREST) for f in frames]
                    gif[0].save(os.path.join(GIFS, '%s.gif' % ex_id), save_all=True, append_images=gif[1:], duration=FRAME_MS, loop=0)
                    written += 1
        sheet_rows.append((ex_id, row))
    with open(os.path.join(OUT, 'frames.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump({'levels': VARIANTS[chosen]['levels'], 'width': FRAME_W, 'height': FRAME_H, 'variant': chosen}, f)
    contact(sheet_rows, chosen)
    os.makedirs(PREVIEWS, exist_ok=True)
    with open(REPORT, 'w', encoding='utf-8', newline='\n') as f:
        f.write('Variante %s (%s)\n' % (chosen, VARIANTS[chosen]['label']))
        f.write('\n'.join(report) + '\n')
    print('%d exercícios com fotos (variante %s) em %s; relatório em %s' % (
        written, chosen, os.path.relpath(OUT, ROOT), os.path.relpath(REPORT, ROOT)))
    for line in report:
        if 'REPROVADA' in line or 'SEM FOTOS' in line:
            print('  ' + line)


def contact(rows, chosen):
    """Every exercise in the three variants (start and end), the chosen one marked, failed ones crossed."""
    s, gap, pad, label = 2, 6, 14, 26
    fw, fh = FRAME_W * s, FRAME_H * s
    cell = fw * 2 + gap
    head = 34
    width = pad + 220 + len(VARIANTS) * (cell + pad)
    sheet = Image.new('RGB', (width, head + pad + len(rows) * (fh + label + pad)), (20, 20, 18))
    d = ImageDraw.Draw(sheet)
    try:
        font = ImageFont.load_default(size=18)
    except TypeError:
        font = ImageFont.load_default()
    for j, key in enumerate(sorted(VARIANTS)):
        x = pad + 220 + j * (cell + pad)
        d.text((x, 8), VARIANTS[key]['label'] + ('  (no app)' if key == chosen else ''), fill=(230, 226, 214), font=font)
    for i, (ex_id, variants) in enumerate(rows):
        y = head + pad + i * (fh + label + pad)
        d.text((pad, y + label), ex_id, fill=(230, 226, 214), font=font)
        for j, (key, frames, ok) in enumerate(variants):
            x = pad + 220 + j * (cell + pad)
            n = VARIANTS[key]['levels']
            for k, f in enumerate(frames):
                sheet.paste(preview(f, n).resize((fw, fh), Image.NEAREST), (x + k * (fw + gap), y + label))
            if not ok:
                d.text((x, y + 4), 'reprovada no portão', fill=(230, 90, 80), font=font)
                d.line((x, y + label, x + cell, y + label + fh), fill=(230, 90, 80), width=3)
    sheet.save(SHEET)


if __name__ == '__main__':
    main()
