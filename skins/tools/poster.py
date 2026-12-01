"""Draws the BarraPVP cosmetics poster from catalog.json, the store icons and the skin previews.
Run directly to write skins/cosmetics-poster.png; build_pack.py imports PACK_IMAGE for the in-game board."""
import json, colorsys, os
from PIL import Image, ImageDraw, ImageFont, ImageFilter
R=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','..')+os.sep
cat=json.load(open(R+'catalog.json')); items={i['id']:i for i in cat['items']}
F=lambda n,s: ImageFont.truetype(f'/usr/share/fonts/opentype/inter/Inter-{n}.otf',s)
MONO=lambda s: ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf',s)
BG=(11,13,26); PANEL=(21,26,48); PANEL2=(27,33,64); LINE=(42,51,88); TEXT=(232,236,248); MUTED=(140,150,185); GOLD=(255,200,70)
RC={'common':(207,214,228),'uncommon':(85,224,122),'rare':(90,160,255),'epic':(180,108,255),'legendary':(255,176,48)}
W=2400; M=60; G=24
H=5200
img=Image.new('RGB',(W,H),BG)
# soft background glow
glow=Image.new('RGB',(W,H),BG); gd=ImageDraw.Draw(glow)
gd.ellipse((1300,-500,2700,500),fill=(30,40,100)); gd.ellipse((-400,1500,700,2600),fill=(40,25,80))
glow=glow.filter(ImageFilter.GaussianBlur(220)); img=Image.blend(img,glow,0.9)
d=ImageDraw.Draw(img,'RGBA')

def text(xy,s,font,fill=TEXT,anchor='la'): d.text(xy,s,font=font,fill=fill,anchor=anchor)
def tw(s,font): return d.textlength(s,font=font)
def rrect(box,r,fill=None,outline=None,width=1): d.rounded_rectangle(box,r,fill=fill,outline=outline,width=width)
def fit(s,font_name,start,maxw):
    sz=start
    while tw(s,F(font_name,sz))>maxw and sz>10: sz-=1
    return F(font_name,sz)

def key(im,tol=10):
    im=im.convert('RGBA'); px=im.load(); bg=px[0,0][:3]
    for y in range(im.height):
        for x in range(im.width):
            p=px[x,y]
            if abs(p[0]-bg[0])<=tol and abs(p[1]-bg[1])<=tol and abs(p[2]-bg[2])<=tol: px[x,y]=(0,0,0,0)
    return im
prev=Image.open(R+'skins/preview.png'); S=1.03
def crop(b): 
    return key(prev.crop(tuple(round(v*S) for v in b)))
def trim(im):
    bb=im.getchannel('A').point(lambda a:255 if a>8 else 0).getbbox(); return im.crop(bb) if bb else im
def paste_fit(im,box,pad=0):
    x0,y0,x1,y1=box; bw,bh=x1-x0-2*pad,y1-y0-2*pad
    sc=min(bw/im.width,bh/im.height); n=im.resize((max(1,int(im.width*sc)),max(1,int(im.height*sc))),Image.NEAREST)
    img.paste(n,(x0+(x1-x0-n.width)//2,y0+(y1-y0-n.height)//2),n)

def glow_at(cx,cy,r,col,a=90):
    g=Image.new('RGBA',(r*2,r*2),(0,0,0,0)); gdr=ImageDraw.Draw(g)
    for i in range(r,0,-4):
        gdr.ellipse((r-i,r-i,r+i,r+i),fill=col+(int(a*(1-i/r)**1.6),))
    img.paste(g,(cx-r,cy-r),g)

def card(x,y,w,h,item):
    rc=RC[item['rarity']]
    rrect((x,y,x+w,y+h),18,fill=PANEL,outline=LINE,width=3)
    d.rounded_rectangle((x,y,x+w,y+10),5,fill=rc+(255,))
    d.rectangle((x+3,y+6,x+w-3,y+12),fill=PANEL)  # square off the strip bottom
    d.rectangle((x+12,y,x+w-12,y+7),fill=rc+(255,))
    # name + rarity + price
    pf=F('ExtraBold',30); ps='US$%.2f'%item['price']; pw=tw(ps,pf)
    nf=fit(item['name'],'Bold',34,w-44-pw-28-24); text((x+22,y+26),item['name'],nf)
    text((x+22,y+26+nf.size+6),item['rarity'].upper(),F('Bold',17),rc)
    return rc,ps,pf,pw

def footer_cmd(x,y,w,h,cmd,item,ps,pf,pw):
    # price pill and command box along the bottom of the card
    by=y+h-86
    rrect((x+16,by,x+w-16,by+44),10,fill=(8,10,22),outline=LINE,width=2)
    cf=MONO(22)
    while tw(cmd,cf)>w-60 and cf.size>12: cf=MONO(cf.size-1)
    text((x+w//2,by+22),cmd,cf,(120,230,170),'mm')
    text((x+22,by-30),ps,pf,GOLD,'ls') if False else None
    rrect((x+w-22-pw-28,y+22,x+w-22,y+22+46),23,fill=(60,46,10),outline=GOLD,width=2)
    text((x+w-22-14-pw/2-0,y+22+23),ps,pf,GOLD,'mm')

def section(y,title,sub,col):
    d.rounded_rectangle((M,y,M+14,y+74),7,fill=col)
    text((M+34,y-2),title,F('ExtraBold',54))
    text((M+34,y+56),sub,F('Medium',24),MUTED)
    return y+120

def row(y,ids,h,painter,cmdfn):
    n=len(ids); w=(W-2*M-G*(n-1))//n
    for k,i in enumerate(ids):
        x=M+k*(w+G); it=items[i]
        rc,ps,pf,pw=card(x,y,w,h,it)
        painter(x,y,w,h,it,rc)
        footer_cmd(x,y,w,h,cmdfn(i),it,ps,pf,pw)
    return y+h+G*2

# ---- header
logo=Image.open(R+'public/logo.png').convert('RGBA').resize((190,190),Image.LANCZOS); img.paste(logo,(M,50),logo)
text((M+230,52),'BARRAPVP',F('Black',118),(255,255,255))
text((M+230,168),'COSMETICS',F('Black',118),GOLD)
text((M+1250,78),'Every cosmetic. Every price. How to equip it.',F('SemiBold',38),TEXT)
text((M+1250,130),'100% cosmetic: no stats, no pay-to-win. Just style.',F('Medium',30),MUTED)
lx=M+1250
for r in ['common','uncommon','rare','epic','legendary']:
    rrect((lx,196,lx+170,236),20,fill=(0,0,0,90),outline=RC[r],width=2); text((lx+85,216),r.upper(),F('Bold',17),RC[r],'mm'); lx+=186
y=340

# ---- weapon skins
y=section(y,'WEAPON SKINS','Hold any sword and type the command. Works on every sword type. Needs the server resource pack.',RC['rare'])
sw={'sword_frostbite':(15,10,285,275),'sword_inferno':(385,10,660,275),'sword_void':(760,10,1030,275),'sword_dragon':(1130,10,1405,275)}
def paint_sword(x,yy,w,h,it,rc):
    glow_at(x+w//2,yy+h//2+10,200,rc,70); paste_fit(trim(crop(sw[it['id']])),(x+40,yy+110,x+w-40,yy+h-100))
y=row(y,list(sw),500,paint_sword,lambda i:'/skin '+i)

# ---- armour skins
y=section(y,'ARMOUR SKINS','Wear your armour and type the command. "worn" skins helmet, chestplate, leggings and boots in one go.',RC['epic'])
ar={'armor_aqua':(300,305,890,698),'armor_crimson':(300,730,890,1125),'armor_obsidian':(300,1155,890,1555),'armor_royal':(300,1585,890,1985)}
def paint_arm(x,yy,w,h,it,rc):
    glow_at(x+w//2,yy+h//2,230,rc,60); paste_fit(trim(crop(ar[it['id']])),(x+30,yy+105,x+w-30,yy+h-100))
y=row(y,list(ar),620,paint_arm,lambda i:'/skin '+i+' worn')

# ---- icon sections
def paint_icon(x,yy,w,h,it,rc):
    ic=Image.open(R+'public/icons/'+it['id']+'.png').convert('RGBA'); cx=x+w//2; cy=yy+h//2-6
    glow_at(cx,cy,150,rc,110); n=ic.resize((256,256),Image.NEAREST); img.paste(n,(cx-128,cy-128),n)
y=section(y,'KILL EFFECTS','Plays where your victim falls when you kill a player. Harmless to everyone around.',RC['legendary'])
y=row(y,['lightning_strike','crimson_burst','firework_finale','soul_harvest','void_implosion'],440,paint_icon,lambda i:'/cosmetics '+i)
y=section(y,'TRAILS','Particles that follow you while you move. Arrow Comet leaves a streak behind your arrows.',RC['uncommon'])
y=row(y,['flame_trail','heart_trail','enchant_glyphs','arrow_comet','ender_warp','rainbow_dust'],440,paint_icon,lambda i:'/cosmetics '+i)

# ---- chat mocks
def grad(n,stops):
    out=[]
    for i in range(n):
        t=0 if n==1 else i/(n-1)
        if not stops: r,g,b=colorsys.hsv_to_rgb(t*0.83,0.85,1); out.append((int(r*255+.5),int(g*255+.5),int(b*255+.5))); continue
        if len(stops)==1: out.append(stops[0]); continue
        pos=t*(len(stops)-1); a=min(int(pos),len(stops)-2); f=pos-a
        out.append(tuple(int(round(stops[a][k]*(1-f)+stops[a+1][k]*f)) for k in range(3)))
    return out
hx=lambda v:((v>>16)&255,(v>>8)&255,v&255)
TAGS={'tag_gg':('[GG]',0x55FF55),'tag_barracuda':('[Barracuda]',0x55AAFF),'tag_reaper':('[Reaper]',0xFF3333),'tag_sweat':('[Sweat]',0xFFFF55),'tag_legend':('[Legend]',0xFFAA00)}
NAMES={'name_aqua':[0x00FFFF,0x0066FF],'name_sunset':[0xFF8C00,0xFF3C9E],'name_gold':[0xFFAA00,0xFFF070,0xFFAA00],'name_rainbow':[]}
def chatline(x,yy,w,tag,stops,msg):
    rrect((x+16,yy,x+w-16,yy+64),8,fill=(0,0,0,170)); f=F('Bold',27); cx=x+32; cy=yy+32
    def put(s,c):
        nonlocal cx; text((cx,cy),s,f,c,'lm'); cx+=tw(s,f)
    put('<',(255,255,255))
    if tag: put(tag[0]+' ',hx(tag[1]))
    name='CromHaz'
    if stops is not None:
        for ch,c in zip(name,grad(len(name),[hx(v) for v in stops])): put(ch,c)
    else: put(name,(255,255,255))
    put('> ',(255,255,255)); put(msg,(255,255,255))
def paint_tag(x,yy,w,h,it,rc):
    glow_at(x+w//2,yy+h//2,140,rc,60); chatline(x,yy+150,w,TAGS[it['id']],None,'gg')
def paint_name(x,yy,w,h,it,rc):
    glow_at(x+w//2,yy+h//2,140,rc,60); chatline(x,yy+150,w,None,NAMES[it['id']],'gg')
y=section(y,'CHAT TAGS','A coloured tag in front of your name in chat. One tag at a time.',RC['rare'])
y=row(y,list(TAGS),300,paint_tag,lambda i:'/cosmetics '+i)
y=section(y,'NAME STYLES','Your name in a gradient in chat. Mix with a tag for the full look.',RC['epic'])
y=row(y,list(NAMES),300,paint_name,lambda i:'/cosmetics '+i)

# ---- bundles
y=section(y,'BUNDLES','Best value: several cosmetics for one price. Equip each piece with its own command.',GOLD)
bw=(W-2*M-G)//2
for k,i in enumerate(['bundle_starter','bundle_legend']):
    it=items[i]; x=M+k*(bw+G); h=260; rc,ps,pf,pw=card(x,y,bw,h,it)
    ic=Image.open(R+'public/icons/'+i+'.png').convert('RGBA').resize((192,192),Image.NEAREST)
    glow_at(x+bw-140,y+h//2+10,120,rc,110); img.paste(ic,(x+bw-236,y+h//2-86),ic)
    words=it['description'].split(); lines=[]; cur=''
    for wd in words:
        t=(cur+' '+wd).strip()
        if tw(t,F('Medium',26))>bw-300: lines.append(cur); cur=wd
        else: cur=t
    lines.append(cur)
    for li,ln in enumerate(lines): text((x+22,y+112+li*36),ln,F('Medium',26),TEXT)
    parts={'bundle_starter':['lightning_strike','flame_trail','tag_barracuda'],'bundle_legend':['void_implosion','ender_warp','tag_legend','sword_dragon']}[i]
    sv='Saves US$%.2f vs buying separately'%(sum(items[p]['price'] for p in parts)-it['price'])
    text((x+22,y+h-60),sv,F('Bold',24),(120,230,170))
    rrect((x+bw-22-pw-28,y+22,x+bw-22,y+68),23,fill=(60,46,10),outline=GOLD,width=2); text((x+bw-22-14-pw/2,y+45),ps,pf,GOLD,'mm')
y+=260+G*2

# ---- how to equip
bh=330
rrect((M,y,W-M,y+bh),22,fill=PANEL2,outline=GOLD,width=3)
text((M+36,y+22),'HOW TO EQUIP',F('ExtraBold',46),GOLD)
cmds=[('/cosmetics','see everything you own'),
      ('/cosmetics <id>','equip an effect, trail, tag or name style'),
      ('/skin <id>','skin the sword in your hand'),
      ('/skin <id> worn','skin all the armour you are wearing'),
      ('/cosmetics off [kill|trail|tag|name]','unequip one type (or all if no type)'),
      ('/skin reset','remove a skin (add "worn" for armour)')]
for k,(c,dsc) in enumerate(cmds):
    col=k%2; row_=k//2; cx=M+36+col*1130; cy=y+100+row_*70
    rrect((cx,cy,cx+520,cy+52),10,fill=(8,10,22),outline=LINE,width=2); text((cx+16,cy+26),c,MONO(21),(120,230,170),'lm')
    text((cx+540,cy+26),dsc,fit(dsc,'Medium',23,520),TEXT,'lm')
y+=bh+G
text((W//2,y+24),'Skins need the server resource pack (accept it when you join) and do not show for Bedrock players. Everything else is server-side.',F('Medium',23),MUTED,'mm')
text((W//2,y+62),'Prices in US dollars. Store link coming soon.   |   BarraPVP',F('Bold',23),MUTED,'mm')
y+=110
FULL=img.crop((0,0,W,y))
# The in-game board is a 1:2 plane, so pad the poster with the page colour to exactly 1:2, then shrink it for the pack.
cw=-(-FULL.height//2)
_canvas=Image.new('RGB',(cw,FULL.height),BG); _canvas.paste(FULL,((cw-FULL.width)//2,0))
PACK_IMAGE=_canvas.resize((1600,3200),Image.LANCZOS)
if __name__=='__main__':
    out=os.path.join(R,'skins','cosmetics-poster.png'); FULL.save(out); print(out,FULL.size)
