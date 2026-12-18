package co.starlette.crm

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

private val ink=Color(0xFF252344); private val muted=Color(0xFF85839B); private val violet=Color(0xFF7561E8); private val lavender=Color(0xFFEDE9FF); private val canvas=Color(0xFFF7F6FC)
data class User(val id:String,val name:String,val role:String,val pass:String,val active:Boolean=true)
private fun hash(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString(""){"%02x".format(it)}
private fun load(c:Context):List<User>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("users","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);User(o.getString("id"),o.getString("name"),o.getString("role"),o.getString("pass"),o.optBoolean("active",true))}}
private fun save(c:Context,u:List<User>){val a=JSONArray();u.forEach{a.put(JSONObject().put("id",it.id).put("name",it.name).put("role",it.role).put("pass",it.pass).put("active",it.active))};c.getSharedPreferences("crm",0).edit().putString("users",a.toString()).apply()}

class MainActivity:ComponentActivity(){override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.statusBarColor=android.graphics.Color.rgb(247,246,252);window.navigationBarColor=android.graphics.Color.rgb(247,246,252);window.decorView.systemUiVisibility=0x2000 or 0x10;setContent{MaterialTheme(colorScheme=lightColorScheme(primary=violet,background=canvas,surface=Color.White,onSurface=ink)){App(this)}}}}
@Composable private fun App(c:Context){
 var all by remember{mutableStateOf(load(c))};var logged by remember{mutableStateOf<User?>(null)};var err by remember{mutableStateOf("")}
 if(all.isEmpty()) Auth("Create Master Admin","Create the first administrator account","Create Admin",true,err){n,i,p->if(n.isBlank()||i.isBlank()||p.length<8)err="Enter name, ID and password (minimum 8 characters)." else{val u=User(i.trim(),n.trim(),"Admin",hash(p));all=listOf(u);save(c,all);logged=u;err=""}}
 else if(logged==null) Auth("STARLETTE CRM","Login with credentials provided by Admin","Login",false,err){_,i,p->val u=all.firstOrNull{it.id.equals(i.trim(),true)&&it.pass==hash(p)&&it.active};if(u==null)err="Invalid ID/password or inactive account." else{logged=u;err=""}}
 else if(logged!!.role=="Admin") Admin(c,logged!!,all,{all=it;save(c,it)},{logged=null})
 else Column(Modifier.fillMaxSize().background(canvas).padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){Text("STARLETTE",fontSize=25.sp,fontWeight=FontWeight.Bold,color=ink);Text(logged!!.role+" Panel",fontSize=22.sp,color=violet);Text("This panel will be developed after Admin Panel.",color=muted);Button(onClick={logged=null}){Text("Logout")}}
}
@Composable private fun Auth(title:String,sub:String,button:String,setup:Boolean,error:String,submit:(String,String,String)->Unit){
 var name by remember{mutableStateOf("")};var id by remember{mutableStateOf("")};var pw by remember{mutableStateOf("")}
 Column(Modifier.fillMaxSize().background(canvas).padding(24.dp),verticalArrangement=Arrangement.Center){
 Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(violet,Color(0xFFAA8AF5)))),contentAlignment=Alignment.Center){Text("S",color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Bold)};Spacer(Modifier.width(12.dp));Column{Text("STARLETTE",fontWeight=FontWeight.ExtraBold,fontSize=20.sp,color=ink);Text("CALL CENTER WORKSPACE",fontSize=9.sp,color=muted)}}
 Spacer(Modifier.height(32.dp));Text(title,fontSize=26.sp,fontWeight=FontWeight.Bold,color=ink);Text(sub,color=muted,fontSize=13.sp)
 if(setup){Spacer(Modifier.height(12.dp));OutlinedTextField(name,{name=it},label={Text("Admin name")},modifier=Modifier.fillMaxWidth(),singleLine=true)}
 Spacer(Modifier.height(12.dp));OutlinedTextField(id,{id=it},label={Text("Login ID")},modifier=Modifier.fillMaxWidth(),singleLine=true)
 Spacer(Modifier.height(10.dp));OutlinedTextField(pw,{pw=it},label={Text("Password")},modifier=Modifier.fillMaxWidth(),singleLine=true,visualTransformation=PasswordVisualTransformation())
 if(error.isNotBlank())Text(error,color=Color.Red,fontSize=12.sp);Spacer(Modifier.height(18.dp));Button(onClick={submit(name,id,pw)},modifier=Modifier.fillMaxWidth().height(52.dp)){Text(button)}
 }
}
@Composable private fun Admin(c:Context,me:User,users:List<User>,change:(List<User>)->Unit,logout:()->Unit){
 var tab by remember{mutableStateOf("Dashboard")};var add by remember{mutableStateOf(false)};var notice by remember{mutableStateOf("")}
 Scaffold(containerColor=canvas,bottomBar={NavigationBar(containerColor=Color.White){listOf("Dashboard","Team","Projects","Reports").forEach{NavigationBarItem(selected=tab==it,onClick={tab=it},icon={Icon(when(it){"Dashboard"->Icons.Default.Dashboard;"Team"->Icons.Default.Groups;"Projects"->Icons.Default.FolderOpen;else->Icons.Default.Assessment},null)},label={Text(it,fontSize=10.sp)})}}}){pad->
 LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
 item{Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("STARLETTE CRM",fontWeight=FontWeight.ExtraBold,color=ink,fontSize=18.sp);Text("ADMIN WORKSPACE",color=violet,fontSize=10.sp)};TextButton(onClick=logout){Text("Logout")}}}
 item{Text("Hello, "+me.name+" 👋",fontSize=25.sp,fontWeight=FontWeight.Bold,color=ink);Text("Manage people, projects and performance",color=muted,fontSize=12.sp)}
 if(tab=="Dashboard"){
 item{Surface(color=violet,shape=RoundedCornerShape(22.dp)){Column(Modifier.fillMaxWidth().padding(20.dp)){Text("SHINE LIKE THE STARS",color=Color.White.copy(.8f),fontSize=10.sp);Text("Your team. Your projects. Your control.",color=Color.White,fontSize=21.sp,fontWeight=FontWeight.Bold)} }}
 item{Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Stat("Team members",users.size.toString(),Modifier.weight(1f));Stat("Active accounts",users.count{it.active}.toString(),Modifier.weight(1f))}}
 item{Tile("Add Team Lead / Caller","Create login ID and password",Icons.Default.PersonAdd){add=true}}
 item{Tile("Manage Team","View and activate/deactivate accounts",Icons.Default.Groups){tab="Team"}}
 item{Tile("Projects","Client and campaign management",Icons.Default.FolderOpen){tab="Projects"}}
 item{Tile("Reports & Excel","Performance and export centre",Icons.Default.Assessment){tab="Reports"}}
 }else if(tab=="Team"){
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Team accounts",fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.weight(1f));Button(onClick={add=true}){Text("+ Add")}}}
 items(users){u->Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Row(Modifier.fillMaxWidth().padding(13.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(u.name,fontWeight=FontWeight.SemiBold,color=ink);Text(u.role+" • ID: "+u.id,fontSize=11.sp,color=muted)};Switch(checked=u.active,onCheckedChange={v->change(users.map{if(it.id==u.id)it.copy(active=v)else it})})}}}
 }else if(tab=="Projects"){item{Tile("Project setup","Coming next: clients, campaigns and lead allocation",Icons.Default.FolderOpen){}}}
 else{item{Tile("Performance reports","Coming after team and project workflows. Excel export will be included.",Icons.Default.Assessment){}}}
 }
 }
 if(add)AddDialog({add=false}){n,r,i,p->if(users.any{it.id.equals(i,true)})notice="Login ID already exists." else{change(users+User(i,n,r,hash(p)));notice="Account created. Share ID: "+i+" and the password securely.";add=false}}
 if(notice.isNotBlank())AlertDialog(onDismissRequest={notice=""},title={Text("Account status")},text={Text(notice)},confirmButton={TextButton(onClick={notice=""}){Text("OK")}})
}
@Composable private fun AddDialog(close:()->Unit,create:(String,String,String,String)->Unit){
 var n by remember{mutableStateOf("")};var r by remember{mutableStateOf("Caller")};var i by remember{mutableStateOf("")};var p by remember{mutableStateOf("")}
 AlertDialog(onDismissRequest=close,title={Text("Create account")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
 OutlinedTextField(n,{n=it},label={Text("Full name")},singleLine=true)
 Row{FilterChip(r=="Team Lead",{r="Team Lead"},label={Text("Team Lead")});Spacer(Modifier.width(8.dp));FilterChip(r=="Caller",{r="Caller"},label={Text("Caller")})}
 OutlinedTextField(i,{i=it},label={Text("Login ID")},singleLine=true);OutlinedTextField(p,{p=it},label={Text("Temporary password (8+ chars)")},singleLine=true,visualTransformation=PasswordVisualTransformation())
 }},confirmButton={Button(onClick={if(n.isNotBlank()&&i.isNotBlank()&&p.length>=8)create(n.trim(),r,i.trim(),p)}){Text("Create")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}
@Composable private fun Stat(label:String,value:String,mod:Modifier){Surface(modifier=mod,color=Color.White,shape=RoundedCornerShape(17.dp)){Column(Modifier.padding(15.dp)){Text(value,fontSize=26.sp,fontWeight=FontWeight.Bold,color=ink);Text(label,fontSize=11.sp,color=muted)}}}
@Composable private fun Tile(title:String,desc:String,icon:androidx.compose.ui.graphics.vector.ImageVector,click:()->Unit){Surface(color=Color.White,shape=RoundedCornerShape(17.dp),modifier=Modifier.fillMaxWidth().clickable{click()}){Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Icon(icon,null,tint=violet);Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(title,fontWeight=FontWeight.SemiBold,color=ink);Text(desc,fontSize=11.sp,color=muted)};Icon(Icons.Default.ChevronRight,null,tint=muted)}}}
