package com.thousandlabs.ohara.ui

import com.thousandlabs.ohara.data.Fic
import com.thousandlabs.ohara.data.Library
import com.thousandlabs.ohara.discover.Masking
import com.thousandlabs.ohara.sources.LinkInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * Masquage dans les pages du navigateur.
 * Appui long sur une phrase › « Masquer » : la phrase (ou sa ligne) disparaît tout de suite, et aussi dans les chapitres suivants
 * (règle par texte, tolérante aux nombres et aux petites différences). Les promos et notes d'auteur sont masquées d'office.
 */
object PageMask {
    /** Expression des promos, identique à celle du masquage des chapitres gardés. */
    const val PROMO = "patreon|ko-?fi\\.com|\\bko-?fi\\b|buymeacoffee|buy me a coffee|subscribestar|discord\\.gg|join (my|our|the) discord|" +
        "advanced? chapters?|chapters? ahead|early access|chapters? in advance|support me (on|at)|\\btip jar\\b|paypal\\.me|" +
        "\\bpower stones?\\b|\\bgolden tickets?\\b|vote with your|p\\s*a\\s*t\\s*r\\s*e\\s*o\\s*n|pat-?reon|\\+ ?\\d+ chapters|" +
        "read (up to )?\\d+ chapters|add (it|this|the book|this book) to (your )?(library|collection)|don'?t forget to (review|vote|comment|like)|" +
        "please (review|vote|comment)|leave a (review|comment)|reviews? (are|is) appreciated|\\bcheck out my\\b|my other (stories|fics|works)"

    /** Règles qui s'appliquent à cette page (fic connue : règles de la fic et de son auteur ; sinon règles « partout »). */
    fun rulesFor(info: LinkInfo?): List<Masking.Rule> {
        val fic: Fic? = info?.let { Library.get(it.ficId) }
        return Masking.rules().filter { r ->
            when (r.scope) {
                Masking.Scope.ALL -> true
                Masking.Scope.FIC -> info != null && r.target == info.ficId
                Masking.Scope.AUTHOR -> fic != null && r.target == Masking.authorKey(fic)
            }
        }
    }

    fun config(info: LinkInfo?): JSONObject = JSONObject()
        .put("rules", JSONArray(rulesFor(info).map { it.phrase }))
        .put("promo", Masking.autoPromo && info != null)
        .put("an", Masking.authorNotes && info != null)
        .put("marker", Masking.showMarker)
        .put("re", PROMO)
        .put("nc", Masking.nextChapter && info != null)
        .put("ncre", Masking.NEXT_CH + "|" + Masking.NEXT_LABEL)
        .put("ncone", Masking.NEXT_ONLY)
        .put("sel", info?.let { ReadTracker.mainSelector(it) } ?: "")

    /**
     * Découpe commune au masquage et à la sélection : un bloc est coupé en lignes (aux <br> et aux éléments de bloc),
     * chaque ligne en phrases, avec leurs positions, pour ne cacher que ce qui correspond vraiment.
     */
    private const val SEG_JS = """
var BLK=/^(P|DIV|LI|BLOCKQUOTE|CENTER|TD|TR|TABLE|UL|OL|H[1-6]|HR|SECTION|ARTICLE)$/;
function segs(b,inl){var out=[],cur={nodes:[],text:''};function push(){if(cur.text.trim())out.push(cur);cur={nodes:[],text:''};}
(function walk(n){for(var c=n.firstChild;c;c=c.nextSibling){if(c.nodeType===3){cur.nodes.push({n:c,o:cur.text.length});cur.text+=c.nodeValue;}
else if(c.nodeType===1){if(c.hasAttribute('data-oh-m')||c.hasAttribute('data-oh-shown'))continue;if(c.tagName==='BR'){push();}else if(BLK.test(c.tagName)){push();if(!inl)walk(c);push();}else if(c.tagName!=='SCRIPT'&&c.tagName!=='STYLE')walk(c);}}})(b);push();return out;}
function sentences(t){var r=[],re=/[^.!?…]+(?:[.!?…]+["'”’»)]*|$)/g,m;while((m=re.exec(t))){if(m[0].length===0){re.lastIndex++;continue;}if(m[0].trim())r.push({s:m.index,e:m.index+m[0].length,t:m[0]});}return r;}
function rangeOf(seg,s,e){var r=document.createRange(),st=null,en=null;for(var i=0;i<seg.nodes.length;i++){var x=seg.nodes[i],L=x.n.nodeValue.length;
if(st===null&&s<x.o+L){r.setStart(x.n,Math.max(0,s-x.o));st=1;}if(st!==null&&e<=x.o+L){r.setEnd(x.n,Math.max(0,e-x.o));en=1;break;}}
if(st===null)return null;if(en===null){var l=seg.nodes[seg.nodes.length-1];r.setEnd(l.n,l.n.nodeValue.length);}return r;}
"""

    fun script(cfg: JSONObject): String = """(function(cfg){
window.__ohMaskCfg=cfg;
$SEG_JS
function norm(s){return s.toLowerCase().replace(/[‘’“”]/g,"'").replace(/\d+/g,'#').replace(/[^\p{L}#']+/gu,' ').replace(/\s+/g,' ').trim();}
/* Mots porteurs seulement : les mots courants (the, and, you, que, les…) ne comptent pas pour la ressemblance. */
var STOP={};("the and you your for with that this was were are not but have has had from they them their there then than what when where which will would could should into onto about after before again just only also very much more most some such over under been being its it's his her him she he our out can all any one two who why how did does doing done get got let make made said says say like know see saw look looked back now well even still way here yes yeah que les des une est pas pour dans par sur qui avec mais vous nous elle ils son ses aux sont été chapter chapters").split(' ').forEach(function(w){STOP[w]=1;});
function words(s){return s.split(' ').filter(function(w){return w.length>=4&&!STOP[w];});}
/* Un texte ne correspond à une règle que s'il a à peu près sa taille : une phrase ne fait jamais masquer tout un chapitre. */
function fits(n,p){return n.length<=Math.max(p.length*2.5,p.length+160);}
function match(n,p){p=norm(p);if(!p||!fits(n,p))return false;if(n.indexOf(p)>=0)return true;
/* ressemblance : 80 % des mots porteurs de la règle, au moins 4, et une longueur proche */
if(n.length<p.length*0.6||n.length>p.length*1.8)return false;var pw=words(p).filter(function(w,i,a){return a.indexOf(w)===i;});if(pw.length<4)return false;
var set={};words(n).forEach(function(w){set[w]=1;});var c=0;pw.forEach(function(w){if(set[w])c++;});return c>=Math.max(4,Math.ceil(pw.length*0.8));}
var AN=/^\s*(a\/n|an:|a\.n\.|author'?s'? notes?|note de l'auteur)\b/i;
function root(c){var o=window.__ohCur&&window.__ohCur();if(o)return o;if(!c.sel)return document.body;var best=null,len=0;document.querySelectorAll(c.sel).forEach(function(e){var l=(e.innerText||'').length;if(l>len){len=l;best=e;}});return best||document.body;}
function cands(r){return [r].concat(Array.prototype.slice.call(r.querySelectorAll('p,li,blockquote,center,h2,h3,h4,td,div'))).filter(function(e){return !e.closest('[data-oh-m]')&&(e.textContent||'').trim().length>0;});}
function leaf(e){return !e.querySelector('p,li,blockquote,div,td,center');}
function marker(e){if(!window.__ohMaskCfg.marker)return;var m=document.createElement('div');m.className='oh-mk';m.textContent='Passage masqué — touchez pour l\'afficher';
m.style.cssText='font:12px sans-serif;opacity:.55;border-left:2px dashed currentColor;padding:2px 8px;margin:6px 0;cursor:pointer';
m.onclick=function(){e.style.display='';e.setAttribute('data-oh-shown','1');m.remove();};e.parentNode.insertBefore(m,e);}
/* Garde-fou : jamais plus d'un tiers du texte du chapitre masqué, quelle que soit la règle. */
var budget=0;function room(len){if(budget===Infinity)return true;if(len>budget)return false;budget-=len;return true;}
function hide(e){if(!room((e.textContent||'').length))return;e.setAttribute('data-oh-m','1');marker(e);e.style.setProperty('display','none','important');}
function hideRange(r){if(!r||!room(r.toString().length))return;var sp=document.createElement('span');sp.setAttribute('data-oh-m','1');
try{sp.appendChild(r.extractContents());r.insertNode(sp);}catch(x){return;}sp.style.setProperty('display','none','important');marker(sp);
var nx=sp.nextSibling;if(nx&&nx.nodeType===1&&nx.tagName==='BR'){nx.setAttribute('data-oh-br','1');nx.style.display='none';}}
function bad(t,n,c,re){return c.rules.some(function(p){return match(n,p);})||(re&&t.length<900&&re.test(t));}
function scan(){var c=window.__ohMaskCfg;if(!document.body||c.off)return;var re=c.promo?new RegExp(c.re,'i'):null;var r=root(c);var total=(r.textContent||'').length;
var done=0;r.querySelectorAll('[data-oh-m]').forEach(function(x){done+=(x.textContent||'').length;});
budget=total<1500?Infinity:Math.max(0,total*0.34-done);
var all=cands(r),list=all.filter(leaf);
all.forEach(function(e){if(e.getAttribute('data-oh-m')||e.getAttribute('data-oh-shown'))return;var lf=leaf(e);var i=list.indexOf(e);var t=e.textContent||'';var n=norm(t);
if(lf&&t.length<=900&&(bad(t,n,c,re)||(c.an&&AN.test(t)&&(i<6||i>list.length-10)))){hide(e);return;}
/* bloc long, ou texte posé directement dans un bloc (coupé par des sauts de ligne) : ligne par ligne, puis phrase par phrase */
var ss=segs(e,!lf);for(var k=ss.length-1;k>=0;k--){var sg=ss[k],st=sg.text,sn=norm(st);if(!sn)continue;
if(st.length<=900&&bad(st,sn,c,re)){hideRange(rangeOf(sg,0,st.length));continue;}
if(!c.rules.length)continue;var ph=sentences(st);for(var j=ph.length-1;j>=0;j--){var q=ph[j];if(c.rules.some(function(p){return match(norm(q.t),p);}))hideRange(rangeOf(sg,q.s,q.e));}}});}
/* Annonce du prochain chapitre (« Chapter 51: titre ») : seulement dans le dernier tiers du chapitre, ligne par ligne. */
function tail(){var c=window.__ohMaskCfg;if(!c.nc||c.off||!document.body)return;var re=new RegExp(c.ncre,'i'),one=new RegExp(c.ncone,'i');var r=root(c);
var lines=[];cands(r).filter(leaf).forEach(function(e){if(e.getAttribute('data-oh-shown'))return;segs(e,false).forEach(function(sg){lines.push(sg);});});
var total=0;lines.forEach(function(l){l.at=total;total+=l.text.length;});var from=Math.max(1,lines.length-15);
for(var i=from;i<lines.length;i++){var l=lines[i],t=l.text.trim();if(!t||t.length>250)continue;if(total>=1500&&l.at<total*0.66)continue;
if(!re.test(t))continue;var nx=lines[i+1];var two=one.test(t)&&nx&&nx.text.trim().length<=150;
budget=Infinity;hideRange(rangeOf(l,0,l.text.length));if(two){hideRange(rangeOf(nx,0,nx.text.length));i++;}}}
var scan0=scan;scan=function(){scan0();try{tail();}catch(x){}};
window.__ohMaskScan=scan;scan();
if(!window.__ohMaskT){window.__ohMaskT=setInterval(function(){if(window.__ohMaskScan)window.__ohMaskScan();},2500);}
})(${cfg});"""

    /** Réaffiche tout ce qui est masqué sur la page ouverte, sans changer les règles. */
    const val SHOW_ALL_JS = """(function(){if(window.__ohMaskCfg)window.__ohMaskCfg.off=true;
document.querySelectorAll('[data-oh-m],[data-oh-br]').forEach(function(e){e.style.display='';e.setAttribute('data-oh-shown','1');e.removeAttribute('data-oh-m');});
document.querySelectorAll('.oh-mk').forEach(function(m){m.remove();});})();"""

    /**
     * Script de sélection : signale le texte choisi et la phrase (ou la ligne courte) qui le contient,
     * jamais tout le bloc : sur FanFiction.net, un chapitre entier peut être un seul bloc.
     */
    const val SELECTION_JS = """(function(){
if(window.__ohSel)return;window.__ohSel=1;var t=null;
$SEG_JS
function around(s){var n=s.anchorNode;if(!n)return '';var el=n.nodeType===1?n:n.parentElement;var b=el&&el.closest('p,li,blockquote,center,td,div');if(!b)return '';
var ss=segs(b);for(var k=0;k<ss.length;k++){var sg=ss[k];for(var i=0;i<sg.nodes.length;i++){if(sg.nodes[i].n===n){
var off=sg.nodes[i].o+s.anchorOffset,line=sg.text.trim();if(line.length<=320)return line;
var ph=sentences(sg.text);for(var j=0;j<ph.length;j++){if(off>=ph[j].s&&off<=ph[j].e)return ph[j].t.trim().slice(0,400);}return '';}}}
var bt=(b.textContent||'').trim();return bt.length<=320?bt:'';}
var STOP=' the a an then and but so or nor yet when if as at in on of for to from by with without after before while because since now well yes no oh hey this that these those it he she they we you i his her its their our my your what who whom why how where there here not just even still only also every each some all any '+
'le la les un une des et mais ou puis quand si il elle ils elles on je tu nous vous ce cet cette ces son sa ses leur leurs mon ma mes ton ta tes dans sur sous avec sans pour par en au aux du de alors oui non qui que quoi '+
'el los las y pero con por para yesterday today tomorrow later maybe meanwhile suddenly finally hier demain ensuite enfin pendant soudain ';
var PART='(?:of|the|de|du|des|la|le|von|van|der|den|da|di|del|della|al|el|bin|ibn|y|e|zu|dos|das)';
var W='(?:\\p{Lu}\\.|\\p{Lu}[\\p{L}\\p{M}\\d\u2019\'\\-]*)';
var RW=new RegExp('^\\s+(?:'+PART+'\\s+)?('+W+')','u'),LW=new RegExp('('+W+')((?:\\s+'+PART+')?)\\s+$','u');
var ONE=/^\p{Lu}[\p{L}\p{M}\d\u2019'\-]*\.?$/u;
function stop(w){return STOP.indexOf(' '+w.toLowerCase().replace(/\.$/,'')+' ')>=0;}
/* Appui long sur un mot qui commence par une majuscule : la sélection s'étend aux mots voisins du même nom
   (« Captain » → « Captain America », « Peter » → « Peter Parker », « Monkey » → « Monkey D. Luffy »). */
function expand(s){if(!s||s.rangeCount!==1)return false;var r=s.getRangeAt(0),n=r.startContainer;
if(n!==r.endContainer||n.nodeType!==3)return false;var d=n.data,a=r.startOffset,b=r.endOffset;
var w=d.slice(a,b).trim();if(!ONE.test(w)||stop(w))return false;
a+=d.slice(a,b).indexOf(w);b=a+w.length;if(w.charAt(w.length-1)==='.'&&w.length>2){b--;}
var x=window.__ohExp;if(x&&x.n===n&&a>=x.s&&b<=x.e)return false;
var s0=a,e0=b,k=0,m;
while(k<4&&(m=RW.exec(d.slice(e0)))){if(stop(m[1])&&!/^\p{Lu}\.$/u.test(m[1]))break;e0+=m[0].length;k++;}
var j=0;while(j<3&&(m=LW.exec(d.slice(0,s0)))){if(stop(m[1]))break;s0-=m[0].length;j++;}
if(s0===a&&e0===b)return false;
var tail=d.slice(s0,e0).match(/['’]s$/);if(tail)e0-=2;
window.__ohExp={n:n,s:s0,e:e0};
try{var nr=document.createRange();nr.setStart(n,s0);nr.setEnd(n,e0);s.removeAllRanges();s.addRange(nr);}catch(z){return false;}
return true;}
document.addEventListener('selectionchange',function(){clearTimeout(t);t=setTimeout(function(){
var s=window.getSelection();var txt=s?s.toString().trim():'';if(!txt){OharaSel.selection('','');return;}
try{if(expand(s))return;}catch(z){}
var p='';try{p=around(s);}catch(x){}
var o='',f='';try{var r=s.getRangeAt(0),w=document.createTreeWalker(r.commonAncestorContainer.nodeType===3?r.commonAncestorContainer.parentNode:r.commonAncestorContainer,4,null),n,c=0;
while((n=w.nextNode())&&c<40){if(!r.intersectsNode(n))continue;c++;if(n.__orig!=null){o+=n.__orig;f+=n.nodeValue;}else{o+=n.nodeValue;f+=n.nodeValue;}}
if(o===f)o='';}catch(x){o='';}
OharaSel.selection2(txt,p||txt,o.replace(/\s+/g,' ').trim().slice(0,600),f.replace(/\s+/g,' ').trim());},350);});
})();"""

    /** Masque tout de suite ce passage dans la page ouverte. */
    fun hideNowJs(paragraph: String): String =
        "(function(p){if(!window.__ohMaskCfg)return;window.__ohMaskCfg.off=false;window.__ohMaskCfg.rules.push(p);if(window.__ohMaskScan)window.__ohMaskScan();" +
            "var s=window.getSelection();if(s)s.removeAllRanges();})(${JSONObject.quote(paragraph)})"
}
