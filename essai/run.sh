set -x
P=com.thousandlabs.ohara; mkdir -p shots
adb root; sleep 4; adb wait-for-device
adb install -r Ohara.apk || exit 1
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
python3 essai/seed.py
adb shell am start -W -n $(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $P | tail -1); sleep 8; adb shell input keyevent 3; sleep 25; adb shell am force-stop $P
U=$(adb shell stat -c %u /data/data/$P | tr -d '\r')
adb shell rm -rf /data/data/$P/files/bibliotheque; adb push out/bibliotheque /data/data/$P/files/ >/dev/null; adb shell chown -R $U:$U /data/data/$P/files; adb shell restorecon -R /data/data/$P/files
adb logcat -c
adb shell am start -W -n $(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $P | tail -1); sleep 12
python3 - <<'PY'
import subprocess as s,re,time,json
def sh(*a): return s.run(['adb',*a],capture_output=True).stdout
n=0
def shot(name):
    global n; n+=1; time.sleep(1.8); open(f'shots/{n:02d}-{name}.png','wb').write(sh('exec-out','screencap','-p'))
def tap(txt,k=0):
    for t in range(4):
        sh('shell','uiautomator','dump','/sdcard/u.xml'); x=sh('shell','cat','/sdcard/u.xml').decode('utf8','replace'); s.run('adb shell rm /sdcard/u.xml',shell=True)
        m=[g for g in re.finditer(r'<node [^>]*?(?:text|content-desc)="([^"]*)"[^>]*?>',x)]
        c=[]
        import xml.etree.ElementTree as E
        try: nodes=list(E.fromstring(x[x.index('<?xml'):].encode()).iter('node'))
        except Exception as e: print('XML',e); nodes=[]
        for g in nodes:
            v,d=g.get('text') or '',g.get('content-desc') or ''
            if txt in (v,d) or v.startswith(txt) and len(v)<len(txt)+4: c.append([int(q) for q in re.findall(r'-?\d+',g.get('bounds'))])
        if len(c)>k: b=c[k]; sh('shell','input','tap',str((b[0]+b[2])//2),str((b[1]+b[3])//2)); time.sleep(1.5); return True
        time.sleep(1)
    print('ABSENT',txt); return False
def back(): sh('shell','input','keyevent','4'); time.sleep(1.2)
def up(): sh('shell','input','swipe','540','1700','540','600','300'); time.sleep(1)
def lance():
    for k in range(6):
        if b'com.thousandlabs.ohara' in sh('shell','dumpsys activity activities | grep ResumedActivity'): return
        print('RELANCE'); sh('shell','monkey','-p','com.thousandlabs.ohara','-c','android.intent.category.LAUNCHER','1'); time.sleep(9)
def sw(a,b,d): sh('shell','input','swipe','540',str(a),'540',str(b),str(d)); time.sleep(1.2)
def mark(m): sh('shell','log','-t','OHARA_CHRONO','--',m)
time.sleep(5); lance(); shot('accueil'); tap('Reprendre'); time.sleep(9); lance(); shot('chapitre-haut')
mark('ETAPE descendre'); sw(1700,700,500); sw(1700,700,500); shot('descendu')
mark('ETAPE toucher'); sh('shell','input','tap','540','1200'); time.sleep(1.5); shot('touche')
mark('ETAPE remonter un peu'); sw(1000,1160,700); shot('remonte')
mark('ETAPE attente'); time.sleep(3); shot('attente')
mark('ETAPE hesiter')
for k in range(4): sw(1300,1130,350); sw(1130,1300,350)
shot('hesite')
mark('ETAPE lent'); sw(1000,1500,4000); shot('lent')
mark('ETAPE bas')
for k in range(45): sh('shell','input','swipe','540','1900','540','300','60')
time.sleep(2); shot('bas'); sw(1000,1200,600); shot('bas-remonte')
PY
adb logcat -d > shots/log.txt; adb logcat -d -b crash > shots/crash.txt
