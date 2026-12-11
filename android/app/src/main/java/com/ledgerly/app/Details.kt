package com.ledgerly.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import org.json.JSONObject

@Composable fun Details(vm:WorkspaceModel,p:Panel) {
    val r=p.record?:JSONObject()
    val heading=when(p.type){
        "entryDetail"->entryKinds[r.s("kind")]?:title(r.s("kind"))
        "loanDetail","masterDetail"->r.s("name")
        "auditDetail"->"Change details"
        else->"Review request"
    }
    val upload=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)vm.upload(p.id,uri)}
    var downloadPath by remember{mutableStateOf("")}
    val download=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->if(uri!=null)vm.export(uri,downloadPath)}
    LazyColumn(Modifier.fillMaxWidth(),contentPadding=PaddingValues(22.dp,0.dp,22.dp,32.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item {
            Eyebrow("DETAILS / LEDGERLY")
            Text(heading,style=MaterialTheme.typography.headlineMedium)
            ErrorCard(vm.error)
        }
        when(p.type) {
            "entryDetail" -> {
                item {
                    Text(rupees(r.n("amount")),fontSize=36.sp,fontWeight=FontWeight.SemiBold)
                    Badge(title(r.s("kind")))
                }
                item {
                    Tile {
                        listOf("Date" to r.s("date"),"Project" to r.s("project","Company-wide"),"Partner" to r.s("party"),"Account" to r.s("account"),"Category" to r.s("category"),"Reference" to r.s("reference"),"Recorded by" to r.s("actor"),"Notes" to r.s("note"))
                            .filter{it.second.isNotBlank()}.forEach{DetailLine(it.first,it.second)}
                        if(r.s("kind")=="repayment") {
                            HorizontalDivider()
                            listOf("principal","interest","fees").forEach{DetailLine(title(it),rupees(r.n(it)))}
                        }
                    }
                }
                if(r.s("reversed_by").isNotBlank())item{Badge("Reversed — original preserved",MaterialTheme.colorScheme.error)}
                item {
                    SectionTitle("Attachments")
                    if(vm.attachments.isEmpty())Text("No attachments",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(vm.attachments,key={it.s("id")}) { attachment ->
                    OutlinedButton({downloadPath="/attachments/${attachment.s("id")}";download.launch(attachment.s("name"))},Modifier.fillMaxWidth(),enabled=!vm.busy) {
                        Icon(Icons.Rounded.FileDownload,null);Spacer(Modifier.width(8.dp));Text(attachment.s("name"),Modifier.weight(1f))
                    }
                }
                if(vm.canWrite)item {
                    OutlinedButton({upload.launch(arrayOf("application/pdf","image/png","image/jpeg"))},Modifier.fillMaxWidth(),enabled=!vm.busy) {
                        Icon(Icons.Rounded.AttachFile,null);Text("Add attachment · up to 5 MB")
                    }
                }
                if(vm.isAdmin&&r.s("reverses").isBlank()&&r.s("reversed_by").isBlank())item {
                    TextButton({vm.open(Panel("reverse",p.id))},Modifier.fillMaxWidth(),enabled=!vm.busy) {Text("Reverse / correct entry",color=MaterialTheme.colorScheme.error)}
                }
            }
            "loanDetail" -> {
                val terms=r.obj("current_terms")
                item {
                    Text(rupees(r.n("balance")),fontSize=36.sp,fontWeight=FontWeight.SemiBold)
                    Text("Principal outstanding · ${vm.asOf}",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item {
                    Tile {
                        DetailLine("Rate","${terms.s("rate","0")}% ${terms.s("period")}")
                        DetailLine("Method",title(terms.s("method")))
                        DetailLine("Payment frequency",title(terms.s("schedule")))
                        DetailLine("Start date",r.s("start_date"))
                        DetailLine("Maturity",r.s("due_date","Not set"))
                    }
                }
                if(vm.canWrite) {
                    item{BusyButton("Record repayment",vm.busy,{vm.open(Panel("entry",p.id,kind="repayment"))},Modifier.fillMaxWidth())}
                    item {
                        Row {
                            TextButton({vm.open(Panel("entry",p.id,kind="drawdown"))},Modifier.weight(1f)){Text("Add borrowing")}
                            TextButton({vm.open(Panel("terms",p.id,record=terms))},Modifier.weight(1f)){Text("Change terms")}
                        }
                    }
                }
                item{SectionTitle("Terms history")}
                items(r.rows("terms"),key={it.s("id")}) { term ->
                    Tile {
                        Text("${term.s("rate")}% ${term.s("period")} · ${title(term.s("method"))}",fontWeight=FontWeight.Medium)
                        Text("Effective ${term.s("effective_date")}\n${term.s("reason")}",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item{Text("Interest is confirmed with each repayment. This balance excludes automatic accrued interest.",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                items(vm.data.rows("entries").filter{it.s("loan_id")==p.id}){e->EntryRow(e){vm.open(Panel("entryDetail",e.s("id"),record=e))}}
            }
            "masterDetail" -> {
                item {
                    Tile {
                        val fields=when(p.kind){"projects"->listOf("location","budget","income","expense","profit");"parties"->listOf("kind","contact","receivable","payable","advances");"users"->listOf("email","role","active");else->listOf("kind","balance")}
                        fields.forEach { key ->
                            DetailLine(title(key),if(key in listOf("budget","income","expense","profit","receivable","payable","advances","balance"))rupees(r.n(key))else r.s(key).ifBlank{"—"})
                        }
                    }
                }
                if((p.kind=="users"&&vm.isAdmin)||(p.kind!="users"&&vm.canWrite))item {
                    BusyButton("Edit ${if(p.kind=="users")"account & access" else "details"}",vm.busy,{vm.open(Panel(p.kind,p.id,record=r))},Modifier.fillMaxWidth())
                }
                if(p.kind=="projects"||p.kind=="parties") {
                    item{SectionTitle("Recent transactions")}
                    items(vm.data.rows("entries").filter{it.s(if(p.kind=="projects")"project_id" else "party_id")==p.id}){e->EntryRow(e){vm.open(Panel("entryDetail",e.s("id"),record=e))}}
                }
            }
            "auditDetail" -> {
                item{Tile{DetailLine("Changed by",r.s("actor","System"));DetailLine("Action",title(r.s("action")));DetailLine("Recorded at",r.s("created_at"));DetailLine("Reason",r.s("reason","—"))}}
                listOf("Before" to "before_json","After" to "after_json").forEach { (label,key) ->
                    item{Tile{SectionTitle(label);SelectionContainer{Text(runCatching{JSONObject(r.s(key)).toString(2)}.getOrDefault("No values"),fontSize=11.sp,fontFamily=FontFamily.Monospace)}}}
                }
            }
            "approvalDetail" -> {
                val body=runCatching{JSONObject(r.s("payload"))}.getOrDefault(JSONObject())
                item {
                    Tile {
                        Badge(title(r.s("status")))
                        Text(rupees(body.n("amount")),style=MaterialTheme.typography.headlineMedium)
                        DetailLine("Entry",entryKinds[body.s("kind")]?:body.s("kind"))
                        DetailLine("Date",body.s("date"));DetailLine("Submitted by",r.s("actor"))
                        DetailLine("Project",vm.data.rows("projects").find{it.s("id")==body.s("project_id")}?.s("name")?:"Company-wide")
                        DetailLine("Partner",vm.data.rows("parties").find{it.s("id")==body.s("party_id")}?.s("name")?:"—")
                        DetailLine("Account",vm.data.rows("accounts").find{it.s("id")==body.s("account_id")}?.s("name")?:"—")
                        if(body.s("kind")=="repayment")listOf("principal","interest","fees").forEach{DetailLine(title(it),rupees(body.n(it)))}
                        DetailLine("Notes",body.s("note","—"))
                        if(r.s("reason").isNotBlank())DetailLine("Review note",r.s("reason"))
                    }
                }
                if(vm.isAdmin&&r.s("status")=="pending"&&r.s("submitted_by")!=vm.user.s("id")) {
                    item{BusyButton("Approve entry",vm.busy,{vm.open(Panel("review",p.id,kind="approve"))},Modifier.fillMaxWidth())}
                    item{TextButton({vm.open(Panel("review",p.id,kind="reject"))},Modifier.fillMaxWidth()){Text("Reject with reason",color=MaterialTheme.colorScheme.error)}}
                }
            }
        }
        item{TextButton({vm.closePanel()},enabled=!vm.busy,modifier=Modifier.fillMaxWidth()){Text("Close")}}
    }
}
