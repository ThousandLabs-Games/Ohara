import json,os,time
now=int(time.time()*1000); D=86400000
P=("The rain had not stopped since noon. Sasuke watched the gate and counted the guards for the third time. \"You're late,\" Karin said, without looking up from the scroll.")
def fic(site,sid,t,fd,st,n,read,**k):
    d=dict(id=f"{site}:{sid}",site=site,sid=sid,url=f"https://www.fanfiction.net/s/{sid}/1/" if site=="ffn" else f"https://hors-ligne.ohara/loc:{sid}/0",title=t,author="Aster",fandoms=[fd],summary="A quiet boy wakes up with a power nobody asked for and decides to fix one thing at a time.",status=st,words=n*4200,chCount=n,maxRead=read-1,pCh=max(0,read-1),opened=(now-k.pop('ago',1)*D if read else 0),added=now-40*D,upd=now-k.pop('upd',9)*D,shelves=[],genres=["Adventure","Humor"],chars=["Sasuke U.","Karin"],
      chapters=[dict(t=f"Chapter {i+1}",u=(f"https://hors-ligne.ohara/loc:{sid}/{i}" if site=="loc" else f"https://www.fanfiction.net/s/{sid}/{i+1}/"),w=4200) for i in range(n)])
    d.update(k); return d
L=[fic("loc","demo","Not a Cloud in the Sky","Naruto","ongoing",60,41,hl=[dict(c=39,t="She laughed, and the whole room forgot the storm.",n="J'adore",a=now)],ideas="- Un vrai combat sous la pluie"),
 fic("loc","deux","Silent Treatment","My Hero Academia","complete",89,89,ago=3),
 fic("ffn","101","The Long Way Home","One Piece","ongoing",34,30,newCh=4),
 fic("ffn","102","Gravity Is a Suggestion","Naruto","ongoing",22,22),
 fic("ffn","103","Borrowed Time","Harry Potter","complete",48,12,ago=6),
 fic("ffn","104","Ashes and Ink","Bleach","ongoing",17,17,upd=1100),
 fic("ffn","105","Second Sunrise","Dragon Ball Z","complete",30,0)]
os.makedirs('out/bibliotheque/fics',exist_ok=True); json.dump(L,open('out/bibliotheque/fics.json','w'))
for s,n in(("loc_demo",60),("loc_deux",89)):
    os.makedirs(f'out/bibliotheque/fics/{s}',exist_ok=True)
    for i in range(n): open(f'out/bibliotheque/fics/{s}/{i}.html','w').write("".join(f"<p>{P} <em>Part {j}</em>.</p>" for j in range(140)))
