package com.frederikberg.pai.kit.fixtures

/**
 * A small stand-in for the report kit's page: speaks protocol version 2, shows what a page can reach,
 * and states its own colours for light and dark so it reads in both.
 */
internal object ReportPages {
    fun page(
        title: String,
        body: String,
        options: String,
    ): String =
        """
        <!doctype html><html lang="de"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <meta name="color-scheme" content="light dark">
        <title>$title</title>
        <style>
        :root{color-scheme:light dark;--bg:#fdfcf9;--fg:#1d1c1a;--muted:#66625a;--line:#d8d3c8;--pick:#cfe0f5;--card:#fff}
        @media (prefers-color-scheme:dark){:root{--bg:#16171a;--fg:#eceae4;--muted:#a5a29a;--line:#3a3c42;--pick:#27456b;--card:#1f2126}}
        html,body{background:var(--bg);color:var(--fg)}
        body{font:16px/1.55 system-ui;margin:16px}h1{font-size:1.5rem;line-height:1.25}
        table{border-collapse:collapse;width:100%}td,th{border:1px solid var(--line);padding:6px 8px;text-align:left}
        .card{background:var(--card);border:1px solid var(--line);border-radius:12px;padding:12px;margin:12px 0}
        button{font:inherit;color:var(--fg);background:var(--bg);border:1px solid var(--line);border-radius:8px;margin:4px;padding:10px 14px}
        .on{background:var(--pick)}.muted,#status,#probe{color:var(--muted)}a{color:#4a90d9}
        </style></head>
        <body><h1>$title</h1><p id="status">Waiting for the app.</p>
        $body
        <div id="cards"></div><p id="probe"></p>
        <p><a id="out" href="https://example.com/more" target="_blank">Mehr dazu</a> · <a id="same" href="#cards">Zu den Fragen</a></p>
        <script>
        var host=window.webkit&&window.webkit.messageHandlers&&window.webkit.messageHandlers.paiReport;
        var items={},notes={},options=$options;
        function send(m){m.protocol="pai-report";m.version=2;host.postMessage(JSON.stringify(m));}
        function draw(){
          var box=document.getElementById("cards");box.innerHTML="";
          Object.keys(items).forEach(function(key){
            var s=items[key];if(s.kind==="topic"){return;}
            var card=document.createElement("div");card.className="card";card.id=key;
            var head=document.createElement("b");head.textContent=(s.label||key)+" ("+s.state+")";card.appendChild(head);
            card.appendChild(document.createElement("br"));
            if(s.state==="open"){(options[key]||[]).forEach(function(o){
              var b=document.createElement("button");b.textContent=o;b.id=key+"-"+o;
              if(s.pick&&s.pick.toLowerCase()===o.toLowerCase()){b.className="on";}
              b.onclick=function(){send({type:"pick",key:key,answer:b.className==="on"?null:o});};
              card.appendChild(b);});}
            var line=document.createElement("div");
            line.textContent=s.pick?(s.in_message?"Picked: "+s.pick+" · in your message":"Picked: "+s.pick+" · not in your message yet"):"";
            card.appendChild(line);
            if(notes[key]){var n=document.createElement("div");n.className="muted";n.textContent=notes[key];card.appendChild(n);}
            box.appendChild(card);});}
        window.addEventListener("message",function(e){
          var m=e.data;if(!m||m.protocol!=="pai-report"||m.version!==2){return;}
          if(m.type==="init"||m.type==="items"){Object.keys(m.items).forEach(function(k){items[k]=m.items[k];delete notes[k];});
            document.getElementById("status").textContent="Connected to the app.";draw();}
          if(m.type==="failed"){notes[m.key]=m.text;draw();}});
        var probe=[];
        try{window.localStorage.getItem("x");probe.push("storage: reachable");}catch(e){probe.push("storage: blocked");}
        fetch("https://example.com/").then(function(){probe.push("network: reachable");show();},function(){probe.push("network: blocked");show();});
        function show(){document.getElementById("probe").textContent=probe.join(" · ");}
        if(host){send({type:"ready"});send({type:"blocks",blocks:["a1","b2"]});}
        else{document.getElementById("status").textContent="Open this report in PAI to answer it";}
        window.addEventListener("scroll",function(){send({type:"position",y:window.scrollY,progress:0.1});});
        </script></body></html>
        """.trimIndent()
}
