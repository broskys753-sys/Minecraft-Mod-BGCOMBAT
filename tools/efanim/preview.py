import numpy as np
from PIL import Image, ImageDraw
import rig as R
import author as A

VIEWS = [("front", 180), ("3/4", 225), ("side", 270)]


def frame_image(rig, local, label=None, views=VIEWS, size=200):
    v = rig.skin(rig.fk(local))
    W = Image.new("RGB", (size * len(views), size), (238, 240, 244))
    for i, (name, yaw) in enumerate(views):
        im = R.render(rig, v, yaw_deg=yaw, size=size, scale=size * 0.34, label=(label + " " if label else "") + name)
        W.paste(im, (i * size, 0))
    return W


def contact_sheet(rig, clip, path, n=8, views=(("3/4", 225), ("side", 270)), size=170):
    ts = np.linspace(0, clip.length, n)
    rows = []
    for t in ts:
        local = A.local_matrices(rig, clip.pose_at(t))
        rows.append(frame_image(rig, local, label=f"{t:.2f}s", views=views, size=size))
    cols = 4
    w, h = rows[0].size
    sheet = Image.new("RGB", (w * cols, h * ((len(rows) + cols - 1) // cols)), (255, 255, 255))
    for i, im in enumerate(rows):
        sheet.paste(im, ((i % cols) * w, (i // cols) * h))
    sheet.save(path)


def gif(rig, clip, path, fps=20, views=(("3/4", 225), ("side", 270)), size=200, repeat=1):
    frames = []
    n = int(clip.length * fps)
    for r_ in range(repeat):
        for i in range(n + 1):
            t = i / fps
            local = A.local_matrices(rig, clip.pose_at(t))
            frames.append(frame_image(rig, local, label=clip.name, views=views, size=size))
    frames[0].save(path, save_all=True, append_images=frames[1:], duration=int(1000 / fps), loop=0)
