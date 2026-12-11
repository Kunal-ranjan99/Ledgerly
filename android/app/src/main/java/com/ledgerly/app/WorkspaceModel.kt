package com.ledgerly.app

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.net.URLEncoder

data class Panel(val type: String, val id: String = "", val kind: String = "", val record: JSONObject? = null)
class WorkspaceModel(application: Application): AndroidViewModel(application) {
    val api = Api(application)
    var session by mutableStateOf<JSONObject?>(null); private set
    var data by mutableStateOf(JSONObject()); private set
    var users by mutableStateOf<List<JSONObject>>(emptyList()); private set
    var organisation by mutableStateOf(""); private set
    var asOf by mutableStateOf(today()); private set
    var page by mutableStateOf("home")
    var panel by mutableStateOf<Panel?>(null)
    var busy by mutableStateOf(false); private set
    var booting by mutableStateOf(true); private set
    var error by mutableStateOf(""); private set
    var notice by mutableStateOf("")
    var attachments by mutableStateOf<List<JSONObject>>(emptyList()); private set
    val draft = mutableStateMapOf<String,String>()
    var draftInitialised=false
    var reviewDraft by mutableStateOf<JSONObject?>(null)
    var lastDraftPayload=""
    var draftRequestKey=java.util.UUID.randomUUID().toString()
    private val prefs = application.getSharedPreferences("native-settings",0)
    var dark by mutableStateOf(prefs.getBoolean("dark",false)); private set
    val user get() = session?.obj("user") ?: JSONObject()
    val canWrite get() = user.s("role") in listOf("owner","admin","accountant")
    val isAdmin get() = user.s("role") in listOf("owner","admin")
    init { if(api.hasSession()) perform { restore() } else booting=false }
    fun clearError() { error="" }
    private fun perform(block: suspend () -> Unit) {
        if(busy) return
        busy=true;error=""
        viewModelScope.launch {
            try { block() }
            catch(e: Exception) {
                if(e is ApiFailure && e.status==401) { api.clear();session=null;data=JSONObject();panel=null;resetDraft() }
                error=e.message ?: "Something went wrong. Try again."
            } finally {busy=false;booting=false}
        }
    }
    private suspend fun restore() {
        session=api.request("/session") as JSONObject;api.csrf=session!!.s("csrf")
        val organisations=session!!.rows("organisations")
        if(organisations.none { it.s("id")==organisation }) organisation=organisations.firstOrNull()?.s("id").orEmpty()
        loadState()
    }
    private suspend fun loadState() {
        if(organisation.isEmpty())return
        data=api.request("/state?org=${encode(organisation)}&asof=$asOf") as JSONObject
        session=session?.put("user",data.obj("user"))?.put("organisations",data.optJSONArray("organisations"))
        if(page=="users" && isAdmin)users=(api.request("/users") as JSONArray).objects()
    }
    fun signIn(email: String,password: String) = perform {
        require(email.contains('@')&&password.isNotEmpty()) { "Enter your email and password." }
        val login=api.request("/login","POST",JSONObject().put("email",email.trim()).put("password",password)) as JSONObject
        api.csrf=login.s("csrf");restore()
    }
    fun refresh() = perform { if(session==null)restore() else loadState() }
    fun syncQuietly() { if(!busy && panel==null && session!=null) perform { loadState() } }
    fun selectOrganisation(id:String) {if(busy)return;organisation=id;page="home";panel=null;refresh()}
    fun selectDate(date:String) {if(busy)return;asOf=date;refresh()}
    fun navigate(target:String) {if(busy)return;page=target;panel=null;error="";if(target=="users")perform {users=(api.request("/users") as JSONArray).objects()} }
    fun open(value:Panel) {if(!busy){resetDraft();panel=value;error="";attachments=emptyList();if(value.type=="entryDetail")perform {attachments=(api.request("/entries/${value.id}/attachments") as JSONArray).objects()}}}
    private fun resetDraft(){draft.clear();draftInitialised=false;reviewDraft=null;lastDraftPayload="";draftRequestKey=java.util.UUID.randomUUID().toString()}
    fun closePanel(){if(!busy){panel=null;error="";resetDraft()}}
    fun toggleTheme(){dark=!dark;prefs.edit().putBoolean("dark",dark).apply()}
    fun changeServer(value:String) {try{api.setOrigin(value);session=null;data=JSONObject();panel=null;error=""}catch(e:Exception){error=e.message.orEmpty()}}
    fun logout() = perform {try{api.request("/logout","POST",JSONObject())}finally{api.clear();session=null;data=JSONObject();panel=null;page="home"}}
    fun save(path:String,body:JSONObject,method:String="POST") = perform {
        val result=api.request(path,method,body) as JSONObject
        panel=null;resetDraft()
        if(path=="/password" || (path.startsWith("/users/") && path.substringAfterLast('/')==user.s("id"))) {api.clear();session=null;data=JSONObject();notice="Account updated. Sign in again.";return@perform}
        if(path=="/organisations")restore() else loadState()
        notice=if(result.s("status")=="pending")"Submitted for approval. Balances are unchanged." else "Saved successfully"
    }
    fun validationError(message:String){error=message}
    fun upload(entry:String,uri:Uri) = perform {
        val resolver=getApplication<Application>().contentResolver
        val bytes=withContext(Dispatchers.IO){resolver.openInputStream(uri)?.use { input->val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192);while(out.size()<=5*1024*1024){val read=input.read(buffer);if(read<0)break;out.write(buffer,0,read)};out.toByteArray() } ?: throw IllegalArgumentException("Unable to read attachment.")}
        require(bytes.size<=5*1024*1024){"Choose a file smaller than 5 MB."}
        var name="Attachment"
        resolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst())name=it.getString(0) }
        api.request("/entries/$entry/attachments","POST",JSONObject().put("name",name).put("data",Base64.encodeToString(bytes,Base64.NO_WRAP)))
        attachments=(api.request("/entries/$entry/attachments") as JSONArray).objects();notice="Attachment saved"
    }
    fun export(uri:Uri,path:String) = perform {
        val bytes=api.download(path)
        withContext(Dispatchers.IO){getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IllegalArgumentException("Cannot save to this location.")}
        notice="File saved"
    }
    fun exportReport(uri:Uri) = perform {
        val balance=data.obj("balance");val name=data.rows("organisations").find{it.s("id")==organisation}?.s("name").orEmpty();val date=asOf
        withContext(Dispatchers.IO){
            val pdf=android.graphics.pdf.PdfDocument()
            try{
                val page=pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595,842,1).create());val canvas=page.canvas
                val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);paint.color=android.graphics.Color.rgb(23,63,54);paint.textSize=30f;paint.typeface=android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD)
                canvas.drawText("ledgerly.",40f,58f,paint);paint.textSize=14f;canvas.drawText(name.take(65),40f,88f,paint);paint.textSize=11f;paint.typeface=android.graphics.Typeface.DEFAULT;canvas.drawText("Financial report | As of $date | INR",40f,110f,paint)
                var y=148f
                fun row(label:String,key:String,bold:Boolean=false){paint.textSize=12f;paint.typeface=if(bold)android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT;canvas.drawText(label,40f,y,paint);paint.textAlign=android.graphics.Paint.Align.RIGHT;canvas.drawText(rupees(balance.n(key)),555f,y,paint);paint.textAlign=android.graphics.Paint.Align.LEFT;y+=25f}
                fun section(label:String){paint.textSize=14f;paint.typeface=android.graphics.Typeface.DEFAULT_BOLD;canvas.drawText(label,40f,y,paint);y+=30f}
                section("PROFIT & LOSS");row("Recorded income","income");row("Operating expenses","expense");row("Interest","interest");row("Fees","fees");row("Net profit / loss","profit",true);y+=15f
                section("BALANCE SHEET");row("Cash & bank","cash");row("Customer receivables","receivable");row("Total assets","assets",true);y+=10f;row("Loan principal","loans");row("Supplier payables","payable");row("Customer advances","advances");row("Total liabilities","liabilities",true);y+=10f;row("Owner capital","capital");row("Retained profit / loss","profit");row("Total equity","equity",true)
                paint.textSize=9f;paint.typeface=android.graphics.Typeface.DEFAULT;canvas.drawText("Posted records only. Excludes taxes, fixed assets and unposted accrued interest.",40f,790f,paint)
                pdf.finishPage(page);getApplication<Application>().contentResolver.openOutputStream(uri)?.use{pdf.writeTo(it)}?:throw IllegalArgumentException("Cannot save to this location.")
            }finally{pdf.close()}
        }
        notice="Report saved as PDF"
    }
}
fun encode(s:String):String=URLEncoder.encode(s,"UTF-8")
