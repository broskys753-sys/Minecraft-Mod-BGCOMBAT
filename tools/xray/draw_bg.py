import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageChops
W,H=512,288
rng=np.random.default_rng(3)
def noise(gw,gh,w=W,h=H):
    g=rng.random((gh,gw)).astype(np.float32)
    return np.asarray(Image.fromarray((g*255).astype(np.uint8)).resize((w,h),Image.BICUBIC)).astype(np.float32)/255
# ---------- background: dark green grunge with blotches and a vignette
n=0.55*noise(8,5)+0.3*noise(30,18)+0.15*noise(120,70)
spots=(noise(90,50)>0.62).astype(np.float32)*0.5+(noise(200,110)>0.7)*0.4
base=np.clip(0.10+0.22*n-0.12*spots,0,1)
yy,xx=np.mgrid[0:H,0:W]; vig=1-0.75*(((xx-W/2)/(W*0.62))**2+((yy-H/2)/(H*0.62))**2)
base=np.clip(base*np.clip(vig,0.15,1),0,1)
bg=np.stack([base*0.35,base*1.0,base*0.32],-1)
Image.fromarray((bg*255).astype(np.uint8)).save('xray_bg.png')
# ---------- glow helper
def glow(layer, r, k):
    g=layer.filter(ImageFilter.GaussianBlur(r))
    a=np.asarray(g).astype(np.float32); a[...,3]=np.clip(a[...,3]*k,0,255)
    return Image.fromarray(a.astype(np.uint8))
def comp(*ls):
    out=Image.new('RGBA',(W,H),(0,0,0,0))
    for l in ls: out=Image.alpha_composite(out,l)
    return out
BONE=(214,240,196)
# ---------- the head: a translucent blocky head (rounded square) with the skull inside, facing right
head=Image.new('RGBA',(W,H)); d=ImageDraw.Draw(head)
d.rounded_rectangle((150,38,344,246),radius=26,fill=(150,205,140,70),outline=(190,235,170,150),width=3)
neck=Image.new('RGBA',(W,H)); dn=ImageDraw.Draw(neck)
dn.polygon([(190,246),(300,246),(312,288),(178,288)],fill=(150,205,140,55))
skull=Image.new('RGBA',(W,H)); s=ImageDraw.Draw(skull)
# cranium + face profile (one outline, facing right)
outline=[(176,150),(166,120),(172,92),(190,68),(218,52),(250,48),(280,56),(302,74),(314,98),(316,114),
         (322,120),(318,128),(310,132),(314,146),(322,158),(314,162),(308,170),(310,184),(300,190),
         (262,190),(240,176),(224,170),(206,170),(190,166)]
s.polygon(outline,fill=BONE+(215,))
# mandible
s.polygon([(232,176),(238,206),(254,218),(300,218),(308,208),(304,194),(262,196),(246,184)],fill=BONE+(215,))
s.polygon([(224,170),(232,176),(236,200),(226,196)],fill=BONE+(190,))
# bone shading: noise inside
bone=np.asarray(skull).astype(np.float32)
nz=0.6+0.4*noise(40,24)
bone[...,0:3]*=nz[...,None]
skull=Image.fromarray(np.clip(bone,0,255).astype(np.uint8)); s=ImageDraw.Draw(skull)
DARK=(30,60,30,235)
s.ellipse((268,100,300,132),fill=DARK)                      # eye socket
s.polygon([(304,138),(314,156),(300,158)],fill=DARK)        # nose
s.polygon([(244,150),(262,146),(270,160),(252,166)],fill=(60,100,55,160))  # cheek hollow
s.ellipse((206,140,222,156),fill=(50,90,45,200))            # ear hole
for i in range(8):                                          # teeth
    x=258+i*6
    s.rectangle((x,182,x+4,194),fill=BONE+(255,),outline=(90,130,80,255))
    s.rectangle((x,196,x+4,206),fill=BONE+(255,),outline=(90,130,80,255))
s.line([(258,195),(306,195)],fill=(40,80,40,255),width=2)
# sutures and texture lines
for pts in [[(200,64),(214,80),(208,96),(222,108),(214,126)],[(250,50),(246,70),(256,86)],[(290,62),(280,78)]]:
    s.line(pts,fill=(90,140,80,200),width=2)
skull_g=comp(glow(skull,6,1.2),skull)
Image.alpha_composite(comp(neck,head),skull_g).save('xray_skull.png')
# ---------- the blade: from the right edge (the hand) through the eye and out of the back of the skull, its tip left
blade=Image.new('RGBA',(W,H)); b=ImageDraw.Draw(blade)
tip=(118,104); root_top=(520,130); root_bot=(520,158)
poly=[tip,(200,112),(330,124),root_top,root_bot,(330,150),(200,126)]
b.polygon(poly,fill=(200,240,190,70))
b.line(poly+[tip],fill=(225,255,215,255),width=3)
b.line([(150,112),(470,140)],fill=(225,255,215,150),width=1)   # the edge bevel
blade_g=comp(glow(blade,5,1.6),blade)
blade_g.save('xray_blade.png')
# ---------- cracks: jagged bright lines from where it went in (the eye) and came out (the back of the skull)
cr=Image.new('RGBA',(W,H)); c=ImageDraw.Draw(cr)
def jag(x,y,ang,length,w):
    pts=[(x,y)]
    for i in range(7):
        ang+=rng.normal(0,0.45); step=length/7
        x+=np.cos(ang)*step; y+=np.sin(ang)*step; pts.append((x,y))
    c.line(pts,fill=(235,255,220,255),width=w)
    return pts
for (x,y) in [(282,118),(176,110)]:
    for a in np.linspace(0,2*np.pi,9)[:-1]:
        p=jag(x,y,a+rng.normal(0,0.2),38+rng.random()*34,2)
        if rng.random()<0.6: 
            m=p[3]; jag(m[0],m[1],a+rng.normal(0,0.9),18+rng.random()*14,1)
# keep the cracks on the skull only
mask=np.asarray(skull.split()[3]).astype(np.float32)/255
mask=np.asarray(Image.fromarray((mask*255).astype(np.uint8)).filter(ImageFilter.MaxFilter(5))).astype(np.float32)/255
a=np.asarray(cr).astype(np.float32); a[...,3]*=mask
cr=Image.fromarray(a.astype(np.uint8))
comp(glow(cr,3,2.0),cr).save('xray_cracks.png')
# ---------- preview: all layers
pv=Image.open('xray_bg.png').convert('RGBA')
for f in ['xray_skull.png','xray_cracks.png','xray_blade.png']: pv=Image.alpha_composite(pv,Image.open(f))
pv.resize((W*2,H*2),Image.BICUBIC).save('/tmp/xray_preview.png')
