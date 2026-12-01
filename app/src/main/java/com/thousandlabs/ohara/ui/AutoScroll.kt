package com.thousandlabs.ohara.ui

import android.webkit.WebView
import com.thousandlabs.ohara.data.Prefs

/**
 * Défilement automatique de la page, à vitesse réglable.
 * Il se met en pause tant que le doigt touche l'écran et reprend au lâcher ;
 * il continue de chapitre en chapitre (relancé à chaque page tant qu'il est activé).
 */
object AutoScroll {
    /** Vitesses proposées, en pixels par seconde. */
    val SPEEDS = listOf(20, 35, 55, 80, 120)

    var on: Boolean = false
        private set

    var speed: Int
        get() = Prefs.getInt("autoscroll_speed", 35).takeIf { it in SPEEDS } ?: 35
        set(v) = Prefs.putInt("autoscroll_speed", v)

    fun label(v: Int = speed): String = when (v) {
        20 -> "Très lente"
        35 -> "Lente"
        55 -> "Moyenne"
        80 -> "Rapide"
        else -> "Très rapide"
    }

    fun toggle(w: WebView?) {
        on = !on
        if (on) apply(w) else w?.evaluateJavascript(STOP, null)
    }

    fun nextSpeed(w: WebView?) {
        speed = SPEEDS[(SPEEDS.indexOf(speed) + 1) % SPEEDS.size]
        if (on) apply(w)
    }

    /** À appeler à chaque page chargée. */
    fun apply(w: WebView?) {
        if (!on || w == null) return
        w.evaluateJavascript(script(speed), null)
    }

    private const val STOP = "if(window.oharaAuto){clearInterval(window.oharaAuto.i);window.oharaAuto=null;}"

    private fun script(pxPerSec: Int) = """(function(){
$STOP
var held=false,acc=0,last=Date.now();
var down=function(){held=true;},up=function(){held=false;last=Date.now();};
if(!window.oharaAutoL){window.oharaAutoL=1;document.addEventListener('touchstart',down,{passive:true,capture:true});
document.addEventListener('touchend',up,{passive:true,capture:true});document.addEventListener('touchcancel',up,{passive:true,capture:true});}
window.oharaAuto={i:setInterval(function(){var now=Date.now(),dt=now-last;last=now;if(held||document.hidden)return;
acc+=$pxPerSec*dt/1000;var d=Math.floor(acc);if(d>0){acc-=d;window.scrollBy(0,d);}},30)};
})();"""
}
