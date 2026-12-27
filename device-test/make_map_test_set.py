# -*- coding: utf-8 -*-
"""Tao bo test cap clean/degraded de do mAP trong app.

Sach clean (anh COCO co doi tuong ro rang) -> tong hop 5 loai suy giam ->
cap (clean, degraded) de do mAP@50 truoc/sau khoi phuc trong app.
"""
import io
import os
import urllib.request

import numpy as np
from PIL import Image, ImageFilter

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'device-test', 'map_test')
CLEAN_DIR = os.path.join(OUT, 'clean')
DEG_DIR = os.path.join(OUT, 'degraded')
os.makedirs(CLEAN_DIR, exist_ok=True)
os.makedirs(DEG_DIR, exist_ok=True)

# Anh COCO val2017 co doi tuong ro rang (meo, cho, nguoi, xe...)
COCO_IDS = [
    '000000039769',  # hai con meo tren sofa - rat hop ten project
    '000000000139',  # nguoi + xe dap
    '000000000285',  # cho
    '000000000632',  # nguoi cat toc (person)
    '000000000724',  # xe buyt tren duong
]

BASE = 'http://images.cocodataset.org/val2017/{}.jpg'
rng = np.random.RandomState(42)

def fit512(img):
    w, h = img.size
    if max(w, h) <= 512:
        return img
    s = 512.0 / max(w, h)
    return img.resize((int(w * s), int(h * s)), Image.LANCZOS)

def deg_noise(img):
    a = np.asarray(img).astype(np.float32)
    noise = rng.normal(0, 40, a.shape)
    out = np.clip(a + noise, 0, 255).astype(np.uint8)
    return Image.fromarray(out)

def deg_blur(img):
    return img.filter(ImageFilter.GaussianBlur(radius=4))

def deg_lowlight(img):
    a = np.asarray(img).astype(np.float32) / 255.0
    a = (a * 0.28) ** 1.35  # toi + mat tuong phan nhu chup thieu sang
    noise = rng.normal(0, 0.02, a.shape)
    out = np.clip((a + noise) * 255.0, 0, 255).astype(np.uint8)
    return Image.fromarray(out)

def deg_haze(img):
    a = np.asarray(img).astype(np.float32)
    airlight = 215.0
    t = 0.45  # transmission thap = suong day
    out = a * t + airlight * (1 - t)
    return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8))

def deg_rain(img):
    a = np.asarray(img).astype(np.float32)
    h, w = a.shape[:2]
    streaks = np.zeros((h, w), dtype=np.float32)
    for _ in range(260):
        x = rng.randint(0, w)
        y = rng.randint(0, max(1, h - 40))
        length = rng.randint(12, 42)
        brightness = rng.randint(90, 200)
        for i in range(length):
            yy = y + i
            xx = x + i // 4  # mua hoi xien
            if yy < h and xx < w:
                streaks[yy, xx] = brightness
    out = np.clip(a + streaks[:, :, None], 0, 255).astype(np.uint8)
    img_out = Image.fromarray(out)
    return img_out.filter(ImageFilter.GaussianBlur(radius=0.6))

DEGRADERS = [
    ('noise', deg_noise),
    ('blur', deg_blur),
    ('lowlight', deg_lowlight),
    ('haze', deg_haze),
    ('rain', deg_rain),
]

def main():
    ok = 0
    for idx, cid in enumerate(COCO_IDS):
        url = BASE.format(cid)
        try:
            data = urllib.request.urlopen(url, timeout=30).read()
        except Exception as e:
            print('download fail {}: {}'.format(cid, e))
            continue
        img = fit512(Image.open(io.BytesIO(data)).convert('RGB'))
        # moi anh clean gan voi 1 loai suy giam theo vong quay 5 loai
        clean_name = 'clean_{:02d}.png'.format(idx + 1)
        img.save(os.path.join(CLEAN_DIR, clean_name))
        deg_name, deg_fn = DEGRADERS[idx % len(DEGRADERS)]
        degraded = deg_fn(img)
        degraded.save(os.path.join(DEG_DIR, 'deg_{}_{:02d}.png'.format(deg_name, idx + 1)))
        print('pair {}: clean_{:02d}.png + deg_{}_{:02d}.png ({}x{})'.format(
            cid, idx + 1, deg_name, idx + 1, img.size[0], img.size[1]))
        ok += 1
    print('done: {}/{} pairs'.format(ok, len(COCO_IDS)))

if __name__ == '__main__':
    main()
