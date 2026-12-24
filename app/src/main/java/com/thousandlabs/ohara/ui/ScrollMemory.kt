package com.thousandlabs.ohara.ui

import android.os.Handler
import android.os.Looper
import com.thousandlabs.ohara.data.Prefs
import com.thousandlabs.ohara.data.SafeFile
import com.thousandlabs.ohara.sources.LinkInfo
import org.json.JSONObject
import java.io.File

/**
 * Position de lecture dans chaque chapitre.
 *
 * Pendant la lecture, la page note régulièrement où vous en êtes (et au moment où Ohara passe en arrière-plan) :
 * la part du texte du chapitre déjà dépassée, ou « tout en bas » si vous étiez arrivé à la fin.
 * Quand le chapitre se rouvre (Ohara relancée, fic rouverte depuis la bibliothèque, retour sur la page),
 * il revient à cet endroit au lieu de repartir du haut. La position est mesurée par rapport au texte,
 * pas en pixels : elle reste juste si la taille du texte, le mode lecture ou la traduction changent la mise en page.
 */
object ScrollMemory {
    /** Reprendre chaque chapitre à la position de lecture (activé d'office). */
    var enabled: Boolean get() = Prefs.getBool("resume_pos", true); set(v) = Prefs.putBool("resume_pos", v)

    private const val MAX = 600
    private lateinit var file: File
    /** Adresse du chapitre → position (ordre d'utilisation : les plus anciennes sont oubliées au-delà de 600). */
    private val map = LinkedHashMap<String, JSONObject>(64, 0.75f, true)
    private val main = Handler(Looper.getMainLooper())
    private var dirty = false
    private val writer = Runnable { flush() }

    fun init(root: File) {
        file = File(root, "positions_lecture.json")
        runCatching {
            val o = JSONObject(file.readText())
            synchronized(map) {
                // l'ordre d'enregistrement suit la date : les plus récentes en dernier
                o.keys().asSequence().map { it to o.getJSONObject(it) }.sortedBy { it.second.optLong("d") }
                    .forEach { (k, v) -> map[k] = v }
            }
        }
    }

    fun get(url: String): JSONObject? = synchronized(map) { map[url] }

    /** Position envoyée par la page (appelée sur le fil principal). */
    fun put(url: String, raw: String) {
        if (!::file.isInitialized || url.isBlank()) return
        val v = runCatching { JSONObject(raw) }.getOrNull() ?: return
        v.put("d", System.currentTimeMillis())
        synchronized(map) {
            map[url] = v
            while (map.size > MAX) map.remove(map.keys.first())
        }
        dirty = true
        main.removeCallbacks(writer)
        main.postDelayed(writer, 3000)
    }

    /** Écrit les positions sur le téléphone (aussi appelé quand Ohara passe en arrière-plan). */
    fun flush() {
        main.removeCallbacks(writer)
        if (!dirty || !::file.isInitialized) return
        dirty = false
        val o = JSONObject()
        synchronized(map) { map.forEach { (k, v) -> o.put(k, v) } }
        SafeFile.write(file, o.toString())
    }

    /**
     * Script de la page : enregistre la position pendant la lecture et, si le chapitre a une position gardée,
     * y retourne une fois la page en place. Le moindre geste de votre part arrête le replacement.
     */
    fun script(info: LinkInfo?, saved: JSONObject?): String {
        val sel = (info?.let { ReadTracker.mainSelector(it) + "," } ?: "") + "#storytext"
        return """(function(SEL,saved){
if(window.__ohPos)return;window.__ohPos=1;
function units(){var l=[];try{document.querySelectorAll(SEL).forEach(function(e){if((e.innerText||'').length<400)return;for(var i=0;i<l.length;i++){if(l[i].contains(e)||e.contains(l[i]))return;}l.push(e);});}catch(x){}return l;}
function key(e){var x=e,n=0,m;while(x&&x.nodeType==1&&n<10){var a=x.getAttribute('data-cid')||x.getAttribute('data-chapter-id')||x.getAttribute('data-chapterid');if(a&&/^\d{6,}$/.test(a))return a;
a=x.getAttribute('data-content')||x.id||'';if((m=/^(?:js-)?post-(\d+)$/.exec(a)))return m[1];x=x.parentElement;n++;}return '';}
function H(){return Math.max(document.documentElement.scrollHeight,document.body?document.body.scrollHeight:0);}
function room(){return Math.max(1,H()-window.innerHeight);}
function top(e){return e.getBoundingClientRect().top+window.scrollY;}
/* Bloc de texte en haut de l'écran (une page peut en enchaîner plusieurs : WebNovel, mode Reader de SpaceBattles). */
function current(){var o=window.__ohCur&&window.__ohCur();if(o)return o;var l=units();if(!l.length)return null;var y=window.innerHeight*0.25,best=l[0];
for(var i=0;i<l.length;i++){var r=l[i].getBoundingClientRect();if(r.top<=y){best=l[i];if(r.bottom>=y)break;}}return best;}
/* Paragraphes du texte : le plus précis pour retrouver l'endroit, même si la taille du texte a changé. */
function paras(u){var l=u.querySelectorAll('p');if(l.length<3)l=u.children;return l;}
function measure(){var y=window.scrollY,p={y:y/room(),e:window.innerHeight+y>=H()-8};var u=current();
if(u&&u.offsetHeight>0){p.f=(y-top(u))/u.offsetHeight;/* chapitres enchaînés : la part de la page entière ne veut rien dire */if(window.__ohCur)p.y=p.f=Math.max(0,Math.min(1,p.f));p.k=key(u);var l=paras(u);
for(var i=0;i<l.length;i++){var r=l[i].getBoundingClientRect();if(r.bottom>0){p.n=l.length;p.i=i;p.g=r.height>0?Math.max(0,-r.top/r.height):0;break;}}}return p;}
function target(p){if(!p)return null;if(p.e)return room();
if(p.f!=null&&p.f>=0&&p.f<=1){var l=units(),u=null;if(p.k){for(var i=0;i<l.length;i++){if(key(l[i])===p.k){u=l[i];break;}}}if(!u)u=l[0];
if(u&&u.offsetHeight>0){var l=paras(u),e=p.n&&l.length===p.n?l[p.i]:null;
if(e)return Math.max(0,Math.min(room(),top(e)+(p.g||0)*e.getBoundingClientRect().height));
return Math.max(0,Math.min(room(),top(u)+p.f*u.offsetHeight));}}
return p.y!=null?Math.round(p.y*room()):null;}
var ready=true,want=null,t0=0,lastH=-1,stable=0,timer=null,snap=null;
function finish(){ready=true;want=null;clearTimeout(timer);timer=null;}
/* Le replacement suit la page tant qu'elle se met en place (mode lecture, images, traduction), puis laisse faire le navigateur. */
function step(){if(ready)return;var y=target(want);if(y!=null&&Math.abs(window.scrollY-y)>2)window.scrollTo(0,y);
var h=H();stable=Math.abs(h-lastH)<2?stable+1:0;lastH=h;var el=Date.now()-t0;
if(el>6000||(stable>=5&&el>1500)){finish();return;}timer=setTimeout(step,200);}
function restore(p){if(!p||(!p.e&&(p.y||0)<0.005&&(p.f==null||p.f<0.005)))return;want=p;ready=false;t0=Date.now();lastH=-1;stable=0;clearTimeout(timer);step();}
function stopByUser(){if(!ready)finish();}
['touchstart','wheel','keydown','mousedown'].forEach(function(n){window.addEventListener(n,stopByUser,{passive:true,capture:true});});
function save(){if(!ready||!document.body)return;try{OharaPos.save(location.href,JSON.stringify(measure()));}catch(x){}}
var st=null;window.addEventListener('scroll',function(){if(!ready)return;clearTimeout(st);st=setTimeout(save,700);},{passive:true});
document.addEventListener('visibilitychange',function(){if(document.visibilityState==='hidden')save();});
window.addEventListener('pagehide',save);
/* Mode lecture activé à la main : la page est refaite, on garde l'endroit où vous étiez. */
window.__ohPosSnap=function(){if(ready)snap=measure();};
window.__ohPosAgain=function(){var p=snap||want;snap=null;if(p){p.k='';restore(p);}};
restore(saved);
})(${JSONObject.quote(sel)},${saved?.toString() ?: "null"});"""
    }
}
