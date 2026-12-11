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
                if(e is ApiFailure && e.status==401) { api.clear();session=null;data=JSONObject();panel=null }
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
    fun selectOrganisation(id:String) {organisation=id;page="home";panel=null;refresh()}
    fun selectDate(date:String) {asOf=date;refresh()}
    fun navigate(target:String) {page=target;panel=null;error="";if(target=="users")perform {users=(api.request("/users") as JSONArray).objects()} }
    fun open(value:Panel) {if(!busy){panel=value;error="";attachments=emptyList();if(value.type=="entryDetail")perform {attachments=(api.request("/entries/${value.id}/attachments") as JSONArray).objects()}}}
    fun closePanel(){if(!busy){panel=null;error=""}}
    fun toggleTheme(){dark=!dark;prefs.edit().putBoolean("dark",dark).apply()}
    fun changeServer(value:String) {try{api.setOrigin(value);session=null;data=JSONObject();panel=null;error=""}catch(e:Exception){error=e.message.orEmpty()}}
    fun logout() = perform {try{api.request("/logout","POST",JSONObject())}finally{api.clear();session=null;data=JSONObject();panel=null;page="home"}}
    fun save(path:String,body:JSONObject,method:String="POST") = perform {
        val result=api.request(path,method,body) as JSONObject
        panel=null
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
}
fun encode(s:String):String=URLEncoder.encode(s,"UTF-8")
