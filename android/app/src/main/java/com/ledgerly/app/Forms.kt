package com.ledgerly.app

import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import org.json.JSONObject
import org.json.JSONArray
import java.time.LocalDate
import java.util.UUID

data class Field(val key:String,val label:String,val type:String="text",val required:Boolean=true,val options:List<Pair<String,String>> = emptyList(),val default:String="",val hint:String="",val future:Boolean=false)
private fun options(vararg values:String)=values.map{it to title(it)}
private fun listOptions(data:JSONObject,key:String)=data.rows(key).map{it.s("id") to it.s("name")}

@Composable fun ChoiceField(label:String,value:String,choices:List<Pair<String,String>>,enabled:Boolean=true,onChange:(String)->Unit){var expanded by remember{mutableStateOf(false)};Column{OutlinedButton({expanded=true},Modifier.fillMaxWidth().heightIn(min=56.dp),enabled=enabled,shape=RoundedCornerShape(14.dp),contentPadding=PaddingValues(horizontal=13.dp,vertical=9.dp)){Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){Text(label,fontSize=10.sp,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(choices.find{it.first==value}?.second?:"Select…",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurface,maxLines=2)};Icon(Icons.Rounded.ExpandMore,null,Modifier.size(18.dp))};DropdownMenu(expanded,{expanded=false},Modifier.heightIn(max=320.dp)){choices.forEach{(id,text)->DropdownMenuItem(text={Text(text)},onClick={onChange(id);expanded=false})}}}}

private fun formFields(p:Panel,vm:WorkspaceModel,v:Map<String,String>):List<Field>{
    val d=vm.data;val result=mutableListOf<Field>();val project=Field("project_id","Project", "choice",false,listOf("" to "Company-wide")+listOptions(d,"projects"));val party=Field("party_id","Customer / partner","choice",true,listOptions(d,"parties"));val account=Field("account_id","Cash / bank account","choice",true,listOptions(d,"accounts"))
    fun terms(){result+=Field("method","Interest method","choice",options=options("none","flat","reducing","compound"),default="reducing");result+=Field("rate","Interest rate (%)","decimal",default="12",hint="Enter the rate for the selected monthly or yearly period.");result+=Field("period","Rate period","choice",options=options("monthly","yearly"),default="yearly");result+=Field("compounding","Compounding frequency","choice",options=options("monthly","yearly"),default="monthly");result+=Field("schedule","Repayment frequency","choice",options=options("monthly","quarterly","yearly","on_demand","custom"),default="monthly")}
    when(p.type){
        "entry"->{val kind=v["kind"]?:p.kind.ifBlank{"receipt"};result+=Field("kind","Entry type","choice",options=entryKinds.toList(),default=p.kind.ifBlank{"receipt"});result+=Field("date","Transaction date","date",default=today());val isLoan=kind in listOf("drawdown","repayment","opening_loan");if(isLoan)result+=Field("loan_id","Loan","choice",options=listOptions(d,"loans"),default=p.id) else result+=project
            if(!isLoan&&kind in listOf("receipt","invoice","advance","apply_advance","bill","pay_bill","opening_receivable","opening_payable"))result+=party
            if(kind in listOf("receipt","advance","expense","pay_bill","drawdown","repayment","transfer","capital","withdrawal","opening_cash"))result+=account
            if(kind=="transfer")result+=Field("to_account_id","Destination account","choice",options=listOptions(d,"accounts"))
            result+=Field("amount","Total amount (₹)","money")
            if(kind=="repayment"){result+=Field("principal","Principal (₹)","moneyZero",default="0");result+=Field("interest","Interest (₹)","moneyZero",default="0");result+=Field("fees","Fees (₹)","moneyZero",default="0")}
            if(kind in listOf("expense","bill","repayment"))result+=Field("category","Category",required=false,hint="For example: Materials, Labour, Finance costs")
            result+=Field("reference","Payment / invoice reference",required=false);result+=Field("note","Notes","multiline",false)
        }
        "loan"->{result+=Field("name","Loan name");result+=party.copy(label="Bank / lender");result+=project;result+=Field("start_date","Start date","date",default=today(),future=true);result+=Field("due_date","Maturity date","date",false,future=true);terms()}
        "terms"->{result+=Field("effective_date","Effective from","date",default=today(),future=true);terms();result+=Field("reason","Reason for change","multiline")}
        "projects"->{result+=Field("name","Project name");result+=Field("location","Location",required=false);result+=Field("budget","Expense budget (₹)","moneyZero",default="0")}
        "parties"->{result+=Field("name","Name");result+=Field("kind","Partner type","choice",options=options("customer","supplier","lender","other"),default="customer");result+=Field("contact","Contact details",required=false)}
        "accounts"->{result+=Field("name","Account name");result+=Field("kind","Account type","choice",options=options("bank","cash"),default="bank")}
        "organisations"->result+=Field("name","Organisation name")
        "users"->{result+=Field("name","Full name");result+=Field("email","Email address","email");result+=Field("role","Role","choice",options=if(vm.user.s("role")=="owner")options("owner","admin","accountant","viewer") else options("admin","accountant","viewer"),default="accountant");result+=Field("active","Account status","choice",options=listOf("true" to "Active","false" to "Inactive"),default="true");result+=Field("orgs","Organisation access","multi",false,listOptions(d,"organisations"));result+=Field("password",if(p.id.isEmpty())"Initial password" else "New password (optional)","password",p.id.isEmpty(),hint="12–128 characters. Account edits end this user’s sessions.")}
        "password"->{result+=Field("current","Current password","password");result+=Field("password","New password","password",hint="12–128 characters. You’ll sign in again after saving.")}
        "reverse"->{result+=Field("date","Reversal date","date",default=today());result+=Field("reason","Reason for reversal","multiline")}
        "review"->result+=Field("reason",if(p.kind=="approve")"Approval note" else "Reason for rejection","multiline",p.kind!="approve",default=if(p.kind=="approve")"Reviewed and approved" else "")
    }
    if(p.id.isNotBlank()&&p.type in listOf("projects","parties","accounts","users","organisations"))result+=Field("reason","Reason for update","multiline")
    return result
}

@Composable fun PanelContent(vm:WorkspaceModel,p:Panel){when(p.type){"entryDetail","loanDetail","masterDetail","auditDetail","approvalDetail"->Details(vm,p);else->Editor(vm,p)}}

@Composable fun Editor(vm:WorkspaceModel,p:Panel){
    val values=remember(p){mutableStateMapOf<String,String>()};var review by remember(p){mutableStateOf<JSONObject?>(null)};var lastPayload by remember(p){mutableStateOf("")};var requestKey by remember(p){mutableStateOf(UUID.randomUUID().toString())}
    val fields=formFields(p,vm,values)
    LaunchedEffect(p){val initial=p.record?:JSONObject();formFields(p,vm,emptyMap()).forEach{f->values[f.key]=when{f.key=="password"||f.key=="current"||f.key=="reason"->f.default;f.key=="orgs"&&initial.has("orgs")->initial.optJSONArray("orgs")?.let{a->(0 until a.length()).joinToString(","){a.optString(it)}}.orEmpty();f.type.startsWith("money")&&initial.has(f.key)->java.math.BigDecimal.valueOf(initial.n(f.key),2).toPlainString();initial.has(f.key)->initial.s(f.key);else->f.default}}}
    val heading=when(p.type){"entry"->"Make a new entry";"loan"->"A new borrowing plan";"terms"->"Update loan terms";"password"->"Change password";"reverse"->"Correct with a reversal";"review"->if(p.kind=="approve")"Approve this entry" else "Reject this entry";else->"${if(p.id.isBlank())"Add" else "Edit"} ${when(p.type){"parties"->"partner";"users"->"team member";else->p.type.removeSuffix("s")}}"}
    fun prepare():JSONObject{val body=JSONObject();fields.forEach{f->val value=values[f.key]?:f.default;require(!f.required||value.isNotBlank()){ "${f.label} is required." };when{f.type=="multi"->body.put(f.key,JSONArray(value.split(',').filter{it.isNotEmpty()}));f.key=="active"->body.put(f.key,value=="true");f.type.startsWith("money")->body.put(f.key,moneyInput(value.ifBlank{"0"},f.type=="moneyZero"));f.type=="date"&&value.isNotBlank()->body.put(f.key,dateInput(value,f.future));else->body.put(f.key,value)}}
        if(p.type !in listOf("password","review","reverse"))body.put("org_id",vm.organisation)
        if(p.record?.has("version")==true)body.put("version",p.record.n("version"))
        if(p.type=="entry"){
            if(body.s("kind") in listOf("repayment","drawdown","opening_loan")){val loan=vm.data.rows("loans").find{it.s("id")==body.s("loan_id")}?:throw IllegalArgumentException("Select a loan.");body.put("party_id",loan.s("party_id")).put("project_id",loan.s("project_id"))}
            if(body.s("kind")=="repayment")require(body.n("amount")==body.n("principal")+body.n("interest")+body.n("fees")){"Total must equal principal + interest + fees."}
            if(body.s("kind")=="transfer")require(body.s("account_id")!=body.s("to_account_id")){"Choose different source and destination accounts."}
            val payload=body.toString();if(lastPayload.isNotEmpty()&&payload!=lastPayload)requestKey=UUID.randomUUID().toString();lastPayload=payload;body.put("request_key",requestKey)
        }
        if(p.type in listOf("loan","terms")){val rate=body.s("rate").toBigDecimalOrNull();require(rate!=null&&rate>=java.math.BigDecimal.ZERO&&rate<=java.math.BigDecimal("100")){"Interest rate must be between 0 and 100."};if(body.s("method")=="none")require(rate.compareTo(java.math.BigDecimal.ZERO)==0){"Interest-free loans must use a zero rate."}}
        if(body.s("password").isNotEmpty())require(body.s("password").length in 12..128){"Password must contain 12–128 characters."}
        return body
    }
    fun submit(body:JSONObject){val path=when(p.type){"entry"->"/entries";"loan"->"/loans";"terms"->"/loans/${p.id}/terms";"reverse"->"/entries/${p.id}/reverse";"review"->"/approvals/${p.id}/${p.kind}";"password"->"/password";else->"/${p.type}"+if(p.id.isNotEmpty())"/${p.id}" else ""};vm.save(path,body,if(p.id.isNotEmpty()&&p.type in listOf("projects","parties","accounts","users","organisations"))"PUT" else "POST")}
    LazyColumn(Modifier.fillMaxWidth().imePadding(),contentPadding=PaddingValues(22.dp,0.dp,22.dp,30.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
        item{Eyebrow(if(review!=null)"CHECK BEFORE YOU CONFIRM" else "${if(p.id.isBlank())"CREATE" else "UPDATE"} / LEDGERLY");Text(if(review!=null)"Everything look right?" else heading,style=MaterialTheme.typography.headlineMedium)}
        item{ErrorCard(vm.error)}
        if(review!=null){item{Tile{fields.filter{it.type!="password"}.forEach{f->val value=values[f.key]?:f.default;if(value.isNotBlank())DetailLine(f.label,when{f.type.startsWith("money")->rupees(review!!.n(f.key));f.type=="choice"->f.options.find{it.first==value}?.second?:value;else->value})};if(p.type=="entry"&&review!!.s("loan_id").isNotBlank())DetailLine("Loan project",vm.data.rows("projects").find{it.s("id")==review!!.s("project_id")}?.s("name")?:"Company-wide")}}
            item{Text(if(p.type=="entry"&&vm.user.s("role")=="accountant")"This entry will be sent to an administrator for approval. Balances change after approval." else "Your name, date and changes will be recorded in the activity log.",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            item{BusyButton(if(p.type=="entry"&&vm.user.s("role")=="accountant")"Submit for approval" else "Confirm & save",vm.busy,{submit(review!!)},Modifier.fillMaxWidth())}
            item{TextButton({review=null;vm.clearError()},enabled=!vm.busy,modifier=Modifier.fillMaxWidth()){Text("Back to editing")}}
        } else {
            if(p.type=="loan"||p.type=="terms")item{Text("Interest terms are recorded for this loan. Interest is entered explicitly with each repayment. Add an opening balance or borrowing entry after creating the loan.",fontSize=12.sp,lineHeight=19.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            if(p.type=="reverse")item{Text("The original stays in your audit history. This creates an opposite entry; add a replacement afterward if needed.",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            if(p.type=="entry")item{Text(when(values["kind"]?:p.kind){"receipt"->"Settles existing customer dues. Use Customer advance for money received before invoicing.";"opening_loan"->"Records an existing loan without adding cash to your accounts.";"invoice"->"Records income owed by the customer. Record a receipt separately when paid.";"repayment"->"Split the payment into principal, interest and fees. The loan’s lender and project are assigned automatically.";else->"Choose the date, project and account carefully. Entries retain their original history."},fontSize=12.sp,lineHeight=19.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            items(fields,key={it.key}){f->NativeField(f,values[f.key]?:f.default,!vm.busy){value->values[f.key]=value;vm.clearError()}}
            item{BusyButton(if(p.type=="password")"Update password" else "Review details",vm.busy,{try{val body=prepare();if(p.type=="password")submit(body)else review=body;vm.clearError()}catch(e:Exception){vm.validationError(e.message?:"Check your entries.")}},Modifier.fillMaxWidth())}
            item{TextButton({vm.closePanel()},enabled=!vm.busy,modifier=Modifier.fillMaxWidth()){Text("Cancel")}}
        }
    }
}

@Composable fun NativeField(f:Field,value:String,enabled:Boolean,onChange:(String)->Unit){val context=LocalContext.current;var visible by remember{mutableStateOf(false)};Column(verticalArrangement=Arrangement.spacedBy(5.dp)){when(f.type){
    "choice"->ChoiceField(f.label+if(f.required)" *" else "",value,f.options,enabled,onChange)
    "multi"->{Text(f.label,fontSize=13.sp,fontWeight=FontWeight.Medium);f.options.forEach{(id,name)->val selected=value.split(',').filter{it.isNotEmpty()}.toSet();Row(verticalAlignment=Alignment.CenterVertically){Checkbox(id in selected,{checked->onChange((if(checked)selected+id else selected-id).joinToString(","))},enabled=enabled);Text(name,fontSize=13.sp)}}}
    "date"->{fun showPicker(){val d=runCatching{LocalDate.parse(value)}.getOrDefault(LocalDate.now());DatePickerDialog(context,{_,y,m,day->onChange(LocalDate.of(y,m+1,day).toString())},d.year,d.monthValue-1,d.dayOfMonth).apply{if(!f.future)datePicker.maxDate=System.currentTimeMillis()}.show()};OutlinedButton({showPicker()},Modifier.fillMaxWidth().heightIn(min=56.dp),enabled=enabled,shape=RoundedCornerShape(14.dp)){Column(Modifier.weight(1f)){Text(f.label+if(f.required)" *" else "",fontSize=10.sp,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(value.ifBlank{"Choose date"},fontSize=14.sp)};Icon(Icons.Rounded.CalendarMonth,null)};if(!f.required&&value.isNotBlank())TextButton({onChange("")},enabled=enabled){Text("Clear date",fontSize=11.sp)}}
    else->OutlinedTextField(value,onChange,Modifier.fillMaxWidth(),enabled=enabled,label={Text(f.label+if(f.required)" *" else "",fontSize=13.sp)},singleLine=f.type!="multiline",minLines=if(f.type=="multiline")3 else 1,shape=RoundedCornerShape(14.dp),visualTransformation=if(f.type=="password"&&!visible)PasswordVisualTransformation() else VisualTransformation.None,keyboardOptions=KeyboardOptions(keyboardType=when{f.type.startsWith("money")||f.type=="decimal"->KeyboardType.Decimal;f.type=="email"->KeyboardType.Email;f.type=="password"->KeyboardType.Password;else->KeyboardType.Text}),trailingIcon=if(f.type=="password"){{IconButton({visible=!visible}){Icon(if(visible)Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,if(visible)"Hide password" else "Show password")}}}else null)
};if(f.hint.isNotBlank())Text(f.hint,fontSize=11.sp,lineHeight=17.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}}

@Composable fun Details(vm:WorkspaceModel,p:Panel){val r=p.record?:JSONObject();val title=when(p.type){"entryDetail"->entryKinds[r.s("kind")]?:title(r.s("kind"));"loanDetail","masterDetail"->r.s("name");"auditDetail"->"Change details";else->"Review request"};val upload=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)vm.upload(p.id,uri)};var downloadPath by remember{mutableStateOf("")};val download=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->if(uri!=null)vm.export(uri,downloadPath)}
    LazyColumn(Modifier.fillMaxWidth(),contentPadding=PaddingValues(22.dp,0.dp,22.dp,32.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
        item{Eyebrow("DETAILS / LEDGERLY");Text(title,style=MaterialTheme.typography.headlineMedium);ErrorCard(vm.error)}
        when(p.type){
            "entryDetail"->{item{Text(rupees(r.n("amount")),fontSize=36.sp,fontWeight=FontWeight.SemiBold);Badge(title(r.s("kind")))};item{Tile{listOf("Date" to r.s("date"),"Project" to r.s("project","Company-wide"),"Partner" to r.s("party"),"Account" to r.s("account"),"Category" to r.s("category"),"Reference" to r.s("reference"),"Recorded by" to r.s("actor"),"Notes" to r.s("note")).filter{it.second.isNotBlank()}.forEach{DetailLine(it.first,it.second)};if(r.s("kind")=="repayment"){HorizontalDivider();listOf("principal","interest","fees").forEach{DetailLine(title(it),rupees(r.n(it)))}}};if(r.s("reversed_by").isNotBlank())item{Badge("Reversed — original preserved",MaterialTheme.colorScheme.error)}
                item{SectionTitle("Attachments");if(vm.attachments.isEmpty())Text("No attachments",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                items(vm.attachments,key={it.s("id")}){a->OutlinedButton({downloadPath="/attachments/${a.s("id")}";download.launch(a.s("name"))},Modifier.fillMaxWidth(),enabled=!vm.busy){Icon(Icons.Rounded.FileDownload,null);Spacer(Modifier.width(8.dp));Text(a.s("name"),Modifier.weight(1f))}}
                if(vm.canWrite)item{OutlinedButton({upload.launch(arrayOf("application/pdf","image/png","image/jpeg"))},Modifier.fillMaxWidth(),enabled=!vm.busy){Icon(Icons.Rounded.AttachFile,null);Text("Add attachment · up to 5 MB")}}
                if(vm.isAdmin&&r.s("reverses").isBlank()&&r.s("reversed_by").isBlank())item{TextButton({vm.open(Panel("reverse",p.id))},Modifier.fillMaxWidth(),enabled=!vm.busy){Text("Reverse / correct entry",color=MaterialTheme.colorScheme.error)}}
            }
            "loanDetail"->{val t=r.obj("current_terms");item{Text(rupees(r.n("balance")),fontSize=36.sp,fontWeight=FontWeight.SemiBold);Text("Principal outstanding · ${vm.asOf}",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)};item{Tile{DetailLine("Rate","${t.s("rate","0")}% ${t.s("period")}");DetailLine("Method",title(t.s("method")));DetailLine("Payment frequency",title(t.s("schedule")));DetailLine("Start date",r.s("start_date"));DetailLine("Maturity",r.s("due_date","Not set"))}};if(vm.canWrite){item{BusyButton("Record repayment",vm.busy,{vm.open(Panel("entry",p.id,kind="repayment"))},Modifier.fillMaxWidth())};item{Row{TextButton({vm.open(Panel("entry",p.id,kind="drawdown"))},Modifier.weight(1f)){Text("Add borrowing")};TextButton({vm.open(Panel("terms",p.id,record=t))},Modifier.weight(1f)){Text("Change terms")}}};item{SectionTitle("Terms history")};items(r.rows("terms"),key={it.s("id")}){t0->Tile{Text("${t0.s("rate")}% ${t0.s("period")} · ${title(t0.s("method"))}",fontWeight=FontWeight.Medium);Text("Effective ${t0.s("effective_date")}\n${t0.s("reason")}",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}};item{Text("Interest is confirmed with each repayment. This balance excludes automatic accrued interest.",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)};items(vm.data.rows("entries").filter{it.s("loan_id")==p.id}){e->EntryRow(e){vm.open(Panel("entryDetail",e.s("id"),record=e))}}}
            "masterDetail"->{item{Tile{val fields=when(p.kind){"projects"->listOf("location","budget","income","expense","profit");"parties"->listOf("kind","contact","receivable","payable","advances");"users"->listOf("email","role","active");else->listOf("kind","balance")};fields.forEach{k->DetailLine(title(k),if(k in listOf("budget","income","expense","profit","receivable","payable","advances","balance"))rupees(r.n(k))else r.s(k).ifBlank{"—"})}};if((p.kind=="users"&&vm.isAdmin)||(p.kind!="users"&&vm.canWrite))item{BusyButton("Edit ${if(p.kind=="users")"account & access" else "details"}",vm.busy,{vm.open(Panel(p.kind,p.id,record=r))},Modifier.fillMaxWidth())};if(p.kind=="projects"||p.kind=="parties"){item{SectionTitle("Recent transactions")};items(vm.data.rows("entries").filter{it.s(if(p.kind=="projects")"project_id" else "party_id")==p.id}){e->EntryRow(e){vm.open(Panel("entryDetail",e.s("id"),record=e))}}}}
            "auditDetail"->{item{Tile{DetailLine("Changed by",r.s("actor","System"));DetailLine("Action",title(r.s("action")));DetailLine("Recorded at",r.s("created_at"));DetailLine("Reason",r.s("reason","—"))}};listOf("Before" to "before_json","After" to "after_json").forEach{(label,key)->item{Tile{SectionTitle(label);SelectionContainer{Text(runCatching{JSONObject(r.s(key)).toString(2)}.getOrDefault("No values"),fontSize=11.sp,fontFamily=androidx.compose.ui.text.font.FontFamily.Monospace)}}}}}
            "approvalDetail"->{val b=runCatching{JSONObject(r.s("payload"))}.getOrDefault(JSONObject());item{Tile{Badge(title(r.s("status")));Text(rupees(b.n("amount")),style=MaterialTheme.typography.headlineMedium);DetailLine("Entry",entryKinds[b.s("kind")]?:b.s("kind"));DetailLine("Date",b.s("date"));DetailLine("Submitted by",r.s("actor"));DetailLine("Project",vm.data.rows("projects").find{it.s("id")==b.s("project_id")}?.s("name")?:"Company-wide");DetailLine("Partner",vm.data.rows("parties").find{it.s("id")==b.s("party_id")}?.s("name")?:"—");DetailLine("Account",vm.data.rows("accounts").find{it.s("id")==b.s("account_id")}?.s("name")?:"—");if(b.s("kind")=="repayment")listOf("principal","interest","fees").forEach{DetailLine(title(it),rupees(b.n(it)))};DetailLine("Notes",b.s("note","—"));if(r.s("reason").isNotBlank())DetailLine("Review note",r.s("reason"))}};if(vm.isAdmin&&r.s("status")=="pending"&&r.s("submitted_by")!=vm.user.s("id")){item{BusyButton("Approve entry",vm.busy,{vm.open(Panel("review",p.id,kind="approve"))},Modifier.fillMaxWidth())};item{TextButton({vm.open(Panel("review",p.id,kind="reject"))},Modifier.fillMaxWidth()){Text("Reject with reason",color=MaterialTheme.colorScheme.error)}}}}
        }
        item{TextButton({vm.closePanel()},enabled=!vm.busy,modifier=Modifier.fillMaxWidth()){Text("Close")}}
    }
}
