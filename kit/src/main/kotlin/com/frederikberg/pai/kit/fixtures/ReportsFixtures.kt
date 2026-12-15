package com.frederikberg.pai.kit.fixtures

/** The Reports app. */
object ReportsFixtures {
    private const val PAI_REPORT = "00000000-0000-4000-8000-0000000000d2"
    private const val READ_REPORT = "00000000-0000-4000-8000-0000000000d3"

    private fun report(
        id: String,
        title: String,
        kind: String,
        unread: Boolean,
        summary: String,
        decisions: Int = 0,
        acts: Int = 0,
        family: String? = null,
        sessionTitle: String? = null,
        createdAt: String,
    ) = """
        {"id":"$id","title":"$title","session_id":${sessionTitle?.let { "\"${Fixtures.SESSION_HOME}\"" } ?: "null"},
         "session_title":${sessionTitle?.let { "\"$it\"" } ?: "null"},
         "owner":{"kind":"${if (sessionTitle != null) "session" else "none"}",
                  "session_id":${sessionTitle?.let { "\"${Fixtures.SESSION_HOME}\"" } ?: "null"},
                  "session_title":${sessionTitle?.let { "\"$it\"" } ?: "null"},
                  "session_state":${sessionTitle?.let { "\"ready\"" } ?: "null"},"task_name":null,
                  "last_activity_at":null},
         "writer_session_id":null,"writer_session_title":null,"archived":false,"namespace":null,
         "url":"https://pai.example.com/apps/reports/$id","decisions":{"answered":0,"total":$decisions},
         "created_at":"$createdAt","updated_at":"$createdAt","kind":"$kind","format":"content",
         "slug":${family?.let { "\"$it-weekly\"" } ?: "null"},"family":${family?.let { "\"$it\"" } ?: "null"},
         "summary":"$summary","version":1,"unread":$unread,"read_at":null,"read_minutes":4,
         "open_items":{"decisions":$decisions,"acts":$acts}}
        """.trimIndent()

    private val reports =
        listOf(
            report(
                Fixtures.REPORT,
                "Tomato bed layout",
                "session",
                unread = true,
                summary = "Three layouts compared for the south bed.",
                decisions = 2,
                acts = 1,
                sessionTitle = "Plan the garden",
                createdAt = "2026-11-20T09:00:00+00:00",
            ),
            report(
                PAI_REPORT,
                "Weekly energy review",
                "pai",
                unread = true,
                summary = "Consumption fell by a tenth.",
                family = "energy",
                createdAt = "2026-11-19T07:00:00+00:00",
            ),
            report(
                READ_REPORT,
                "Compost options",
                "session",
                unread = false,
                summary = "Bins, tumblers and a trench.",
                sessionTitle = "Plan the garden",
                createdAt = "2026-11-18T16:30:00+00:00",
            ),
        )

    private val facets =
        """{"unread":2,"archived":0,"kinds":{"session":2,"pai":1},"families":[{"family":"energy","total":1,"unread":1}]}"""

    private fun openItem(
        id: String,
        kind: String,
        label: String,
        title: String,
        options: String,
        key: String,
        reportId: String,
    ) = """
        {"id":"$id","kind":"$kind","label":"$label","number":1,"title":"$title","context":"","recommendation":"",
         "options":$options,"blocks":false,"state":"open","answer":null,"pick":null,"picked_at":null,"todo_id":null,
         "owner":{"kind":"session","session_id":"${Fixtures.SESSION_HOME}","session_title":"Plan the garden",
                  "session_state":"ready","task_name":null,"last_activity_at":null},
         "report":{"id":"$reportId","title":"Tomato bed layout","created_at":"2026-11-20T09:00:00+00:00"},
         "report_key":"$key","moved_to":null,"message_id":null,"message_position":null,
         "created_at":"2026-11-20T09:00:00+00:00","updated_at":"2026-11-20T09:00:00+00:00","resolved_at":null}
        """.trimIndent()

    private fun reportItem(
        key: String,
        kind: String,
        title: String,
        item: String?,
    ) = """
        {"key":"$key","kind":"$kind","title":"$title","detail":"","item":${item ?: "null"},"state":"open","pick":null,
         "decision":null,"todo_id":null,"vote":0,"present":true,"updated_at":"2026-11-20T09:00:00+00:00"}
        """.trimIndent()

    /** A report with its items, as the detail route answers it; [base] is a list row. */
    private fun detail(base: String): String {
        val items =
            listOf(
                reportItem(
                    "decision-1",
                    "decision",
                    "Which layout?",
                    openItem(
                        Fixtures.OPEN_ITEM,
                        "decision",
                        "D1",
                        "Which layout?",
                        """["Rows","Blocks"]""",
                        "decision-1",
                        Fixtures.REPORT,
                    ),
                ),
                reportItem(
                    "act-1",
                    "act",
                    "Order compost",
                    openItem(OPEN_SUGGESTION, "act", "S1", "Order compost", """["Do it"]""", "act-1", Fixtures.REPORT),
                ),
                reportItem("topic-1", "topic", "Raised beds", null),
            )
        return base.removeSuffix("}") + ""","items":[${items.joinToString(",")}],"seen":null}"""
    }

    /** A small stand-in for the report kit's page: speaks protocol version 2 and shows what a page can reach. */
    private fun page(title: String) =
        """
        <!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>$title</title>
        <style>body{font:16px system-ui;margin:16px}.card{border:1px solid #888;border-radius:8px;padding:12px;margin:12px 0}
        button{margin:4px;padding:10px 14px}.on{background:#bcd}.note{color:#a33}</style></head>
        <body><h1>$title</h1><p id="status">Waiting for the app.</p><div id="cards"></div><p id="probe"></p>
        <p><a id="out" href="https://example.com/more" target="_blank">A link out</a> · <a id="same" href="#cards">An anchor</a></p>
        <script>
        var host=window.webkit&&window.webkit.messageHandlers&&window.webkit.messageHandlers.paiReport;
        var items={},notes={},options={"decision-1":["Rows","Blocks"],"act-1":["do it"]};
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
            if(notes[key]){var n=document.createElement("div");n.className="note";n.textContent=notes[key];card.appendChild(n);}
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

    private const val OPEN_SUGGESTION = "00000000-0000-4000-8000-0000000000c2"

    val routes: Map<String, String> =
        mapOf(
            "GET /api/dynamic-reports" to """{"reports":[${reports.joinToString(",")}],"facets":$facets}""",
            "POST /api/dynamic-reports/read-all" to """{"marked":2}""",
        ) +
            reports.flatMapIndexed { index, row ->
                val id = listOf(Fixtures.REPORT, PAI_REPORT, READ_REPORT)[index]
                val title = listOf("Tomato bed layout", "Weekly energy review", "Compost options")[index]
                listOf(
                    "GET /api/dynamic-reports/$id" to """{"report":${detail(row)}}""",
                    "GET /api/dynamic-reports/$id/page" to page(title),
                )
            }

    val patterns: Map<String, String> =
        mapOf(
            "POST /api/dynamic-reports/{id}/viewed" to """{"recorded":true}""",
            "PUT /api/dynamic-reports/{id}/items/{key}" to
                """{"item":${reportItem("topic-1", "topic", "Raised beds", null)}}""",
            "POST /api/dynamic-reports/{id}/read" to """{"report":${reports[0]}}""",
            "POST /api/dynamic-reports/{id}/unread" to """{"report":${reports[2]}}""",
            "POST /api/dynamic-reports/{id}/archive" to """{"report":${reports[2]}}""",
            "POST /api/dynamic-reports/{id}/unarchive" to """{"report":${reports[2]}}""",
            "POST /api/dynamic-reports/{id}/transfer" to """{"report":${reports[0]}}""",
        )
}
