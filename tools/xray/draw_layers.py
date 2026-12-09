import numpy as np
from PIL import Image, ImageDraw, ImageFilter
W,H=512,288
rng=np.random.default_rng(5)
def noise(gw,gh):
    g=rng.random((gh,gw)).astype(np.float32)
    return np.asarray(Image.fromarray((g*255).astype(np.uint8)).resize((W,H),Image.BICUBIC)).astype(np.float32)/255
def smooth_mask(draw_fn, blur=3.0, thr=0.5):
    m=Image.new('L',(W,H),0); draw_fn(ImageDraw.Draw(m))
    a=np.asarray(m.filter(ImageFilter.GaussianBlur(blur))).astype(np.float32)/255
    return np.clip((a-thr)*6+0.5,0,1)
def to_img(rgb,a):
    return Image.fromarray(np.concatenate([np.clip(rgb,0,255),np.clip(a,0,1)[...,None]*255],-1).astype(np.uint8))
def glow(img,r,k):
    g=np.asarray(img.filter(ImageFilter.GaussianBlur(r))).astype(np.float32); g[...,3]=np.clip(g[...,3]*k,0,255)
    return Image.fromarray(g.astype(np.uint8))
def comp(*ls):
    out=Image.new('RGBA',(W,H),(0,0,0,0))
    for l in ls: out=Image.alpha_composite(out,l)
    return out
# ---- skull mask (facing right), smooth
cran=[(176,150),(165,122),(169,94),(186,68),(214,51),(248,45),(280,52),(303,70),(316,94),(318,112),(324,122),
      (318,130),(311,134),(315,146),(323,158),(316,163),(310,172),(312,184),(302,190),(262,190),(242,178),(226,172),(206,172),(190,166)]
jaw=[(230,176),(234,204),(250,220),(298,221),(309,210),(305,195),(262,197),(246,184)]
skm=smooth_mask(lambda d:(d.polygon(cran,fill=255),d.polygon(jaw,fill=255)),2.5)
# holes: eye, nose, ear, the gap between the jaws behind the teeth
holes=smooth_mask(lambda d:(d.ellipse((268,98,300,130),fill=255),d.polygon([(303,138),(315,157),(299,158)],fill=255),
                           d.ellipse((207,140,221,154),fill=255),d.polygon([(238,186),(258,192),(258,198),(240,196)],fill=255)),1.5)
bonem=np.clip(skm-holes*0.85,0,1)
# x-ray bone: bright rim, dimmer inside, fine grain
blurred=np.asarray(Image.fromarray((bonem*255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(7))).astype(np.float32)/255
rim=np.clip((bonem-blurred)*3.2,0,1)
grain=0.75+0.25*noise(60,34)
lum=np.clip(0.42*grain+0.75*rim,0,1.15)
bone_rgb=np.stack([200*lum+20,240*lum+10,185*lum+20],-1)
bone_a=bonem*np.clip(0.55+0.45*lum,0,1)
skull=to_img(bone_rgb,bone_a); s=ImageDraw.Draw(skull)
# zygomatic arch, brow ridge, sutures, mandible line
LINE=(235,255,225,200)
s.line([(222,150),(250,146),(272,152),(292,148)],fill=LINE,width=2)
s.arc((262,92,306,118),200,330,fill=LINE,width=2)
for pts in [[(200,66),(212,80),(206,95),(219,108),(212,124)],[(248,48),(244,66),(254,84)]]:
    s.line(pts,fill=(120,170,110,170),width=1)
s.line([(246,184),(262,197)],fill=LINE,width=1)
# teeth: uneven, with gaps
x=260
for i in range(8):
    w=4+rng.integers(0,2); ht=10+rng.integers(-2,2)
    s.rounded_rectangle((x,181,x+w,181+ht),radius=1,fill=(230,250,220,235),outline=(120,160,110,255))
    s.rounded_rectangle((x+1,196,x+w,196+ht-1),radius=1,fill=(230,250,220,235),outline=(120,160,110,255))
    x+=w+2
skull_g=comp(glow(skull,7,1.0),skull)
# ---- the head around it: translucent blocky head, neck
head=Image.new('RGBA',(W,H)); d=ImageDraw.Draw(head)
d.rounded_rectangle((148,34,346,248),radius=30,fill=(150,205,140,60))
hm=Image.new('RGBA',(W,H)); dm=ImageDraw.Draw(hm)
dm.rounded_rectangle((148,34,346,248),radius=30,outline=(190,235,170,170),width=3)
dm.polygon([(188,248),(302,248),(314,288),(176,288)],fill=(150,205,140,50))
Image.alpha_composite(comp(head,glow(hm,4,1.0),hm),skull_g).save('xray_skull.png')
# ---- the blade: leaf-shaped, edged, through the eye and out of the back of the skull
blade=Image.new('RGBA',(W,H)); b=ImageDraw.Draw(blade)
poly=[(112,100),(170,104),(260,114),(350,126),(520,134),(520,160),(350,150),(260,132),(170,116)]
b.polygon(poly,fill=(205,245,195,80))
b.line(poly+[poly[0]],fill=(230,255,220,255),width=3,joint='curve')
b.line([(140,106),(520,147)],fill=(230,255,220,140),width=1)
comp(glow(blade,5,1.5),blade).save('xray_blade.png')
# ---- cracks (kept on the bone)
cr=Image.new('RGBA',(W,H)); c=ImageDraw.Draw(cr)
def jag(x,y,ang,length,w):
    pts=[(x,y)]
    for i in range(8):
        ang+=rng.normal(0,0.4); st=length/8
        x+=np.cos(ang)*st; y+=np.sin(ang)*st; pts.append((x,y))
    c.line(pts,fill=(240,255,230,255),width=w,joint='curve'); return pts
for (x,y) in [(284,116),(172,106)]:
    for a in np.linspace(0,2*np.pi,10)[:-1]:
        p=jag(x,y,a+rng.normal(0,0.2),36+rng.random()*36,2)
        if rng.random()<0.7:
            m=p[4]; jag(m[0],m[1],a+rng.normal(0,1.0),16+rng.random()*16,1)
mk=np.asarray(Image.fromarray((skm*255).astype(np.uint8)).filter(ImageFilter.MaxFilter(5))).astype(np.float32)/255
a=np.asarray(cr).astype(np.float32); a[...,3]*=mk; cr=Image.fromarray(a.astype(np.uint8))
comp(glow(cr,3,2.2),cr).save('xray_cracks.png')
pv=Image.open('xray_bg.png').convert('RGBA')
for f in ['xray_skull.png','xray_cracks.png','xray_blade.png']: pv=Image.alpha_composite(pv,Image.open(f))
pv.resize((W*2,H*2),Image.BICUBIC).save('/tmp/xray_preview.png')
