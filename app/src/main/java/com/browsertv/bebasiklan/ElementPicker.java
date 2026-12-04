package com.browsertv.bebasiklan;

import org.json.JSONObject;

/**
 * Script untuk mode "Tunjuk & Blokir": menyorot elemen di bawah kursor,
 * membuat CSS selector-nya, dan mencari domain asal iklan di dalamnya.
 */
public class ElementPicker {

    /** Dipasang di halaman sekali (aman dipanggil berulang). */
    private static final String INSTALL =
            "(function(){if(window.__tvp)return;"
            + "var P=window.__tvp={level:0,el:null,box:null,fx:.5,fy:.5};"
            // Ubah posisi kursor (pecahan 0..1 dari layar) ke koordinat CSS halaman.
            + "P.pt=function(fx,fy){var v=window.visualViewport;"
            + "if(v)return[v.offsetLeft+fx*v.width,v.offsetTop+fy*v.height];"
            + "return[fx*innerWidth,fy*innerHeight];};"
            + "P.at=function(){var p=P.pt(P.fx,P.fy);var e=document.elementFromPoint(p[0],p[1]);"
            + "if(!e)return null;for(var i=0;i<P.level;i++){var q=e.parentElement;"
            + "if(!q||q===document.body||q===document.documentElement)break;e=q;}return e;};"
            + "P.show=function(){var e=P.at();P.el=e;"
            + "if(!P.box||!P.box.isConnected){P.box=document.createElement('div');"
            + "P.box.style.cssText='position:fixed;pointer-events:none;z-index:2147483647;"
            + "border:3px solid #ff3b3b;background:rgba(255,59,59,.25);border-radius:4px;box-sizing:border-box';"
            + "document.documentElement.appendChild(P.box);}"
            + "var s=P.box.style;if(!e){s.display='none';return;}"
            + "var r=e.getBoundingClientRect();s.display='block';s.left=r.left+'px';s.top=r.top+'px';"
            + "s.width=r.width+'px';s.height=r.height+'px';};"
            + "P.hideBox=function(){if(P.box&&P.box.parentNode)P.box.parentNode.removeChild(P.box);P.box=null;};"
            + "P.esc=function(s){return(window.CSS&&CSS.escape)?CSS.escape(s):s.replace(/[^a-zA-Z0-9_-]/g,'\\\\$&');};"
            + "P.part=function(e){var t=e.tagName.toLowerCase();"
            + "if(e.id&&!/\\d{3,}/.test(e.id))return t+'#'+P.esc(e.id);"
            + "var c=[].slice.call(e.classList).filter(function(k){return k&&k.length<40&&!/\\d{3,}/.test(k);}).slice(0,3);"
            + "if(c.length)return t+'.'+c.map(P.esc).join('.');"
            + "var n=1,s=e;while((s=s.previousElementSibling)){if(s.tagName===e.tagName)n++;}"
            + "return t+':nth-of-type('+n+')';};"
            + "P.selector=function(e){var parts=[],cur=e;"
            + "while(cur&&cur!==document.body&&cur!==document.documentElement&&parts.length<7){"
            + "parts.unshift(P.part(cur));var sel=parts.join(' > ');"
            + "try{var m=document.querySelectorAll(sel);if(m.length===1&&m[0]===e)return sel;}catch(x){}"
            + "cur=cur.parentElement;}return parts.join(' > ');};"
            + "P.info=function(){var e=P.el;if(!e)return null;var hosts={};"
            + "var me=location.hostname.replace(/^www\\./,'');"
            + "var list=[e].concat([].slice.call(e.querySelectorAll('iframe,img,script,embed,object,video,source,a')));"
            + "list.slice(0,300).forEach(function(n){var u=n.src||n.href||n.data||'';"
            + "if(typeof u!=='string'||!/^https?:/i.test(u))return;"
            + "try{var h=new URL(u).hostname.replace(/^www\\./,'');"
            + "if(h&&h!==me&&h.slice(-me.length-1)!=='.'+me&&me.slice(-h.length-1)!=='.'+h)hosts[h]=1;}catch(x){}});"
            + "var r=e.getBoundingClientRect();"
            + "return{selector:P.selector(e),tag:e.tagName.toLowerCase(),w:Math.round(r.width),"
            + "h:Math.round(r.height),hosts:Object.keys(hosts).slice(0,6)};};"
            + "P.hideNow=function(sel){try{[].forEach.call(document.querySelectorAll(sel),"
            + "function(n){n.style.setProperty('display','none','important');});}catch(x){}};"
            + "})();";

    /** Sorot elemen di posisi kursor (fx, fy = posisi relatif 0..1). */
    public static String show(float fx, float fy, boolean resetLevel) {
        return INSTALL + "window.__tvp.fx=" + fx + ";window.__tvp.fy=" + fy + ";"
                + (resetLevel ? "window.__tvp.level=0;" : "") + "window.__tvp.show();";
    }

    /** Ubah tingkat (0 = elemen terkecil; makin besar = kotak induk yang lebih luas). */
    public static String changeLevel(int delta) {
        return INSTALL + "window.__tvp.level=Math.max(0,window.__tvp.level+(" + delta + "));"
                + "window.__tvp.show();";
    }

    /** Mengembalikan objek info elemen yang sedang disorot (atau null). */
    public static String info() {
        return INSTALL + "window.__tvp.info();";
    }

    public static String hideNow(String selector) {
        return INSTALL + "window.__tvp.hideNow(" + JSONObject.quote(selector) + ");";
    }

    public static String stop() {
        return "(function(){if(window.__tvp)window.__tvp.hideBox();})();";
    }

    /** CSS untuk aturan sembunyikan buatan pengguna di situs ini. */
    public static String customCss(java.util.List<String> selectors) {
        StringBuilder sb = new StringBuilder();
        // Satu aturan per selector, supaya satu selector rusak tidak membatalkan yang lain.
        for (String sel : selectors) sb.append(sel).append("{display:none!important;}\n");
        String css = sb.toString();
        return "(function(){try{var s=document.getElementById('__tvcustom');"
                + "if(!s){s=document.createElement('style');s.id='__tvcustom';"
                + "(document.head||document.documentElement).appendChild(s);}"
                + "s.textContent=" + JSONObject.quote(css) + ";}catch(e){}})();";
    }
}
