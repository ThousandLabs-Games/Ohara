package com.thousandlabs.ohara.ui

import com.thousandlabs.ohara.data.Fic
import com.thousandlabs.ohara.data.FicStatus
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Styles des pages de fics importées : même texte, habillage différent.
 * FanFiction.net est dessiné par BrowserHolder.offlineHtml ; WebNovel et SpaceBattles le sont ici.
 * Seule l'organisation des pages est reprise : ni logo, ni icône des sites, ni faux compteurs, ni publicité.
 * Aucune dépendance à Android : les pages peuvent être produites et vérifiées hors du téléphone.
 *
 * Tout ce qui sert à naviguer porte la classe « ohr-nav » : la traduction n'y touche pas.
 */
object PageStyles {
    enum class Style(val code: String, val label: String, val sub: String) {
        FFN("ffn", "FanFiction.net", "Bandeau d'informations, texte compact, liste déroulante des chapitres"),
        WN("wn", "WebNovel", "Couverture, résumé et sommaire, chapitres qui s'enchaînent, réglages en touchant le texte"),
        SB("sb", "SpaceBattles", "Présentation de forum : un message par chapitre, liste des threadmarks");

        companion object { fun of(code: String?) = entries.firstOrNull { it.code == code } }
    }

    /** Une page de chapitre : `raw` est le texte déjà nettoyé, `available` les chapitres présents sur le téléphone. */
    class Page(val fic: Fic, val idx: Int, val raw: String, val available: List<Int>, val base: String, val cover: String?) {
        val total = maxOf(fic.totalChapters, idx + 1)
        val prev = available.lastOrNull { it < idx }
        val next = available.firstOrNull { it > idx }
        fun title(i: Int = idx) = fic.chapters.getOrNull(i)?.title?.takeIf { it.isNotBlank() } ?: "Chapter ${i + 1}"
        fun url(i: Int) = "$base/$i"
    }

    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun num(n: Number) = NumberFormat.getIntegerInstance(Locale.ENGLISH).format(n)
    private fun date(ms: Long) = SimpleDateFormat("MMM d, yyyy", Locale.ENGLISH).format(Date(ms))

    /** Date d'un chapitre, seulement quand elle est connue : jamais de date inventée. */
    private fun dateOf(p: Page, i: Int): String {
        val d = p.fic.chapters.getOrNull(i)?.date ?: 0L
        return when {
            d > 0 -> date(d)
            i == 0 && p.fic.published > 0 -> date(p.fic.published)
            i == p.fic.totalChapters - 1 && p.fic.updated > 0 -> date(p.fic.updated)
            else -> ""
        }
    }

    private fun status(f: Fic) = when (f.status) {
        FicStatus.COMPLETE -> "Completed"; FicStatus.ONGOING -> "Ongoing"; FicStatus.HIATUS -> "Hiatus"; FicStatus.DROPPED -> "Dropped"; else -> ""
    }

    /** Liste déroulante des chapitres (style FanFiction.net). */
    fun select(p: Page): String = "<div class=\"ohr-nav\" style=\"margin:14px 0\"><select aria-label=\"Chapitre\" style=\"width:100%;font:15px Roboto,sans-serif;padding:9px;color:inherit;background:transparent;border:1px solid #999;border-radius:4px\" onchange=\"location.href=this.value\">" +
        p.available.joinToString("") { "<option style=\"color:#222;background:#fff\" value=\"${esc(p.url(it))}\"${if (it == p.idx) " selected" else ""}>${it + 1}. ${esc(p.title(it))}</option>" } + "</select></div>"

    fun render(style: Style, p: Page): String = if (style == Style.SB) spaceBattles(p) else webNovel(p)

    private fun head(p: Page, css: String, early: String = "") = "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
        "<title>${esc(p.fic.title)} — ${esc(p.title())}</title><style>$css</style>$early</head>"

    // ---------- SpaceBattles : un sujet de forum, un message par chapitre ----------

    private fun spaceBattles(p: Page): String {
        val f = p.fic
        val author = f.author.ifBlank { "Auteur" }
        val tags = (f.fandoms + f.genres + f.characters).distinct().take(10)
        fun link(i: Int?, label: String) = if (i == null) "<span class=\"btn off\">$label</span>" else "<a class=\"btn\" href=\"${esc(p.url(i))}\">$label</a>"
        val marks = p.available.joinToString("") { i ->
            val info = listOfNotNull(f.chapters.getOrNull(i)?.words?.takeIf { it > 0 }?.let { num(it) + " mots" }, dateOf(p, i).ifBlank { null }).joinToString(" · ")
            "<li${if (i == p.idx) " class=\"on\"" else ""}><a href=\"${esc(p.url(i))}\">${esc(p.title(i))}</a><small>$info</small></li>"
        }
        val nav = "<nav class=\"ohr-nav bar\">${link(p.prev, "« Précédent")}<span>${p.idx + 1} / ${p.total}</span>${link(p.next, "Suivant »")}</nav>"
        val stats = listOfNotNull("Threadmarks: ${p.total}", f.words.takeIf { it > 0 }?.let { "Words: " + num(it) }, status(f).ifBlank { null }?.let { "Status: $it" }, f.rating.ifBlank { null }?.let { "Rated: $it" })
        val intro = if (p.idx == 0 && f.summary.isNotBlank()) "<div class=\"sum\">${esc(f.summary)}</div>" else ""
        return head(p, SB_CSS) + "<body><header><div class=\"crumb ohr-nav\">${esc(f.fandoms.joinToString(" + ").ifBlank { "Fanfiction" })} › Threadmarks</div>" +
            "<h1>${esc(f.title)}</h1><div class=\"meta ohr-nav\">${esc(author)}${f.published.takeIf { it > 0 }?.let { " · " + date(it) } ?: ""}</div>" +
            "<div class=\"tags ohr-nav\">${tags.joinToString("") { "<span>${esc(it)}</span>" }}</div><div class=\"stats ohr-nav\">${esc(stats.joinToString(" · "))}</div>$intro</header>" +
            "<details class=\"marks ohr-nav\"><summary>Threadmarks (${p.available.size})</summary><ol>$marks</ol></details>$nav" +
            "<article class=\"msg\"><div class=\"tm\"><small class=\"ohr-nav\">Threadmark</small><h2>${esc(p.title())}</h2></div>" +
            "<div class=\"user ohr-nav\"><span class=\"av\">${esc(author.take(1).uppercase())}</span><span><b>${esc(author)}</b><small>Auteur de la fic</small></span></div>" +
            "<div class=\"head ohr-nav\"><span>${dateOf(p, p.idx)}</span><span>#${p.idx + 1}</span></div>" +
            "<div id=\"storytext\" class=\"storytext bbWrapper\">${p.raw}</div></article>$nav</body></html>"
    }

    private const val SB_CSS = """
:root{--bg:#e4e9ef;--box:#fbfcfd;--alt:#edf1f6;--line:#c5cfdb;--fg:#1c232b;--dim:#5d6b7a;--link:#28598c;--bar:#2b4560}
@media (prefers-color-scheme:dark){:root{--bg:#12171d;--box:#1b222a;--alt:#222b35;--line:#33404e;--fg:#d5dbe1;--dim:#8d9aa8;--link:#8db7e2;--bar:#263b51}}
*{box-sizing:border-box}
body{margin:0;padding:10px 8px 50px;background:var(--bg);color:var(--fg);font:16px/1.5 'Segoe UI',Roboto,'Noto Sans',sans-serif;overflow-wrap:break-word}
a{color:var(--link);text-decoration:none}
header{padding:4px 4px 12px}.crumb,.meta,.stats{font-size:13px;color:var(--dim)}
h1{font-size:21px;line-height:1.3;font-weight:500;margin:6px 0 4px}
.tags{display:flex;flex-wrap:wrap;gap:5px;margin:8px 0}.tags span{font-size:12px;padding:1px 7px;border:1px solid var(--line);border-radius:3px;background:var(--alt);color:var(--dim)}
.sum{margin-top:10px;padding:10px 12px;border-left:3px solid var(--link);background:var(--box);font-size:15px}
.marks{background:var(--box);border:1px solid var(--line);border-radius:4px;overflow:hidden}
.marks summary{padding:11px 12px;color:var(--link);font-size:15px}
.marks ol{list-style:none;margin:0;padding:0;max-height:60vh;overflow:auto;border-top:1px solid var(--line)}
.marks li{padding:9px 12px;border-bottom:1px solid var(--line)}.marks li.on{background:var(--alt);border-left:3px solid var(--link)}
.marks a{display:block;font-size:15px}.marks small{color:var(--dim);font-size:12px}
.bar{display:flex;justify-content:space-between;align-items:center;margin:12px 0;font-size:14px;color:var(--dim)}
.btn{padding:9px 13px;border-radius:4px;background:var(--bar);color:#fff}.btn.off{opacity:.4}
.msg{background:var(--box);border:1px solid var(--line);border-radius:4px;overflow:hidden}
.tm{background:var(--bar);color:#fff;padding:8px 12px}.tm small{font-size:11px;opacity:.8}.tm h2{font-size:16px;font-weight:500;margin:0}
.user{display:flex;gap:10px;align-items:center;padding:10px 12px;background:var(--alt);border-bottom:1px solid var(--line)}
.user b{display:block;color:var(--link);font-weight:600}.user small{color:var(--dim);font-size:12px}
.av{width:42px;height:42px;border-radius:4px;background:var(--bar);color:#fff;font-size:21px;display:flex;align-items:center;justify-content:center}
.head{display:flex;justify-content:space-between;margin:0 12px;padding:8px 0;border-bottom:1px solid var(--line);font-size:12px;color:var(--dim)}
.storytext{padding:12px 12px 18px}.storytext p{margin:0 0 1em}.storytext img{max-width:100%;height:auto}
.storytext blockquote{margin:1em 0;padding:8px 12px;border-left:3px solid var(--link);background:var(--alt)}
.storytext hr{border:none;border-top:1px solid var(--line);margin:1.4em 0}"""

    // ---------- WebNovel : présentation, sommaire, chapitres qui s'enchaînent ----------

    /** Un chapitre seul : première partie de la page, puis morceaux ajoutés en descendant (« ?part=1 »). */
    fun webNovelPart(p: Page): String =
        "<section class=\"ch\" data-i=\"${p.idx}\" data-prev=\"${p.prev ?: ""}\" data-next=\"${p.next ?: ""}\" data-t=\"${esc(p.fic.title)} — ${esc(p.title())}\">" +
            "<div class=\"no ohr-nav\">Chapitre ${p.idx + 1} / ${p.total}</div><h2>${esc(p.title())}</h2><div class=\"storytext\">${p.raw}</div></section>"

    private fun webNovel(p: Page): String {
        val f = p.fic
        val cover = if (p.cover != null) "<img class=\"cov\" alt=\"\" src=\"${esc(p.cover)}\">" else "<div class=\"cov auto ohr-nav\">${esc(f.title)}</div>"
        val facts = listOfNotNull("${p.total} chapitres", f.words.takeIf { it > 0 }?.let { num(it) + " mots" }, status(f).ifBlank { null })
        val tags = (f.fandoms + f.genres).distinct().take(8).joinToString("") { "<span>${esc(it)}</span>" }
        // la présentation ouvre le premier chapitre ; ailleurs, une ligne suffit et le sommaire reste à portée
        val intro = if (p.idx == 0) "<header class=\"book\">$cover<h1>${esc(f.title)}</h1><div class=\"by ohr-nav\">${esc(f.author)}</div>" +
            "<div class=\"facts ohr-nav\">${facts.joinToString("") { "<span>${esc(it)}</span>" }}</div><div class=\"tags ohr-nav\">$tags</div>" +
            (if (f.summary.isNotBlank()) "<h3 class=\"ohr-nav\">Résumé</h3><p class=\"sum\">${esc(f.summary)}</p>" else "") +
            "<div class=\"go ohr-nav\"><button class=\"main\" data-do=\"read\">Commencer la lecture</button><button data-do=\"toc\">Sommaire</button></div></header>"
        else "<header class=\"line\"><h1>${esc(f.title)}</h1><button class=\"ohr-nav\" data-do=\"toc\">Sommaire</button></header>"
        val toc = p.available.joinToString("") { "<a href=\"${esc(p.url(it))}\" data-c=\"$it\"><i>${it + 1}</i><span>${esc(p.title(it))}</span></a>" }
        val first = webNovelPart(p).replaceFirst("<div class=\"storytext\">", "<div id=\"storytext\" class=\"storytext\">")
        return head(p, WN_CSS, "<script>$WN_EARLY</script>") + "<body data-base=\"${esc(p.base)}\">$intro<main>$first</main><div class=\"end ohr-nav\"></div>" +
            "<div class=\"veil ohr-nav\" data-do=\"close\" hidden></div>" +
            "<aside class=\"toc ohr-nav\" hidden><div class=\"th\"><b>Sommaire</b><button data-do=\"close\">Fermer</button></div><div class=\"tl\">$toc</div></aside>" +
            "<div class=\"set ohr-nav\" hidden><div><button data-do=\"minus\" aria-label=\"Texte plus petit\">A−</button><b class=\"sz\"></b><button data-do=\"plus\" aria-label=\"Texte plus grand\">A+</button><button data-do=\"font\">Police</button></div>" +
            "<div><button data-th=\"auto\">Auto</button><button data-th=\"clair\">Clair</button><button data-th=\"sepia\">Sépia</button><button data-th=\"nuit\">Nuit</button></div>" +
            "<div><button class=\"main\" data-do=\"toc\">Sommaire</button></div></div><script>$WN_JS</script></body></html>"
    }

    private const val WN_CSS = """
:root{--bg:#fff;--fg:#26272b;--dim:#85878f;--soft:#f3f4f7;--line:#e3e5ea;--acc:#3b5bdb;--on:#fff;--size:18px;--font:'Noto Serif','Droid Serif',Georgia,serif}
@media (prefers-color-scheme:dark){:root{--bg:#15161a;--fg:#cfd0d5;--dim:#85878f;--soft:#212329;--line:#30323a;--acc:#8ea2f5;--on:#15161a}}
:root[data-th=clair]{--bg:#fff;--fg:#26272b;--soft:#f3f4f7;--line:#e3e5ea;--acc:#3b5bdb;--on:#fff}
:root[data-th=sepia]{--bg:#f5edda;--fg:#4a3b28;--dim:#8d7a5e;--soft:#eadfc6;--line:#d9caa9;--acc:#8a5a24;--on:#fff}
:root[data-th=nuit]{--bg:#15161a;--fg:#cfd0d5;--soft:#212329;--line:#30323a;--acc:#8ea2f5;--on:#15161a}
*{box-sizing:border-box}[hidden]{display:none!important}
body{margin:0;padding:0 20px 60px;background:var(--bg);color:var(--fg);font:16px/1.5 Roboto,'Noto Sans',sans-serif;overflow-wrap:break-word;-webkit-tap-highlight-color:transparent}
button{font:15px Roboto,sans-serif;color:var(--fg);background:var(--soft);border:1px solid transparent;border-radius:22px;padding:10px 16px}
button.main{background:var(--acc);color:var(--on)}button.on{border-color:var(--acc);color:var(--acc)}
.book{text-align:center;padding:26px 0 30px;border-bottom:1px solid var(--line)}
.cov{display:block;width:172px;height:258px;object-fit:cover;margin:0 auto 18px;border-radius:8px;box-shadow:0 8px 24px rgba(0,0,0,.28)}
.cov.auto{display:flex;align-items:center;justify-content:center;padding:16px;background:linear-gradient(160deg,#33407a,#141a33);color:#fff;font:600 19px/1.3 'Noto Serif',Georgia,serif}
.book h1{font-size:24px;line-height:1.25;margin:0 0 4px}.by{color:var(--dim)}
.facts{display:flex;flex-wrap:wrap;justify-content:center;margin:14px 0}.facts span{padding:0 12px;font-size:14px;font-weight:500}.facts span+span{border-left:1px solid var(--line)}
.tags{display:flex;flex-wrap:wrap;justify-content:center;gap:6px}.tags span{font-size:13px;padding:3px 11px;border-radius:14px;background:var(--soft);color:var(--dim)}
.book h3{text-align:left;font-size:17px;margin:22px 0 6px}.sum{text-align:left;margin:0;line-height:1.6}
.go{display:flex;gap:10px;margin-top:22px}.go button{flex:1;padding:12px 8px}
.line{display:flex;align-items:center;gap:10px;padding:12px 0;border-bottom:1px solid var(--line)}.line h1{flex:1;min-width:0;font-size:14px;font-weight:500;color:var(--dim);margin:0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.line button{padding:7px 14px;font-size:14px}
.ch{padding-top:34px}.ch+.ch{margin-top:44px;border-top:1px solid var(--line)}
.no{font-size:13px;color:var(--dim)}.ch h2{font-size:23px;line-height:1.3;margin:4px 0 22px}
.storytext{font-family:var(--font);font-size:var(--size);line-height:1.75}.storytext p{margin:0 0 1.15em}.storytext img{max-width:100%;height:auto}
.storytext hr{border:none;border-top:1px solid var(--line);margin:1.8em 25%}.storytext blockquote{margin:1em 0;padding-left:14px;border-left:3px solid var(--line)}
.end{text-align:center;color:var(--dim);padding:40px 0 10px}.end a{display:inline-block;background:var(--acc);color:var(--on);text-decoration:none;padding:12px 20px;border-radius:24px}
.veil{position:fixed;inset:0;background:rgba(0,0,0,.45);z-index:20}
.toc{position:fixed;left:0;right:0;bottom:0;height:78%;z-index:21;background:var(--bg);border-radius:18px 18px 0 0;display:flex;flex-direction:column}
.th{display:flex;justify-content:space-between;align-items:center;padding:14px 20px;border-bottom:1px solid var(--line);font-size:17px}
.tl{overflow:auto;flex:1;overscroll-behavior:contain;padding-bottom:var(--pb,0)}.tl a{display:flex;gap:14px;padding:13px 20px;color:var(--fg);text-decoration:none;border-bottom:1px solid var(--line)}
.tl i{font-style:normal;color:var(--dim);min-width:26px}.tl a.on,.tl a.on i{color:var(--acc);font-weight:600}
.set{position:fixed;left:12px;right:12px;bottom:calc(12px + var(--pb,0px));z-index:10;background:var(--bg);border:1px solid var(--line);border-radius:18px;padding:14px;box-shadow:0 8px 30px rgba(0,0,0,.3)}
.set div{display:flex;gap:8px;align-items:center}.set div+div{margin-top:10px}.set button{flex:1;padding:10px 4px}.sz{min-width:30px;text-align:center}"""

    /** Réglages de texte repris avant le premier affichage : pas d'éclair blanc ni de saut. */
    private const val WN_EARLY = """try{var s=JSON.parse(localStorage.getItem('ohr-wn')||'{}'),d=document.documentElement;if(s.th&&s.th!=='auto')d.setAttribute('data-th',s.th);
if(s.size)d.style.setProperty('--size',s.size+'px');if(s.sans)d.style.setProperty('--font',"Roboto,'Noto Sans',sans-serif");}catch(e){}"""

    /**
     * Enchaînement des chapitres : le suivant est ajouté avant d'arriver en bas, et l'adresse suit le chapitre affiché.
     * window.__ohCur donne le texte du chapitre en cours aux autres scripts (suivi de lecture, position, masquage, mode lecture) :
     * tous doivent parler du même chapitre que l'adresse. Après MAX chapitres, un bouton repart sur une page neuve (mémoire du téléphone).
     */
    private const val WN_JS = """(function(){
var MAX=6,D=document,R=D.documentElement,base=D.body.getAttribute('data-base'),S={},busy=false,dead=0,at=null;
try{S=JSON.parse(localStorage.getItem('ohr-wn')||'{}')||{};}catch(e){}
function q(s){return D.querySelector(s);}
function secs(){return D.querySelectorAll('section.ch');}
function num(e,k){var v=e.getAttribute(k);return v===null||v===''?null:+v;}
function cur(){var s=secs(),b=s[0]||null;for(var i=0;i<s.length;i++)if(s[i].getBoundingClientRect().top<=window.innerHeight*.5)b=s[i];return b;}
window.__ohCur=function(){var s=cur();return s?s.querySelector('.storytext'):null;};
function mark(i){D.querySelectorAll('.tl a').forEach(function(a){a.classList.toggle('on',+a.getAttribute('data-c')===i);});}
function follow(){var s=cur();if(!s)return;var i=num(s,'data-i');if(i===at)return;var first=at===null;at=i;mark(i);if(first)return;
try{history.replaceState(null,'',base+'/'+i);}catch(e){}
D.title=s.getAttribute('data-t');var p=num(s,'data-prev'),n=num(s,'data-next');
window.__ohPrevUrl=p===null?null:base+'/'+p;window.__ohNextUrl=n===null?null:base+'/'+n;}
function end(){var s=secs(),e=q('.end');if(!s.length||!e)return;var n=num(s[s.length-1],'data-next');
if(n===null)e.textContent='Dernier chapitre disponible';
else if(s.length>=MAX||dead>2)e.innerHTML='<a href="'+base+'/'+n+'">Continuer : chapitre '+(n+1)+'</a>';else e.textContent='';}
function more(){var s=secs();if(busy||!s.length||s.length>=MAX||dead>2)return;var l=s[s.length-1],n=num(l,'data-next');if(n===null)return;
if(l.getBoundingClientRect().bottom>window.innerHeight*2.5)return;busy=true;
fetch(base+'/'+n+'?part=1',{cache:'no-store'}).then(function(r){return r.text();}).then(function(t){
var d=D.createElement('div');d.innerHTML=t;var x=d.querySelector('section.ch'),m=q('main');if(!x||!m)throw 0;m.appendChild(x);busy=false;end();}).catch(function(){busy=false;dead++;end();});}
function tick(){follow();more();}
window.addEventListener('scroll',tick,{passive:true});setInterval(more,1500);
function pad(){R.style.setProperty('--pb',getComputedStyle(R).paddingBottom);}
function show(s,on){var e=q(s);if(e)e.hidden=!on;}
function apply(){var z=S.size||18;R.style.setProperty('--size',z+'px');q('.sz').textContent=z;
R.style.setProperty('--font',S.sans?"Roboto,'Noto Sans',sans-serif":"'Noto Serif','Droid Serif',Georgia,serif");
var th=S.th||'auto';if(th==='auto')R.removeAttribute('data-th');else R.setAttribute('data-th',th);
D.querySelectorAll('[data-th]').forEach(function(b){if(b.tagName==='BUTTON')b.classList.toggle('on',b.getAttribute('data-th')===th);});}
/* la taille change la hauteur du texte : la ligne lue reste sous les yeux */
function keep(f){var u=window.__ohCur(),l=u?u.querySelectorAll('p'):[],e=null,y=0;for(var i=0;i<l.length;i++){var r=l[i].getBoundingClientRect();if(r.bottom>0){e=l[i];y=r.top;break;}}
f();if(e)window.scrollBy(0,e.getBoundingClientRect().top-y);}
function save(){try{localStorage.setItem('ohr-wn',JSON.stringify(S));}catch(e){}keep(apply);}
D.addEventListener('click',function(ev){var t=ev.target;if(!q('.set')||!t.closest)return;
var b=t.closest('[data-do],button[data-th]');
if(b){var th=b.tagName==='BUTTON'?b.getAttribute('data-th'):null,a=b.getAttribute('data-do');
if(th){S.th=th;save();}
else if(a==='minus'||a==='plus'){S.size=Math.max(13,Math.min(30,(S.size||18)+(a==='plus'?1:-1)));save();}
else if(a==='font'){S.sans=S.sans?0:1;save();}
else if(a==='read'){show('.set',false);q('main').scrollIntoView({behavior:'smooth'});}
else if(a==='toc'){pad();show('.set',false);show('.veil',true);show('.toc',true);var o=q('.tl a.on');if(o)o.scrollIntoView({block:'center'});}
else if(a==='close'){show('.veil',false);show('.toc',false);}
return;}
if(t.closest('a,.set,.toc,.oh-mk,.end'))return;
var sel=window.getSelection&&window.getSelection();if(sel&&String(sel).trim())return;
if(!q('.set').hidden){show('.set',false);return;}
if(t.closest('main')){pad();show('.set',true);}});
apply();tick();end();
})();"""
}
