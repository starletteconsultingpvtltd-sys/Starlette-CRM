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
data class User(val id:String,val name:String,val role:String,val pass:String,val active:Boolean=true,val permissions:Set<String> = emptySet())
data class Project(val name:String,val client:String,val status:String="Active",val leadId:String="")
data class Assignment(val userId:String,val leadId:String,val projectName:String)
private fun loadProjects(c:Context):List<Project>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("projects","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);Project(o.getString("name"),o.optString("client"),o.optString("status","Active"),o.optString("leadId",""))}}
private fun saveProjects(c:Context,p:List<Project>){val a=JSONArray();p.forEach{a.put(JSONObject().put("name",it.name).put("client",it.client).put("status",it.status).put("leadId",it.leadId))};c.getSharedPreferences("crm",0).edit().putString("projects",a.toString()).apply()}
private fun loadAssignments(c:Context):List<Assignment>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("assignments","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);Assignment(o.getString("userId"),o.getString("leadId"),o.getString("projectName"))}}
private fun saveAssignments(c:Context,a:List<Assignment>){val j=JSONArray();a.forEach{j.put(JSONObject().put("userId",it.userId).put("leadId",it.leadId).put("projectName",it.projectName))};c.getSharedPreferences("crm",0).edit().putString("assignments",j.toString()).apply()}
private fun hash(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString(""){"%02x".format(it)}
private fun load(c:Context):List<User>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("users","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);User(o.getString("id"),o.getString("name"),o.getString("role"),o.getString("pass"),o.optBoolean("active",true),run { val p=o.optJSONArray("permissions")?:JSONArray(); (0 until p.length()).map{p.getString(it)}.toSet() })}}
private fun save(c:Context,u:List<User>){val a=JSONArray();u.forEach{a.put(JSONObject().put("id",it.id).put("name",it.name).put("role",it.role).put("pass",it.pass).put("active",it.active).put("permissions",JSONArray(it.permissions.toList())))};c.getSharedPreferences("crm",0).edit().putString("users",a.toString()).apply()}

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
 var tab by remember{mutableStateOf("Dashboard")};var add by remember{mutableStateOf(false)};var notice by remember{mutableStateOf("")};var selected by remember{mutableStateOf<User?>(null)}
 var projects by remember{mutableStateOf(loadProjects(c))};var assignments by remember{mutableStateOf(loadAssignments(c))};var showProject by remember{mutableStateOf(false)};var resetTarget by remember{mutableStateOf<User?>(null)};var removeTarget by remember{mutableStateOf<User?>(null)};var callerTarget by remember{mutableStateOf<User?>(null)};var projectTarget by remember{mutableStateOf<Project?>(null)}
 Scaffold(containerColor=canvas,bottomBar={NavigationBar(containerColor=Color.White){listOf("Dashboard","Team","Projects","Reports").forEach{NavigationBarItem(selected=tab==it,onClick={tab=it},icon={Icon(when(it){"Dashboard"->Icons.Default.Dashboard;"Team"->Icons.Default.Groups;"Projects"->Icons.Default.FolderOpen;else->Icons.Default.Assessment},null)},label={Text(it,fontSize=10.sp)})}}}){pad->
 LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
 item{Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("STARLETTE CRM",fontWeight=FontWeight.ExtraBold,color=ink,fontSize=18.sp);Text("ADMIN WORKSPACE",color=violet,fontSize=10.sp)};TextButton(onClick=logout){Text("Logout")}}}
 item{Text("Hello, "+me.name+" 👋",fontSize=25.sp,fontWeight=FontWeight.Bold,color=ink);Text("Manage people, projects and performance",color=muted,fontSize=12.sp)}
 when(tab){
 "Dashboard"->{
 item{Surface(color=violet,shape=RoundedCornerShape(22.dp)){Column(Modifier.fillMaxWidth().padding(20.dp)){Text("SHINE LIKE THE STARS",color=Color.White.copy(.8f),fontSize=10.sp);Text("Your team. Your projects. Your control.",color=Color.White,fontSize=21.sp,fontWeight=FontWeight.Bold)}}}
 item{Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Stat("Team members",users.size.toString(),Modifier.weight(1f));Stat("Active accounts",users.count{it.active}.toString(),Modifier.weight(1f))}}
 item{Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Stat("Team Leads",users.count{it.role=="Team Lead"}.toString(),Modifier.weight(1f));Stat("Projects",projects.size.toString(),Modifier.weight(1f))}}
 item{Tile("Add Team Lead / Caller","Create login ID and password",Icons.Default.PersonAdd){add=true}}
 item{Tile("Manage Team & Permissions","Activate accounts and control Team Lead access",Icons.Default.Groups){tab="Team"}}
 item{Tile("Create Projects","Set up clients and campaigns",Icons.Default.FolderOpen){tab="Projects"}}
 item{Tile("Reports & Excel","Performance reports will activate with calling data",Icons.Default.Assessment){tab="Reports"}}
 }
 "Team"->{
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Team accounts",fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.weight(1f));Button(onClick={add=true}){Text("+ Add")}}}
 items(users){u->Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Column(Modifier.fillMaxWidth().padding(13.dp)){Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(u.name,fontWeight=FontWeight.SemiBold,color=ink);Text(u.role+" • ID: "+u.id,fontSize=11.sp,color=muted);if(u.role=="Team Lead"){val names=projects.filter{it.leadId==u.id}.joinToString{it.name};Text(if(names.isBlank())"No projects assigned" else "Projects: "+names,fontSize=10.sp,color=violet)}else if(u.role=="Caller"){val a=assignments.firstOrNull{it.userId==u.id};Text(if(a==null)"Not assigned" else "Team Lead: "+(users.firstOrNull{it.id==a.leadId}?.name?:a.leadId)+" • "+a.projectName,fontSize=10.sp,color=violet)}};Switch(checked=u.active,onCheckedChange={v->change(users.map{if(it.id==u.id)it.copy(active=v)else it})})}
 Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){if(u.role=="Caller")TextButton(onClick={callerTarget=u}){Text("Assign")};TextButton(onClick={resetTarget=u}){Text("Reset password")};if(u.role=="Team Lead")TextButton(onClick={selected=u}){Text("Permissions")};if(u.role!="Admin"&&u.id!=me.id)TextButton(onClick={removeTarget=u}){Text("Remove",color=Color(0xFFD45B68))}}
 }}}
 }
 "Projects"->{
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Projects & clients",fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.weight(1f));Button(onClick={showProject=true}){Text("+ New project")}}}
 if(projects.isEmpty())item{Text("No projects yet. Create your first client campaign.",color=muted)}
 items(projects){p->Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(p.name,fontWeight=FontWeight.SemiBold,color=ink);Text(p.client+" • "+p.status,fontSize=12.sp,color=muted);val leadName=users.firstOrNull{it.id==p.leadId}?.name;Text(if(leadName==null)"No Team Lead assigned" else "Team Lead: "+leadName,fontSize=11.sp,color=violet)};TextButton(onClick={projectTarget=p}){Text("Assign lead")};TextButton(onClick={projects=projects.filterNot{it.name==p.name};saveProjects(c,projects);assignments=assignments.filterNot{it.projectName==p.name};saveAssignments(c,assignments)}){Text("Remove",color=Color(0xFFD45B68))}}}}
 }
 "Reports"->{item{Tile("Performance reports","Reports and Excel export will be connected after attendance and call outcome tracking are implemented.",Icons.Default.Assessment){}}}
 }
 }
 }
 if(add)AddDialog({add=false}){n,r,i,p->if(users.any{it.id.equals(i,true)})notice="Login ID already exists." else{change(users+User(i,n,r,hash(p)));notice="Account created on this device. Share credentials securely.";add=false}}
 if(showProject)ProjectDialog({showProject=false}){name,client->if(projects.any{it.name.equals(name,true)})notice="Project already exists." else{projects=projects+Project(name,client);saveProjects(c,projects);showProject=false}}
 if(projectTarget!=null)AssignProjectDialog(projectTarget!!,users,{projectTarget=null}){leadId->projects=projects.map{if(it.name==projectTarget!!.name)it.copy(leadId=leadId)else it};saveProjects(c,projects);projectTarget=null;notice="Project assigned to Team Lead."}
 if(callerTarget!=null)AssignCallerDialog(callerTarget!!,users,projects,assignments.firstOrNull{it.userId==callerTarget!!.id},{callerTarget=null}){a->assignments=assignments.filterNot{it.userId==a.userId}+a;saveAssignments(c,assignments);callerTarget=null;notice="Caller assigned to Team Lead and project."}
 if(selected!=null)PermissionDialog(selected!!,{selected=null}){perms->change(users.map{if(it.id==selected!!.id)it.copy(permissions=perms)else it});selected=null;notice="Team Lead permissions saved on this device."}
 if(resetTarget!=null)ResetPasswordDialog(resetTarget!!,{resetTarget=null}){pw->change(users.map{if(it.id==resetTarget!!.id)it.copy(pass=hash(pw))else it});resetTarget=null;notice="Password reset on this device. Share the new password securely."}
 if(removeTarget!=null)AlertDialog(onDismissRequest={removeTarget=null},title={Text("Remove account?")},text={Text("This will remove ${removeTarget!!.name} from this device. They will no longer be able to log in here.")},confirmButton={TextButton(onClick={change(users.filterNot{it.id==removeTarget!!.id});removeTarget=null;notice="Account removed from this device."}){Text("Remove",color=Color(0xFFD45B68))}},dismissButton={TextButton(onClick={removeTarget=null}){Text("Cancel")}})
 if(notice.isNotBlank())AlertDialog(onDismissRequest={notice=""},title={Text("Admin status")},text={Text(notice)},confirmButton={TextButton(onClick={notice=""}){Text("OK")}})
}
@Composable private fun ProjectDialog(close:()->Unit,create:(String,String)->Unit){
 var name by remember{mutableStateOf("")};var client by remember{mutableStateOf("")}
 AlertDialog(onDismissRequest=close,title={Text("New project")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(name,{name=it},label={Text("Project / campaign name")},singleLine=true);OutlinedTextField(client,{client=it},label={Text("Client name")},singleLine=true)}},confirmButton={Button(enabled=name.isNotBlank()&&client.isNotBlank(),onClick={create(name.trim(),client.trim())}){Text("Save project")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}
private val permissionOptions=listOf("View team performance","Assign leads","Reassign leads","View follow-ups","Set caller targets","Export Excel reports","View project data")
@Composable private fun PermissionDialog(user:User,close:()->Unit,save:(Set<String>)->Unit){
 var selected by remember{mutableStateOf(user.permissions)}
 AlertDialog(onDismissRequest=close,title={Text("Permissions • "+user.name)},text={Column{Text("Only enabled permissions will be available to this Team Lead.",fontSize=12.sp,color=muted);Spacer(Modifier.height(8.dp));permissionOptions.forEach{p->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=p in selected,onCheckedChange={v->selected=if(v)selected+p else selected-p});Text(p,fontSize=13.sp)}}}},confirmButton={Button(onClick={save(selected)}){Text("Save permissions")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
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

@Composable private fun ResetPasswordDialog(user:User,close:()->Unit,save:(String)->Unit){var pw by remember{mutableStateOf("")};AlertDialog(onDismissRequest=close,title={Text("Reset password • "+user.name)},text={OutlinedTextField(pw,{pw=it},label={Text("New password (8+ characters)")},singleLine=true,visualTransformation=PasswordVisualTransformation())},confirmButton={Button(enabled=pw.length>=8,onClick={save(pw)}){Text("Update password")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})}


@Composable
private fun AssignProjectDialog(
    project: Project,
    users: List<User>,
    close: () -> Unit,
    save: (String) -> Unit
) {
    val leads = users.filter { it.role == "Team Lead" && it.active }
    var chosen by remember { mutableStateOf(project.leadId) }
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = close,
        title = { Text("Assign project • " + project.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select the Team Lead responsible for this project.", fontSize = 12.sp, color = muted)
                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val currentName = leads.firstOrNull { it.id == chosen }?.name ?: "Select Team Lead"
                        Text(currentName)
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        leads.forEach { lead ->
                            DropdownMenuItem(
                                text = { Text(lead.name + " • " + lead.id) },
                                onClick = {
                                    chosen = lead.id
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                if (leads.isEmpty()) {
                    Text("Create an active Team Lead account first.", color = Color.Red, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = chosen.isNotBlank() && leads.any { it.id == chosen },
                onClick = { save(chosen) }
            ) { Text("Save assignment") }
        },
        dismissButton = {
            TextButton(onClick = close) { Text("Cancel") }
        }
    )
}

@Composable
private fun AssignCallerDialog(
    user: User,
    users: List<User>,
    projects: List<Project>,
    current: Assignment?,
    close: () -> Unit,
    save: (Assignment) -> Unit
) {
    val leads = users.filter { it.role == "Team Lead" && it.active }
    var leadId by remember { mutableStateOf(current?.leadId ?: "") }
    var projectName by remember { mutableStateOf(current?.projectName ?: "") }
    var leadExpanded by remember { mutableStateOf(false) }
    var projectExpanded by remember { mutableStateOf(false) }
    val availableProjects = projects.filter { it.leadId == leadId }

    LaunchedEffect(leadId) {
        if (availableProjects.none { it.name == projectName }) projectName = ""
    }

    AlertDialog(
        onDismissRequest = close,
        title = { Text("Assign caller • " + user.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Choose the Team Lead and one of their assigned projects.", fontSize = 12.sp, color = muted)
                Box {
                    OutlinedButton(
                        onClick = { leadExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(leads.firstOrNull { it.id == leadId }?.name ?: "Select Team Lead")
                    }
                    DropdownMenu(expanded = leadExpanded, onDismissRequest = { leadExpanded = false }) {
                        leads.forEach { lead ->
                            DropdownMenuItem(
                                text = { Text(lead.name) },
                                onClick = {
                                    leadId = lead.id
                                    leadExpanded = false
                                }
                            )
                        }
                    }
                }
                Box {
                    OutlinedButton(
                        onClick = { projectExpanded = true },
                        enabled = availableProjects.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (projectName.isBlank()) "Select Project" else projectName)
                    }
                    DropdownMenu(expanded = projectExpanded, onDismissRequest = { projectExpanded = false }) {
                        availableProjects.forEach { project ->
                            DropdownMenuItem(
                                text = { Text(project.name) },
                                onClick = {
                                    projectName = project.name
                                    projectExpanded = false
                                }
                            )
                        }
                    }
                }
                if (leads.isEmpty()) {
                    Text("Create an active Team Lead first.", color = Color.Red, fontSize = 12.sp)
                } else if (leadId.isNotBlank() && availableProjects.isEmpty()) {
                    Text("Assign a project to this Team Lead first.", color = muted, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = leadId.isNotBlank() && projectName.isNotBlank(),
                onClick = { save(Assignment(user.id, leadId, projectName)) }
            ) { Text("Save assignment") }
        },
        dismissButton = {
            TextButton(onClick = close) { Text("Cancel") }
        }
    )
}
