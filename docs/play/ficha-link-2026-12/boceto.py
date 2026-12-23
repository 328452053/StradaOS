import cv2,sys,os
from playwright.sync_api import sync_playwright
H=os.getcwd(); src=[f for f in ("mano.png","mano.jpg","mano-mini.png") if os.path.exists(f)][0]
im=cv2.imread(src); s=1920/im.shape[0]*1.0005
b=cv2.resize(im,None,fx=s,fy=s,interpolation=cv2.INTER_LANCZOS4 if s<4 else cv2.INTER_CUBIC)
hsv=cv2.cvtColor(b,cv2.COLOR_BGR2HSV); m=cv2.dilate(cv2.inRange(hsv,(40,90,60),(80,255,255)),None,iterations=6); b[m>0]=(8,8,8)
if s>4: b=cv2.GaussianBlur(b,(0,0),3)
cv2.imwrite("_bg.jpg",b,[1,95]); BW,BH=b.shape[1],b.shape[0]
FF="".join(f"@font-face{{font-family:R;font-weight:{w};src:url(fonts/roboto-latin-{w}-normal.woff2)}}" for w in (400,500,700,900))
CSS=FF+"*{margin:0;padding:0;box-sizing:border-box}body{font-family:R;position:relative;overflow:hidden;background:#000;color:#fff}.a{position:absolute}"
def escena(L,cap,ox):
    """Foto a 1920 px de alto + pantalla del carro + celular, en las coordenadas de la foto."""
    return f'''<div class="a" style="left:{-ox}px;top:0;width:{BW}px;height:{BH}px;background:url(_bg.jpg)">
<div class="a" style="left:90px;top:556px;width:930px;height:556px;border-radius:26px;background:#050506;padding:13px;box-shadow:0 0 0 2px #2b2d33,0 26px 50px #000a,0 0 90px #ff4a2622"><img src="cap/{cap}" style="width:100%;height:100%;border-radius:14px;display:block"></div>
<div class="a" style="left:580px;top:1008px;width:310px;height:636px;border-radius:46px;background:linear-gradient(100deg,#5a5d64,#1b1c20 12%,#0c0d0f 50%,#1b1c20 88%,#6a6d75);padding:3px;box-shadow:0 -6px 40px #000b,0 18px 40px #0008"><div style="width:100%;height:100%;border-radius:43px;background:#040405;padding:8px"><div style="width:100%;height:100%;border-radius:35px;overflow:hidden;position:relative"><img src="hd/tel-{L}-v.png" style="width:100%;height:100%;display:block;object-fit:fill"><div class="a" style="left:50%;top:9px;width:11px;height:11px;margin-left:-6px;border-radius:50%;background:#050506"></div></div></div></div></div>'''
T={"es":("Tu celular, en la pantalla del carro","Tema Mirage Glass, se compra aparte en StradaOS","La pantalla de tu celular en la de tu carro"),"en":("Your phone, on your car screen","Mirage Glass theme, sold separately in StradaOS","Your phone screen on your car screen")}
os.makedirs("out",exist_ok=True)
with sync_playwright() as p:
    br=p.chromium.launch()
    for L in sys.argv[1:]:
        cap=f"{L}-mirage-oscuro-v.png"; t=T[L]
        pg=br.new_page(viewport=dict(width=1080,height=1920))
        open("_p.html","w").write(f'<meta charset=utf8><style>{CSS}</style>{escena(L,cap,15)}<div class="a" style="inset:0;background:linear-gradient(#000c 0,#0008 400px,#0000 640px,#0000 1600px,#000a 1920px)"></div><h1 class="a" style="left:75px;top:120px;width:950px;font-weight:900;font-size:104px;line-height:1.02;letter-spacing:-2.6px;text-wrap:balance">{t[0]}</h1><p class="a" style="left:77px;bottom:56px;font-size:29px;font-weight:500;color:#fffc;width:480px;line-height:1.3">{t[1]}</p>')
        pg.goto(f"file://{H}/_p.html"); pg.evaluate("document.fonts.ready"); pg.wait_for_timeout(300); pg.screenshot(path=f"out/{L}-1.jpg",quality=93,type="jpeg"); pg.close()
        k=.56
        pg=br.new_page(viewport=dict(width=1024,height=500),device_scale_factor=2)
        open("_p.html","w").write(f'<meta charset=utf8><style>{CSS}</style><div class="a" style="left:0;top:0;transform-origin:0 0;transform:scale({k}) translate(0px,-520px)">{escena(L,cap,20)}</div><div class="a" style="inset:0;background:linear-gradient(90deg,#0000 50%,#000c 68%)"></div><img class="a" src="logo.png" style="left:622px;top:104px;width:92px;border-radius:21px"><b class="a" style="left:619px;top:212px;font-weight:900;font-size:62px;letter-spacing:-2px;line-height:1;white-space:nowrap">StradaOS Link</b><p class="a" style="left:622px;top:292px;width:350px;font-size:29px;line-height:1.24;font-weight:500;text-wrap:balance">{t[2]}</p>')
        pg.goto(f"file://{H}/_p.html"); pg.evaluate("document.fonts.ready"); pg.wait_for_timeout(300); pg.screenshot(path="_f.png"); pg.close()
        cv2.imwrite(f"out/feature-{L}.png",cv2.resize(cv2.imread("_f.png"),(1024,500),interpolation=cv2.INTER_AREA))
    br.close()
