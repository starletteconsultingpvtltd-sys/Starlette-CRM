package co.starlette.crm

import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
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
data class User(val id:String,val name:String,val role:String,val pass:String,val active:Boolean=true,val permissions:Set<String> = emptySet(),val target:Int=0)
data class Project(val name:String,val client:String,val status:String="Active",val leadId:String="")
data class Team(val id:String,val name:String,val leadId:String,val projectName:String)
data class Assignment(val userId:String,val leadId:String,val projectName:String,val teamId:String="")
data class CrmLead(val id:String,val name:String,val phone:String,val projectName:String,val notes:String="",val status:String="New",val assignedTo:String="",val callbackAt:String="",val convertedAt:String="")
data class TeamLeadWorkspace(val projects:List<Project>,val teams:List<Team>,val assignments:List<Assignment>,val callers:List<User>,val leads:List<CrmLead>)
data class TeamNotice(val id:String,val title:String,val message:String,val createdAt:String,val audience:String="All")
data class AuditEntry(val id:String,val action:String,val createdAt:String)
data class AttendanceEntry(val userId:String,val name:String,val role:String,val date:String,val checkIn:Long,val checkOut:Long=0L,val breakStart:Long=0L,val breakMs:Long=0L)
private fun attendanceDate():String=java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.getDefault()).format(java.util.Date())
private fun loadAttendance(c:Context):List<AttendanceEntry>{
    val a=JSONArray(c.getSharedPreferences("crm",0).getString("attendance","[]"))
    return (0 until a.length()).map{val o=a.getJSONObject(it);AttendanceEntry(o.getString("userId"),o.getString("name"),o.getString("role"),o.getString("date"),o.optLong("checkIn"),o.optLong("checkOut"),o.optLong("breakStart"),o.optLong("breakMs"))}
}
private fun saveAttendance(c:Context,rows:List<AttendanceEntry>){
    val a=JSONArray();rows.takeLast(1500).forEach{a.put(JSONObject().put("userId",it.userId).put("name",it.name).put("role",it.role).put("date",it.date).put("checkIn",it.checkIn).put("checkOut",it.checkOut).put("breakStart",it.breakStart).put("breakMs",it.breakMs))}
    c.getSharedPreferences("crm",0).edit().putString("attendance",a.toString()).apply();AdminCloudBackupScheduler.schedule(c)
}
private fun attendanceAction(c:Context,u:User,action:String){
    val rows=loadAttendance(c).toMutableList();val today=attendanceDate();val now=System.currentTimeMillis()
    val index=rows.indexOfLast{it.userId==u.id&&it.date==today}
    if(action=="checkin"&&index<0)rows.add(AttendanceEntry(u.id,u.name,u.role,today,now))
    else if(index>=0){
        val old=rows[index]
        rows[index]=when(action){
            "checkout"->old.copy(checkOut=now,breakMs=old.breakMs+(if(old.breakStart>0L)now-old.breakStart else 0L),breakStart=0L)
            "break_start"->if(old.checkOut==0L&&old.breakStart==0L)old.copy(breakStart=now)else old
            "break_end"->if(old.breakStart>0L)old.copy(breakMs=old.breakMs+(now-old.breakStart),breakStart=0L)else old
            else->old
        }
    }
    saveAttendance(c,rows)
}
private fun attendanceClock(value:Long):String=if(value<=0L)"—" else java.text.SimpleDateFormat("hh:mm a",java.util.Locale.getDefault()).format(java.util.Date(value))
private fun attendanceDuration(ms:Long):String{val mins=(ms.coerceAtLeast(0L)/60000L);return "${mins/60}h ${mins%60}m"}
private fun loadProjects(c:Context):List<Project>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("projects","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);Project(o.getString("name"),o.optString("client"),o.optString("status","Active"),o.optString("leadId",""))}}
private fun saveProjects(c:Context,p:List<Project>){val a=JSONArray();p.forEach{a.put(JSONObject().put("name",it.name).put("client",it.client).put("status",it.status).put("leadId",it.leadId))};c.getSharedPreferences("crm",0).edit().putString("projects",a.toString()).apply();AdminCloudBackupScheduler.schedule(c)}
private fun loadAssignments(c:Context):List<Assignment>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("assignments","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);Assignment(o.getString("userId"),o.getString("leadId"),o.getString("projectName"),o.optString("teamId",""))}}
private fun saveAssignments(c:Context,a:List<Assignment>){val j=JSONArray();a.forEach{j.put(JSONObject().put("userId",it.userId).put("leadId",it.leadId).put("projectName",it.projectName).put("teamId",it.teamId))};c.getSharedPreferences("crm",0).edit().putString("assignments",j.toString()).apply();AdminCloudBackupScheduler.schedule(c)}
private fun loadTeams(c:Context):List<Team>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("teams","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);Team(o.getString("id"),o.getString("name"),o.getString("leadId"),o.getString("projectName"))}}
private fun saveTeams(c:Context,rows:List<Team>){val a=JSONArray();rows.forEach{a.put(JSONObject().put("id",it.id).put("name",it.name).put("leadId",it.leadId).put("projectName",it.projectName))};c.getSharedPreferences("crm",0).edit().putString("teams",a.toString()).apply();AdminCloudBackupScheduler.schedule(c)}
private fun loadAudit(c:Context):List<AuditEntry>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("audit","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);AuditEntry(o.getString("id"),o.getString("action"),o.optString("createdAt"))}}
private fun saveAudit(c:Context,entries:List<AuditEntry>){val a=JSONArray();entries.take(200).forEach{a.put(JSONObject().put("id",it.id).put("action",it.action).put("createdAt",it.createdAt))};c.getSharedPreferences("crm",0).edit().putString("audit",a.toString()).apply();AdminCloudBackupScheduler.schedule(c)}
private fun loadNotices(c:Context):List<TeamNotice>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("notices","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);TeamNotice(o.getString("id"),o.getString("title"),o.getString("message"),o.optString("createdAt"),o.optString("audience","All"))}}
private fun saveNotices(c:Context,notices:List<TeamNotice>){val a=JSONArray();notices.forEach{a.put(JSONObject().put("id",it.id).put("title",it.title).put("message",it.message).put("createdAt",it.createdAt).put("audience",it.audience))};c.getSharedPreferences("crm",0).edit().putString("notices",a.toString()).apply();AdminCloudBackupScheduler.schedule(c)}
private fun loadLeads(c:Context):List<CrmLead>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("leads","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);CrmLead(o.getString("id"),o.getString("name"),o.optString("phone"),o.getString("projectName"),o.optString("notes"),o.optString("status","New"),o.optString("assignedTo"),o.optString("callbackAt"),o.optString("convertedAt"))}}
private fun saveLeads(c:Context,leads:List<CrmLead>){val a=JSONArray();leads.forEach{a.put(JSONObject().put("id",it.id).put("name",it.name).put("phone",it.phone).put("projectName",it.projectName).put("notes",it.notes).put("status",it.status).put("assignedTo",it.assignedTo).put("callbackAt",it.callbackAt).put("convertedAt",it.convertedAt))};c.getSharedPreferences("crm",0).edit().putString("leads",a.toString()).apply();AdminCloudBackupScheduler.schedule(c)}
private fun createBackupJson(c:Context):String {
    val prefs=c.getSharedPreferences("crm",0)
    val keys=listOf("users","projects","assignments","leads","notices","audit","attendance","teams")
    val backup=JSONObject().put("app","STARLETTE_CRM").put("version",1).put("createdAt",System.currentTimeMillis())
    keys.forEach { key -> backup.put(key,JSONArray(prefs.getString(key,"[]"))) }
    return backup.toString(2)
}
private object AdminCloudBackupScheduler {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    // Serialize cloud writes so an older snapshot cannot finish after and overwrite a newer one.
    private val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var pending: Runnable? = null

    fun syncNow(context: Context, onResult: (String?, String?) -> Unit) {
        val app = context.applicationContext
        executor.execute {
            val snapshot = createBackupJson(app)
            val backupError = SupabaseAuth.uploadAdminSnapshot(app, snapshot)
            val (summary, importError) = SupabaseAuth.importLegacySnapshot(app, snapshot)
            val error = importError ?: backupError
            android.os.Handler(android.os.Looper.getMainLooper()).post { onResult(summary, error) }
        }
    }

    fun schedule(context: Context) {
        val app = context.applicationContext
        val session = app.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
        if (session.getString("crm_role", "") != "Admin") return
        pending?.let { handler.removeCallbacks(it) }
        val task = Runnable {
            if (app.getSharedPreferences("supabase_session", Context.MODE_PRIVATE).getString("crm_role", "") == "Admin") {
                executor.execute {
                    val snapshot = createBackupJson(app)
                    val backupError = SupabaseAuth.uploadAdminSnapshot(app, snapshot)
                    if (backupError != null) {
                        android.util.Log.w("STARLETTE_CRM", "Automatic cloud backup failed: $backupError")
                    }
                    val (summary, importError) = SupabaseAuth.importLegacySnapshot(app, snapshot)
                    if (importError != null) {
                        android.util.Log.w("STARLETTE_CRM", "Automatic CRM data sync failed: $importError")
                    } else {
                        android.util.Log.i("STARLETTE_CRM", "Automatic CRM data sync complete: $summary")
                    }
                }
            }
        }
        pending = task
        handler.postDelayed(task, 1800L)
    }
}

private fun restoreBackupJson(c:Context,raw:String):Boolean {
    return try {
        val backup=JSONObject(raw)
        if(backup.optString("app")!="STARLETTE_CRM" || backup.optInt("version")!=1) return false
        val keys=listOf("users","projects","assignments","leads","notices","audit")
        if(keys.any { backup.opt(it) !is JSONArray }) return false
        val attendance=backup.optJSONArray("attendance") ?: JSONArray()
        val teams=backup.optJSONArray("teams") ?: JSONArray()
        if((0 until attendance.length()).any { index ->
            val item=attendance.optJSONObject(index) ?: return@any true
            item.opt("userId") !is String || item.opt("name") !is String ||
            item.opt("role") !is String || item.opt("date") !is String ||
            item.opt("checkIn") !is Number || item.opt("checkOut") !is Number ||
            item.opt("breakStart") !is Number || item.opt("breakMs") !is Number ||
            item.optString("userId").isBlank() || item.optString("name").isBlank() ||
            item.optString("role") !in setOf("Admin","Team Lead","Caller") ||
            !item.optString("date").matches(Regex("\\d{4}-\\d{2}-\\d{2}")) ||
            item.optLong("checkIn")<=0L || item.optLong("checkOut")<0L ||
            item.optLong("breakStart")<0L || item.optLong("breakMs")<0L
        }) return false
        val users=backup.getJSONArray("users")
        val projects=backup.getJSONArray("projects")
        val assignments=backup.getJSONArray("assignments")
        val leads=backup.getJSONArray("leads")
        val notices=backup.getJSONArray("notices")
        val audit=backup.getJSONArray("audit")
        fun requiredStrings(array:JSONArray,vararg fields:String):Boolean {
            return (0 until array.length()).all { index ->
                val item=array.optJSONObject(index) ?: return@all false
                fields.all { field -> item.opt(field) is String }
            }
        }
        if(!requiredStrings(users,"id","name","role","pass")) return false
        if(!requiredStrings(projects,"name","client","status","leadId")) return false
        if(!requiredStrings(assignments,"userId","leadId","projectName")) return false
        if((0 until assignments.length()).any { index ->
            val item=assignments.getJSONObject(index)
            item.has("teamId") && item.opt("teamId") !is String
        }) return false
        if(!requiredStrings(leads,"id","name","phone","projectName","notes","status","assignedTo","callbackAt","convertedAt")) return false
        if(!requiredStrings(notices,"id","title","message","createdAt")) return false
        if(!requiredStrings(audit,"id","action","createdAt")) return false
        if(!requiredStrings(teams,"id","name","leadId","projectName")) return false
        val userIds=(0 until users.length()).map { users.getJSONObject(it).getString("id") }
        val leadIds=(0 until leads.length()).map { leads.getJSONObject(it).getString("id") }
        val projectNames=(0 until projects.length()).map { projects.getJSONObject(it).getString("name").trim().lowercase() }
        val teamIds=(0 until teams.length()).map { teams.getJSONObject(it).getString("id") }
        if(teamIds.any { it.isBlank() } || teamIds.distinct().size!=teamIds.size) return false
        if(userIds.any{it.isBlank()} || userIds.distinct().size!=userIds.size) return false
        if(leadIds.any{it.isBlank()} || leadIds.distinct().size!=leadIds.size) return false
        if(projectNames.any{it.isBlank()} || projectNames.distinct().size!=projectNames.size) return false
        if(users.length()==0 || (0 until users.length()).none { users.getJSONObject(it).optString("role")=="Admin" }) return false
        val validRoles=setOf("Admin","Team Lead","Caller")
        if((0 until users.length()).any { index ->
            val user=users.getJSONObject(index)
            user.optString("name").isBlank() || user.optString("pass").isBlank() ||
            user.optString("role") !in validRoles ||
            (user.has("active") && user.opt("active") !is Boolean) ||
            (user.has("target") && user.opt("target") !is Number) ||
            (user.has("permissions") && user.opt("permissions") !is JSONArray)
        }) return false
        if((0 until leads.length()).any { leads.getJSONObject(it).optString("status") !in setOf("New","Attempted","Connected","Not Connected","RNR","Call Busy","Follow-up","Schedule Call Back","Interested","Not Interested","Converted","Invalid") }) return false
        if((0 until projects.length()).any { projects.getJSONObject(it).optString("name").isBlank() || projects.getJSONObject(it).optString("status").isBlank() }) return false
        if((0 until assignments.length()).any { index ->
            val item=assignments.getJSONObject(index)
            item.optString("userId").isBlank() || item.optString("leadId").isBlank() || item.optString("projectName").isBlank()
        }) return false
        val usersById=(0 until users.length()).associate { index ->
            val item=users.getJSONObject(index)
            item.getString("id") to item
        }
        val projectsByName=(0 until projects.length()).associate { index ->
            val item=projects.getJSONObject(index)
            item.getString("name").trim().lowercase() to item
        }
        val teamsById=(0 until teams.length()).associate { index ->
            val item=teams.getJSONObject(index)
            item.getString("id") to item
        }
        if((0 until teams.length()).any { index ->
            val team=teams.getJSONObject(index)
            val lead=usersById[team.optString("leadId")]
            val project=projectsByName[team.optString("projectName").trim().lowercase()]
            team.optString("name").isBlank() || lead?.optString("role")!="Team Lead" ||
            project==null || project.optString("leadId")!=team.optString("leadId")
        }) return false
        if((0 until projects.length()).any { index ->
            val project=projects.getJSONObject(index)
            val owner=project.optString("leadId")
            owner.isNotBlank() && usersById[owner]?.optString("role")!="Team Lead"
        }) return false
        if((0 until leads.length()).any { index ->
            val lead=leads.getJSONObject(index)
            val projectName=lead.optString("projectName").trim().lowercase()
            val callerId=lead.optString("assignedTo")
            !projectsByName.containsKey(projectName) ||
            (callerId.isNotBlank() && usersById[callerId]?.optString("role")!="Caller")
        }) return false
        if((0 until assignments.length()).any { index ->
            val assignment=assignments.getJSONObject(index)
            val caller=usersById[assignment.optString("userId")]
            val teamLead=usersById[assignment.optString("leadId")]
            val projectName=assignment.optString("projectName").trim().lowercase()
            val project=projectsByName[projectName]
            val teamId=assignment.optString("teamId")
            val team=if(teamId.isBlank()) null else teamsById[teamId]
            caller?.optString("role")!="Caller" || teamLead?.optString("role")!="Team Lead" ||
            project==null || project.optString("leadId")!=assignment.optString("leadId") ||
            (teamId.isNotBlank() && (team==null || team.optString("projectName").trim().lowercase()!=projectName || team.optString("leadId")!=assignment.optString("leadId")))
        }) return false
        val editor=c.getSharedPreferences("crm",0).edit()
        keys.forEach { editor.putString(it,backup.getJSONArray(it).toString()) }
        editor.putString("attendance",attendance.toString())
        editor.putString("teams",teams.toString())
        editor.commit()
    } catch (_:Exception) { false }
}
private fun hash(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString(""){"%02x".format(it)}
private fun loginLockoutRemaining(c:Context):Long {
    val until=c.getSharedPreferences("auth_security",0).getLong("lockout_until",0L)
    return (until-System.currentTimeMillis()).coerceAtLeast(0L)
}
private fun registerFailedLogin(c:Context):Int {
    val prefs=c.getSharedPreferences("auth_security",0)
    val attempts=prefs.getInt("failed_attempts",0)+1
    return if(attempts>=5) {
        prefs.edit().putInt("failed_attempts",0).putLong("lockout_until",System.currentTimeMillis()+60_000L).apply()
        60
    } else {
        prefs.edit().putInt("failed_attempts",attempts).apply()
        5-attempts
    }
}
private fun clearLoginFailures(c:Context) {
    c.getSharedPreferences("auth_security",0).edit().remove("failed_attempts").remove("lockout_until").apply()
}
private fun isCallbackOverdue(value:String):Boolean {
    val format=java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.ROOT).apply { isLenient=false }
    return try { val parsed=format.parse(value); parsed!=null && parsed.time<System.currentTimeMillis() } catch (_:Exception) { false }
}
private fun isValidCallbackDate(value:String):Boolean {
    if(!value.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return false
    val format=java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.ROOT).apply { isLenient=false }
    return try {
        val parsed=format.parse(value)
        parsed!=null && format.format(parsed)==value
    } catch (_:Exception) { false }
}
private fun isValidFutureCallback(date:String,time:String):Boolean {
    if(!isValidCallbackDate(date) || !time.matches(Regex("(?:[01]\\d|2[0-3]):[0-5]\\d"))) return false
    val format=java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.ROOT).apply { isLenient=false }
    return try { val value="$date $time"; val parsed=format.parse(value); parsed!=null && format.format(parsed)==value && parsed.time>System.currentTimeMillis() } catch (_:Exception) { false }
}
private fun withLeadStatus(lead:CrmLead,status:String,callbackAt:String):CrmLead {
    val convertedAt=if(status=="Converted" && lead.status!="Converted") java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.ROOT).format(java.util.Date()) else if(status=="Converted") lead.convertedAt else ""
    return lead.copy(status=status,callbackAt=callbackAt,convertedAt=convertedAt)
}
private fun currentMonthConversions(leads:List<CrmLead>):Int {
    val month=java.text.SimpleDateFormat("yyyy-MM",java.util.Locale.ROOT).format(java.util.Date())
    return leads.count{it.status=="Converted" && it.convertedAt.startsWith(month)}
}
private fun leadDuplicateKey(lead:CrmLead):String {
    val digits=lead.phone.filter { it.isDigit() }
    val phoneKey=if(digits.isNotBlank()) digits else lead.phone.trim().lowercase(java.util.Locale.ROOT)
    return phoneKey+"|"+lead.projectName.trim().lowercase(java.util.Locale.ROOT)
}
private fun csvCell(value:String):String = "\"" + value.replace("\"", "\"\"") + "\""
private fun buildLeadReportCsv(leads:List<CrmLead>,users:List<User>):String {
    val out=StringBuilder()
    out.append("Lead Name,Phone,Project,Status,Assigned Caller,Converted At,Notes\n")
    leads.forEach { lead ->
        val caller=users.firstOrNull { it.id==lead.assignedTo }?.name ?: lead.assignedTo
        out.append(listOf(lead.name,lead.phone,lead.projectName,lead.status,caller,lead.convertedAt,lead.notes).joinToString(","){csvCell(it)}).append("\n")
    }
    return out.toString()
}
private fun buildTeamDirectoryCsv(users:List<User>,projects:List<Project>,assignments:List<Assignment>):String {
    val out=StringBuilder("Name,Login ID,Role,Account Status,Monthly Target,Assigned Projects,Team Lead,Permissions\n")
    users.sortedWith(compareBy<User>{it.role}.thenBy{it.name}).forEach { user ->
        val userAssignments=assignments.filter{it.userId==user.id}
        val assignedProjects=when(user.role) {
            "Team Lead" -> projects.filter{it.leadId==user.id}.joinToString("; "){it.name}
            "Caller" -> userAssignments.joinToString("; "){it.projectName}
            else -> ""
        }
        val leadNames=userAssignments.mapNotNull{a->users.firstOrNull{it.id==a.leadId}?.name}.distinct().joinToString("; ")
        val values=listOf(user.name,user.id,user.role,if(user.active)"Active" else "Inactive",if(user.target>0)user.target.toString() else "",assignedProjects,leadNames,user.permissions.sorted().joinToString("; "))
        out.append(values.joinToString(","){csvCell(it)}).append("\n")
    }
    return out.toString()
}
private fun buildProjectPerformanceCsv(projects:List<Project>,leads:List<CrmLead>,users:List<User>):String {
    val out=StringBuilder("Project,Client,Status,Team Lead,Total Leads,Assigned Leads,Unassigned Leads,Converted Leads,Conversion Rate\n")
    projects.forEach { project ->
        val rows=leads.filter{it.projectName==project.name}
        val assigned=rows.count{it.assignedTo.isNotBlank()}
        val converted=rows.count{it.status=="Converted"}
        val rate=if(rows.isEmpty())0 else converted*100/rows.size
        val leadName=users.firstOrNull{it.id==project.leadId}?.name?:if(project.leadId.isBlank())"Unassigned" else project.leadId
        val values=listOf(project.name,project.client,project.status,leadName,rows.size.toString(),assigned.toString(),(rows.size-assigned).toString(),converted.toString(),"$rate%")
        out.append(values.joinToString(","){csvCell(it)}).append("\n")
    }
    return out.toString()
}
private fun buildLeadAllocationHealthCsv(projects:List<Project>,leads:List<CrmLead>,users:List<User>):String {
    val out=StringBuilder("Record Type,Project,Lead Name,Phone,Status,Assigned Caller,Project Total Leads,Assigned Leads,Unassigned Leads,Active Callers\n")
    projects.forEach { project ->
        val rows=leads.filter{it.projectName==project.name}
        val assigned=rows.count{it.assignedTo.isNotBlank()}
        val activeCallers=users.count{caller->caller.role=="Caller" && caller.active && rows.any{it.assignedTo==caller.id}}
        out.append(listOf("PROJECT SUMMARY",project.name,"","","","","${rows.size}",assigned.toString(),(rows.size-assigned).toString(),activeCallers.toString()).joinToString(","){csvCell(it)}).append("\n")
        rows.filter{lead->lead.assignedTo.isBlank() || users.firstOrNull{it.id==lead.assignedTo}?.let{!it.active || it.role!="Caller"}==true}.forEach { lead ->
            val caller=users.firstOrNull{it.id==lead.assignedTo}
            val issue=if(lead.assignedTo.isBlank()) "Unassigned" else if(caller==null) "Unknown account" else if(!caller.active) "Inactive caller" else "Invalid assignment"
            out.append(listOf(issue,project.name,lead.name,lead.phone,lead.status,caller?.name?:lead.assignedTo,rows.size.toString(),assigned.toString(),(rows.size-assigned).toString(),activeCallers.toString()).joinToString(","){csvCell(it)}).append("\n")
        }
    }
    return out.toString()
}
private fun buildSystemHealthIssues(users:List<User>,projects:List<Project>,assignments:List<Assignment>,leads:List<CrmLead>):List<String> {
    val issues=mutableListOf<String>()
    users.groupBy{it.id.trim().lowercase(java.util.Locale.ROOT)}.filter{it.key.isNotBlank()&&it.value.size>1}.forEach{(_,g)->issues.add("DUPLICATE LOGIN ID • ${g.first().id} • ${g.size} accounts")}
    projects.groupBy{it.name.trim().lowercase(java.util.Locale.ROOT)}.filter{it.key.isNotBlank()&&it.value.size>1}.forEach{(_,g)->issues.add("DUPLICATE PROJECT • ${g.first().name}")}
    val byId=users.associateBy{it.id}
    val projectNames=projects.map{it.name.trim().lowercase(java.util.Locale.ROOT)}.toSet()
    projects.filter{it.leadId.isNotBlank()&&byId[it.leadId]?.role!="Team Lead"}.forEach{issues.add("INVALID PROJECT OWNER • ${it.name} • ${it.leadId}")}
    projects.filter{it.status=="Active"&&it.leadId.isBlank()}.forEach{issues.add("ACTIVE PROJECT WITHOUT TEAM LEAD • ${it.name}")}
    leads.filter{it.projectName.trim().lowercase(java.util.Locale.ROOT) !in projectNames}.forEach{issues.add("LEAD HAS UNKNOWN PROJECT • ${it.name} • ${it.projectName}")}
    leads.filter{it.assignedTo.isNotBlank()&&byId[it.assignedTo]?.role!="Caller"}.forEach{issues.add("INVALID LEAD ASSIGNMENT • ${it.name} • ${it.assignedTo}")}
    leads.groupBy{leadDuplicateKey(it)}.filter{it.key.isNotBlank()&&it.value.size>1}.forEach{(_,g)->issues.add("POSSIBLE DUPLICATE LEADS • ${g.size} records • ${g.first().phone} • ${g.first().projectName}")}
    assignments.filter{byId[it.userId]?.role!="Caller"||byId[it.leadId]?.role!="Team Lead"||it.projectName.trim().lowercase(java.util.Locale.ROOT) !in projectNames}.forEach{issues.add("INVALID TEAM ASSIGNMENT • ${it.userId} • ${it.projectName}")}
    users.filter{it.target<0}.forEach{issues.add("NEGATIVE MONTHLY TARGET • ${it.name}")}
    return issues.distinct()
}
private fun buildSystemHealthCsv(issues:List<String>):String {
    val out=StringBuilder("Issue\n")
    issues.forEach{out.append(csvCell(it)).append("\n")}
    return out.toString()
}
private fun buildAccessReviewCsv(users:List<User>,projects:List<Project>,assignments:List<Assignment>):String {
    val out=StringBuilder("Name,Login ID,Role,Account Status,Monthly Target,Assigned Projects,Team Leads,Permissions\n")
    users.sortedWith(compareBy<User>{it.role}.thenBy{it.name}).forEach { user ->
        val userAssignments=assignments.filter{it.userId==user.id}
        val assignedProjects=when(user.role) {
            "Team Lead" -> projects.filter{it.leadId==user.id}.joinToString("; "){it.name}
            "Caller" -> userAssignments.map{it.projectName}.distinct().joinToString("; ")
            else -> ""
        }
        val teamLeads=userAssignments.mapNotNull{a->users.firstOrNull{it.id==a.leadId}?.name}.distinct().joinToString("; ")
        val values=listOf(user.name,user.id,user.role,if(user.active)"Active" else "Inactive",if(user.target>0)user.target.toString() else "",assignedProjects,teamLeads,user.permissions.sorted().joinToString("; "))
        out.append(values.joinToString(","){csvCell(it)}).append("\n")
    }
    return out.toString()
}
private fun buildActivityCsv(entries:List<AuditEntry>):String {
    val out=StringBuilder("Date,Activity\n")
    entries.forEach{entry->out.append(listOf(entry.createdAt,entry.action).joinToString(","){csvCell(it)}).append("\n")}
    return out.toString()
}
private fun buildCallbackScheduleCsv(leads:List<CrmLead>,users:List<User>):String {
    val out=StringBuilder("Lead Name,Phone,Project,Assigned Caller,Callback Date,Callback Time,Timing\n")
    leads.sortedBy{it.callbackAt}.forEach { lead ->
        val caller=users.firstOrNull { it.id==lead.assignedTo }?.name ?: if(lead.assignedTo.isBlank()) "Unassigned" else lead.assignedTo
        val timing=if(isCallbackOverdue(lead.callbackAt)) "Overdue" else if(lead.callbackAt.substringBefore(" ")==java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.getDefault()).format(java.util.Date())) "Today" else "Upcoming"
        val values=listOf(lead.name,lead.phone,lead.projectName,caller,lead.callbackAt.substringBefore(" "),lead.callbackAt.substringAfter(" ",""),timing)
        out.append(values.joinToString(","){csvCell(it)}).append("\n")
    }
    return out.toString()
}
private fun load(c:Context):List<User>{val a=JSONArray(c.getSharedPreferences("crm",0).getString("users","[]"));return (0 until a.length()).map{val o=a.getJSONObject(it);User(o.getString("id"),o.getString("name"),o.getString("role"),o.getString("pass"),o.optBoolean("active",true),run { val p=o.optJSONArray("permissions")?:JSONArray(); (0 until p.length()).map{p.getString(it)}.toSet() },o.optInt("target",0))}}
private fun save(c:Context,u:List<User>){val a=JSONArray();u.forEach{a.put(JSONObject().put("id",it.id).put("name",it.name).put("role",it.role).put("pass",it.pass).put("active",it.active).put("permissions",JSONArray(it.permissions.toList())).put("target",it.target))};c.getSharedPreferences("crm",0).edit().putString("users",a.toString()).apply();AdminCloudBackupScheduler.schedule(c)}

class MainActivity:ComponentActivity(){override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.statusBarColor=android.graphics.Color.rgb(247,246,252);window.navigationBarColor=android.graphics.Color.rgb(247,246,252);window.decorView.systemUiVisibility=0x2000 or 0x10;setContent{MaterialTheme(colorScheme=lightColorScheme(primary=violet,background=canvas,surface=Color.White,onSurface=ink)){App(this)}}}}
@Composable private fun App(c:Context){
    var all by remember { mutableStateOf(load(c)) }
    var logged by remember { mutableStateOf<User?>(null) }
    var err by remember { mutableStateOf("") }
    var signingIn by remember { mutableStateOf(false) }

    if(logged==null) {
        Auth("STARLETTE CRM","Secure Admin / Team Lead / Caller login using your registered email","Login",false,
            if(signingIn) "Connecting securely to STARLETTE CRM..." else err) { _, email, password ->
            if(signingIn) return@Auth
            if(email.isBlank() || !email.contains("@") || password.isBlank()) {
                err="Enter your registered email address and password."
            } else {
                signingIn=true
                err=""
                Thread {
                    val result=SupabaseAuth.signIn(c,email,password)
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        signingIn=false
                        val account=result.user
                        if(account==null) {
                            err=result.error ?: "Login failed. Please try again."
                        } else {
                            val existing=all.filterNot { it.id.equals(account.id,true) }
                            all= listOf(account)+existing
                            save(c,all)
                            attendanceAction(c,account,"checkin")
                            logged=account
                            err=""
                        }
                    }
                }.start()
            }
        }
    } else if(logged!!.role=="Admin") {
        Admin(c,logged!!,all,{updated->all=updated;save(c,updated);logged=updated.firstOrNull{it.id==logged?.id} ?: logged},{attendanceAction(c,logged!!,"checkout");logged=null;Thread{SupabaseAuth.signOut(c)}.start()})
    } else if(logged!!.role=="Team Lead") {
        TeamLeadPanel(c,logged!!,all,{updated->all=updated;save(c,updated);logged=updated.firstOrNull{it.id==logged?.id} ?: logged},{attendanceAction(c,logged!!,"checkout");logged=null;Thread{SupabaseAuth.signOut(c)}.start()})
    } else if(logged!!.role=="Caller") {
        CallerPanel(c,logged!!,all,{updated->all=updated;save(c,updated);logged=updated.firstOrNull{it.id==logged?.id} ?: logged},{attendanceAction(c,logged!!,"checkout");logged=null;Thread{SupabaseAuth.signOut(c)}.start()})
    } else {
        Column(Modifier.fillMaxSize().background(canvas).padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
            Text("STARLETTE",fontSize=25.sp,fontWeight=FontWeight.Bold,color=ink)
            Text(logged!!.role+" Panel",fontSize=22.sp,color=violet)
            Button(onClick={logged=null;Thread{SupabaseAuth.signOut(c)}.start()}) { Text("Logout") }
        }
    }
}
@Composable
private fun CallerPanel(c:Context,me:User,users:List<User>,updateUsers:(List<User>)->Unit,logout:()->Unit){
    var refresh by remember{mutableIntStateOf(0)}
    var callerSection by remember{mutableStateOf("Overview")}
    BackHandler(enabled=callerSection!="Overview"){callerSection="Overview"}
    var search by remember{mutableStateOf("")}
    var selectedLeadFilter by remember{mutableStateOf("All statuses")}
    var leadFilterExpanded by remember{mutableStateOf(false)}
    var selectedProjectFilter by remember{mutableStateOf("All projects")}
    var projectFilterExpanded by remember{mutableStateOf(false)}
    var callbackSearch by remember{mutableStateOf("")}
    var selectedCallbackTiming by remember{mutableStateOf("All dates")}
    var callbackTimingExpanded by remember{mutableStateOf(false)}
    var selectedStatusLead by remember{mutableStateOf<CrmLead?>(null)}
    var selectedNotesLead by remember{mutableStateOf<CrmLead?>(null)}
    var selectedCallerLeadIds by remember{mutableStateOf(setOf<String>())}
    var showCallerBulkStatus by remember{mutableStateOf(false)}
    var showPasswordChange by remember{mutableStateOf(false)}
    var callerPasswordSaving by remember{mutableStateOf(false)}
    var callerSyncNotice by remember{mutableStateOf("")}
    var callerRefreshing by remember{mutableStateOf(false)}
    fun refreshCallerCloud() {
        if (callerRefreshing) return
        callerRefreshing = true
        callerSyncNotice = "Refreshing assigned leads…"
        Thread {
            val (cloudLeads, error) = SupabaseAuth.downloadCallerAssignedLeads(c, me)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                callerRefreshing = false
                if (cloudLeads != null) {
                    val currentLeads = loadLeads(c)
                    val localCallerLeads = currentLeads.filter { it.assignedTo == me.id }
                    val cloudCallerIds = cloudLeads.map { it.id }.toSet()
                    // Cloud is authoritative for Caller assignment and lead state.
                    // Preserve other users' local leads, but replace this Caller's scope atomically.
                    val localOnly = currentLeads.filterNot { it.assignedTo == me.id }
                    val revokedCount = localCallerLeads.count { it.id !in cloudCallerIds }
                    saveLeads(c, localOnly + cloudLeads)
                    callerSyncNotice = "Cloud refreshed • ${cloudLeads.size} assigned • ${revokedCount} removed/reassigned"
                    refresh++
                } else {
                    callerSyncNotice = "Cloud refresh issue • ${error ?: "Please try again."}"
                }
            }
        }.start()
    }
    LaunchedEffect(me.id) { refreshCallerCloud() }
    // Caller workspaces are derived from the Caller’s assigned leads, not the
    // shared Admin assignment table (which stores Team Lead/team ownership locally).
    val leads=remember(refresh){loadLeads(c).filter{it.assignedTo==me.id}}
    val projectNames=leads.map{it.projectName}.toSet()
    // Project filters must work on a fresh Caller device even when Admin's local project cache is absent.
    val projects=remember(refresh){projectNames.sorted().map{Project(it,"")}}
    val filteredLeads=leads.filter{(selectedLeadFilter=="All statuses" || it.status==selectedLeadFilter) && (selectedProjectFilter=="All projects" || it.projectName==selectedProjectFilter)}
    val visibleLeads=filteredLeads.filter{it.name.contains(search.trim(),true)||it.phone.contains(search.trim(),true)||it.projectName.contains(search.trim(),true)}
    val priorityOrder=listOf("Follow-up","New","Attempted","Not Connected")
    val orderedVisibleLeads=visibleLeads.sortedBy{lead->priorityOrder.indexOf(lead.status).let{if(it<0)priorityOrder.size else it}}
    val selectedVisibleCallerLeads=visibleLeads.filter{it.id in selectedCallerLeadIds}
    val connected=leads.count{it.status in listOf("Connected","Interested","Converted")}
    val connectedRate=if(leads.isEmpty()) 0 else (connected*100/leads.size)
    val followUps=leads.count{it.status=="Follow-up"}
    val attempted=leads.count{it.status=="Attempted"}
    val notConnected=leads.count{it.status=="Not Connected"}
    val interested=leads.count{it.status=="Interested"}
    val notInterested=leads.count{it.status=="Not Interested"}
    val monthConverted=currentMonthConversions(leads)
    val monthlyTarget=me.target
    val targetProgress=if(monthlyTarget>0)(monthConverted*100/monthlyTarget).coerceAtMost(100) else 0
    val targetRemaining=(monthlyTarget-monthConverted).coerceAtLeast(0)
    val scheduledCallbacks=leads.filter{it.status=="Schedule Call Back" && it.callbackAt.isNotBlank()}.sortedBy{it.callbackAt}
    val todayCallbackDate=java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.getDefault()).format(java.util.Date())
    val overdueCallbacks=scheduledCallbacks.count{isCallbackOverdue(it.callbackAt)}
    val todayCallbacks=scheduledCallbacks.count{it.callbackAt.substringBefore(" ").trim()==todayCallbackDate && !isCallbackOverdue(it.callbackAt)}
    val upcomingCallbacks=scheduledCallbacks.count{it.callbackAt.substringBefore(" ").trim()>todayCallbackDate}
    val searchedCallbacks=scheduledCallbacks.filter{it.name.contains(callbackSearch.trim(),true)||it.phone.contains(callbackSearch.trim(),true)||it.projectName.contains(callbackSearch.trim(),true)}
    val visibleCallbacks=searchedCallbacks.filter{lead->when(selectedCallbackTiming){"Overdue"->isCallbackOverdue(lead.callbackAt);"Today"->lead.callbackAt.substringBefore(" ").trim()==todayCallbackDate && !isCallbackOverdue(lead.callbackAt);"Upcoming"->lead.callbackAt.substringBefore(" ").trim()>todayCallbackDate;else->true}}
    val notices=remember(refresh){loadNotices(c).filter{it.audience=="All"||it.audience=="Callers"}.asReversed()}
    Scaffold(containerColor=canvas,bottomBar={NavigationBar(containerColor=Color.White){listOf("Overview","Callbacks","Projects","My Leads","Updates").forEach{section->NavigationBarItem(selected=callerSection==section,onClick={callerSection=section},icon={Icon(when(section){"Overview"->Icons.Default.Dashboard;"Callbacks"->Icons.Default.Schedule;"Projects"->Icons.Default.FolderOpen;"My Leads"->Icons.Default.ContactPhone;else->Icons.Default.Campaign},null)},label={Text(section,fontSize=9.sp)})}}}){innerPadding->
    LazyColumn(Modifier.fillMaxSize().background(canvas).padding(innerPadding).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text("STARLETTE",fontSize=21.sp,fontWeight=FontWeight.ExtraBold,color=ink)
                    Text("CALLER WORKSPACE",fontSize=10.sp,color=violet,fontWeight=FontWeight.Bold)
                }
                TextButton(enabled=!callerRefreshing,onClick={refreshCallerCloud()}){Icon(Icons.Default.Refresh,null);Text(if(callerRefreshing)"Refreshing…" else "Refresh")}
                TextButton(onClick={showPasswordChange=true}){Text("Security")}
                TextButton(onClick=logout){Text("Logout")}
            }
            Spacer(Modifier.height(8.dp))
            Text("Hello, "+me.name+" 👋",fontSize=22.sp,fontWeight=FontWeight.Bold,color=ink)
            Text("Your assigned leads and daily work",fontSize=12.sp,color=muted)
            if(callerSyncNotice.isNotBlank()) Text(callerSyncNotice,fontSize=11.sp,color=if(callerSyncNotice.startsWith("Cloud sync complete")||callerSyncNotice.startsWith("Cloud synced")||callerSyncNotice.startsWith("Cloud refreshed"))Color(0xFF16834A) else Color(0xFFB45309))
            Spacer(Modifier.height(10.dp))
        }
        if(callerSection=="Overview"){
        item{AttendanceCard(c,me)}
        item{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Stat("Assigned leads",leads.size.toString(),Modifier.weight(1f))
                Stat("Connected",connected.toString(),Modifier.weight(1f))
            }
        }
        item{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Stat("Connect rate", "$connectedRate%", Modifier.weight(1f))
                Stat("Remaining", (leads.size-connected).coerceAtLeast(0).toString(), Modifier.weight(1f))
            }
        }
        item{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Stat("Follow-ups",followUps.toString(),Modifier.weight(1f))
                Stat("Converted",leads.count{it.status=="Converted"}.toString(),Modifier.weight(1f))
            }
        }
        item{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Stat("Attempted",attempted.toString(),Modifier.weight(1f))
                Stat("Not Connected",notConnected.toString(),Modifier.weight(1f))
            }
        }
        item{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Stat("Interested",interested.toString(),Modifier.weight(1f))
                Stat("Not Interested",notInterested.toString(),Modifier.weight(1f))
            }
        }
        item{
            Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){
                Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){Text("Monthly Conversion Target",fontWeight=FontWeight.Bold,color=ink,modifier=Modifier.weight(1f));Text(if(monthlyTarget>0) "$targetProgress%" else "Not set",fontWeight=FontWeight.Bold,color=violet)}
                    if(monthlyTarget>0){LinearProgressIndicator(progress={targetProgress/100f},modifier=Modifier.fillMaxWidth(),color=violet,trackColor=lavender);Text("$monthConverted converted this month • $targetRemaining remaining of $monthlyTarget",fontSize=12.sp,color=muted)}else Text("Your Team Lead has not assigned a monthly conversion target yet.",fontSize=12.sp,color=muted)
                    Button(onClick={val csv=buildLeadReportCsv(leads,users);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM - My Leads");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Share my leads CSV"))},modifier=Modifier.fillMaxWidth(),enabled=leads.isNotEmpty()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export My Assigned Leads CSV")}
                }
            }
        }
        }
        if(callerSection=="Callbacks"){
        item{
            Row(verticalAlignment=Alignment.CenterVertically){
                Text("Scheduled Callbacks",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink,modifier=Modifier.weight(1f))
                Surface(color=lavender,shape=RoundedCornerShape(20.dp)){Text(scheduledCallbacks.size.toString(),Modifier.padding(horizontal=10.dp, vertical=5.dp),fontSize=12.sp,color=violet,fontWeight=FontWeight.Bold)}
            }
        }
        item{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Stat("Overdue",overdueCallbacks.toString(),Modifier.weight(1f))
                Stat("Today",todayCallbacks.toString(),Modifier.weight(1f))
                Stat("Upcoming",upcomingCallbacks.toString(),Modifier.weight(1f))
            }
        }
        item{
            OutlinedTextField(value=callbackSearch,onValueChange={callbackSearch=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Search callback name, phone or project")},leadingIcon={Icon(Icons.Default.Search,null)})
            Box{
                OutlinedButton(onClick={callbackTimingExpanded=true},modifier=Modifier.fillMaxWidth()){
                    Text("Date: "+selectedCallbackTiming)
                    Icon(Icons.Default.ArrowDropDown,null)
                }
                DropdownMenu(expanded=callbackTimingExpanded,onDismissRequest={callbackTimingExpanded=false}){
                    listOf("All dates","Overdue","Today","Upcoming").forEach{option->DropdownMenuItem(text={Text(option)},onClick={selectedCallbackTiming=option;callbackTimingExpanded=false})}
                }
            }
            Text("Showing "+visibleCallbacks.size+" of "+scheduledCallbacks.size+" callbacks",fontSize=11.sp,color=muted)
            if(visibleCallbacks.isNotEmpty())OutlinedButton(onClick={
                val rows=visibleCallbacks.map{lead->listOf(lead.name,lead.phone,lead.projectName,lead.callbackAt,lead.status,lead.notes).joinToString(","){csvCell(it)}}
                val csv=(listOf("Lead Name,Phone,Project,Callback At,Status,Notes")+rows).joinToString("\n")
                val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM My Callback Schedule");putExtra(Intent.EXTRA_TEXT,csv)}
                c.startActivity(Intent.createChooser(send,"Export callback schedule CSV"))
            },modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Filtered Callback Schedule CSV")}
        }
        if(visibleCallbacks.isEmpty()) item{Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Text(if(scheduledCallbacks.isEmpty()) "No callbacks scheduled. Schedule a callback from any lead's status." else "No callbacks match your search or date filter.",Modifier.padding(14.dp),fontSize=12.sp,color=muted)}}
        items(visibleCallbacks,key={it.id}){callback->
            Surface(color=Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().clickable{selectedStatusLead=callback}){
                Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                        Text(callback.name,fontWeight=FontWeight.SemiBold,color=ink)
                        Text(callback.phone,fontSize=12.sp,color=muted)
                        Text(callback.callbackAt,fontSize=12.sp,color=violet,fontWeight=FontWeight.Bold)
                        Surface(color=when{isCallbackOverdue(callback.callbackAt)->Color(0xFFFFEEEE);callback.callbackAt.substringBefore(" ").trim()==todayCallbackDate->Color(0xFFFFF4DF);else->Color(0xFFEAF7EF)},shape=RoundedCornerShape(20.dp)){
                            Text(when{isCallbackOverdue(callback.callbackAt)->"OVERDUE";callback.callbackAt.substringBefore(" ").trim()==todayCallbackDate->"TODAY";else->"UPCOMING"},Modifier.padding(horizontal=9.dp,vertical=4.dp),fontSize=10.sp,fontWeight=FontWeight.Bold,color=ink)
                        }
                        Text(callback.projectName,fontSize=10.sp,color=muted)
                    }
                    Icon(Icons.Default.Schedule,null,tint=violet)
                }
            }
        }
        }
        if(callerSection=="Projects"){
        item{Text("My Projects",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)}
        if(projects.isEmpty()) item{Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Text("No projects assigned yet. Please contact your Team Lead.",Modifier.padding(14.dp),color=muted)}}
        items(projects){project->
            Surface(color=Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text(project.name,fontWeight=FontWeight.SemiBold,color=ink)
                    Text(project.client,fontSize=11.sp,color=muted)
                    Text(leads.count{it.projectName==project.name}.toString()+" leads assigned",fontSize=11.sp,color=violet)
                }
            }
        }
        }
        if(callerSection=="My Leads"){
        item{
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("My Leads",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)
                Text("Quick work queues",fontSize=11.sp,color=muted)
                val quickQueues=listOf("All statuses","New","Follow-up","Schedule Call Back","Attempted","Not Connected","Interested","Converted")
                Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                    quickQueues.chunked(3).forEach{queueRow->
                        Row(horizontalArrangement=Arrangement.spacedBy(6.dp),modifier=Modifier.fillMaxWidth()){
                            queueRow.forEach{status->
                                val count=if(status=="All statuses")leads.size else leads.count{it.status==status}
                                Surface(color=if(selectedLeadFilter==status)violet else Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.weight(1f).clickable{selectedLeadFilter=status}){
                                    Column(Modifier.padding(vertical=9.dp,horizontal=3.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(2.dp)){
                                        Text(when(status){"All statuses"->"All";"Schedule Call Back"->"Callbacks";"Not Connected"->"No answer";else->status},fontSize=9.sp,fontWeight=FontWeight.SemiBold,color=if(selectedLeadFilter==status)Color.White else ink,maxLines=1)
                                        Text(count.toString(),fontSize=12.sp,fontWeight=FontWeight.Bold,color=if(selectedLeadFilter==status)Color.White else violet)
                                    }
                                }
                            }
                            repeat(3-queueRow.size){Spacer(Modifier.weight(1f))}
                        }
                    }
                }
            }
        }
        item{
            OutlinedTextField(value=search,onValueChange={search=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Search name, phone or project")},leadingIcon={Icon(Icons.Default.Search,null)})
        }
        item{
            Box {
                OutlinedButton(onClick={leadFilterExpanded=true},modifier=Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FilterList,null)
                    Spacer(Modifier.width(8.dp))
                    Text("Status: $selectedLeadFilter")
                }
                DropdownMenu(expanded=leadFilterExpanded,onDismissRequest={leadFilterExpanded=false}) {
                    (listOf("All statuses","New","Attempted","Connected","Not Connected","RNR","Call Busy","Follow-up","Schedule Call Back","Interested","Not Interested","Converted","Invalid")).forEach { status ->
                        DropdownMenuItem(text={Text(status)},onClick={selectedLeadFilter=status;leadFilterExpanded=false})
                    }
                }
            }
        }
        item{
            Box {
                OutlinedButton(onClick={projectFilterExpanded=true},modifier=Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FolderOpen,null)
                    Spacer(Modifier.width(8.dp))
                    Text("Project: $selectedProjectFilter")
                }
                DropdownMenu(expanded=projectFilterExpanded,onDismissRequest={projectFilterExpanded=false}) {
                    (listOf("All projects")+projects.map{it.name}.distinct().sorted()).forEach { projectName ->
                        DropdownMenuItem(text={Text(projectName)},onClick={selectedProjectFilter=projectName;projectFilterExpanded=false})
                    }
                }
            }
        }
        item{Text("Showing ${visibleLeads.size} of ${leads.size} assigned leads",fontSize=11.sp,color=muted,fontWeight=FontWeight.Medium)}
        item{
            Row(verticalAlignment=Alignment.CenterVertically){
                Text("${selectedVisibleCallerLeads.size} selected",fontSize=12.sp,color=violet,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
                TextButton(onClick={selectedCallerLeadIds=if(visibleLeads.isNotEmpty()&&visibleLeads.all{it.id in selectedCallerLeadIds})selectedCallerLeadIds-visibleLeads.map{it.id}.toSet() else selectedCallerLeadIds+visibleLeads.map{it.id}}){Text("Select all filtered")}
                TextButton(onClick={selectedCallerLeadIds=emptySet()}){Text("Clear")}
            }
            if(selectedVisibleCallerLeads.isNotEmpty()){
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
                    Button(onClick={showCallerBulkStatus=true},modifier=Modifier.weight(1f)){Icon(Icons.Default.Edit,null);Spacer(Modifier.width(6.dp));Text("Bulk status",fontSize=11.sp)}
                    OutlinedButton(onClick={
                        val csv=buildLeadReportCsv(selectedVisibleCallerLeads,users)
                        val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Selected Leads");putExtra(Intent.EXTRA_TEXT,csv)}
                        c.startActivity(Intent.createChooser(send,"Export selected leads CSV"))
                    },modifier=Modifier.weight(1f)){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(6.dp));Text("Export selected",fontSize=11.sp)}
                }
                Text("Selected lead statuses: "+selectedVisibleCallerLeads.groupingBy{it.status}.eachCount().entries.sortedByDescending{it.value}.joinToString(" • "){"${it.key}: ${it.value}"},fontSize=10.sp,color=muted)
            }
        }
        if(visibleLeads.isEmpty()) item{Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Text(if(leads.isEmpty())"No leads assigned to you yet." else "No matching leads found.",Modifier.padding(14.dp),color=muted)}}
        items(orderedVisibleLeads){lead->
            Surface(color=Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(checked=lead.id in selectedCallerLeadIds,onCheckedChange={checked->selectedCallerLeadIds=if(checked)selectedCallerLeadIds+lead.id else selectedCallerLeadIds-lead.id})
                        Text(lead.name,fontWeight=FontWeight.SemiBold,color=ink,modifier=Modifier.weight(1f))
                        Text(lead.status,fontSize=11.sp,color=violet,fontWeight=FontWeight.Bold)
                    }
                    if(lead.status=="Follow-up") Text("PRIORITY FOLLOW-UP",fontSize=10.sp,color=Color(0xFFB56A20),fontWeight=FontWeight.Bold)
                    Text(lead.phone,fontSize=13.sp,color=ink)
                    Button(
                        onClick={
                            val dialNumber=lead.phone.filter { it.isDigit() || it=='+' }
                            if(dialNumber.isNotBlank()) c.startActivity(Intent(Intent.ACTION_DIAL,Uri.parse("tel:$dialNumber")))
                        },
                        enabled=lead.phone.any { it.isDigit() },
                        modifier=Modifier.fillMaxWidth(),
                        contentPadding=PaddingValues(vertical=7.dp)
                    ){
                        Icon(Icons.Default.Call,null)
                        Spacer(Modifier.width(6.dp))
                        Text("Call lead")
                    }
                    OutlinedButton(
                        onClick={
                            val clipboard=c.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Lead phone",lead.phone))
                            android.widget.Toast.makeText(c,"Phone number copied",android.widget.Toast.LENGTH_SHORT).show()
                        },
                        enabled=lead.phone.isNotBlank(),
                        modifier=Modifier.fillMaxWidth(),
                        contentPadding=PaddingValues(vertical=6.dp)
                    ){
                        Icon(Icons.Default.ContentCopy,null)
                        Spacer(Modifier.width(6.dp))
                        Text("Copy phone number")
                    }
                    Text(lead.projectName,fontSize=11.sp,color=muted)
                    if(lead.notes.isNotBlank()) Text(lead.notes,fontSize=11.sp,color=muted)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
                        OutlinedButton(onClick={selectedStatusLead=lead},modifier=Modifier.weight(1f),contentPadding=PaddingValues(vertical=7.dp)){
                            Icon(Icons.Default.Edit,null)
                            Spacer(Modifier.width(4.dp))
                            Text("Update status")
                        }
                        OutlinedButton(onClick={selectedNotesLead=lead},modifier=Modifier.weight(1f),contentPadding=PaddingValues(vertical=7.dp)){
                            Icon(Icons.Default.EditNote,null)
                            Spacer(Modifier.width(4.dp))
                            Text("Edit notes")
                        }
                    }
                }
            }
        }
        }
        if(callerSection=="Updates"){
        item{Text("Team Announcements",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)}
        if(notices.isEmpty()) item{Text("No announcements yet.",fontSize=12.sp,color=muted)}
        items(notices){notice->
            Surface(color=Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text(notice.title,fontWeight=FontWeight.SemiBold,color=ink)
                    Text(notice.message,fontSize=12.sp,color=muted)
                    Text(notice.createdAt,fontSize=10.sp,color=violet)
                }
            }
        }
        item{Text("Note: Changes are saved to this device's local CRM data. Refresh to reload updated assignments.",fontSize=10.sp,color=muted)}
        }
    }
    }
    if(showCallerBulkStatus)CallerBulkStatusDialog(
        count=selectedVisibleCallerLeads.size,
        close={showCallerBulkStatus=false},
        apply={status->
            val chosenIds=selectedCallerLeadIds.intersect(visibleLeads.map{it.id}.toSet())
            val allLeads=loadLeads(c)
            val changed=allLeads.map{lead->if(lead.id in chosenIds&&lead.assignedTo==me.id)withLeadStatus(lead,status,lead.callbackAt)else lead}
            saveLeads(c,changed)
            val syncTargets=changed.filter{it.id in chosenIds && it.assignedTo==me.id}
            callerSyncNotice="Saved locally • syncing ${syncTargets.size} lead updates to cloud…"
            Thread {
                val syncErrors=syncTargets.mapNotNull{SupabaseAuth.syncCallerLead(c,me,it)}
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    callerSyncNotice=if(syncErrors.isEmpty())"Cloud sync complete for ${syncTargets.size} lead updates." else "Saved locally; cloud sync issue: ${syncErrors.first()}"
                }
            }.start()
            val stamp=java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",java.util.Locale.getDefault()).format(java.util.Date())
            saveAudit(c,listOf(AuditEntry(System.currentTimeMillis().toString(),"CALLER BULK STATUS UPDATE • ${chosenIds.size} leads • $status • ${me.name}",stamp))+loadAudit(c))
            selectedCallerLeadIds=emptySet()
            showCallerBulkStatus=false
            refresh++
        }
    )
    selectedStatusLead?.let{lead->
        LeadStatusDialog(lead,{selectedStatusLead=null}){status,callbackAt->
            val allLeads=loadLeads(c)
            val changed=allLeads.map{if(it.id==lead.id && it.assignedTo==me.id)withLeadStatus(it,status,callbackAt)else it}
            saveLeads(c,changed)
            val updated=changed.firstOrNull{it.id==lead.id && it.assignedTo==me.id}
            if(updated==null) callerSyncNotice="Lead is no longer assigned to you."
            else {
                callerSyncNotice="Status saved locally • syncing to cloud…"
                Thread {
                    val error=SupabaseAuth.syncCallerLead(c,me,updated)
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        callerSyncNotice=error?.let{"Saved locally; cloud sync issue: $it"} ?: "Cloud synced: ${lead.name} status."
                    }
                }.start()
            }
            val stamp=java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",java.util.Locale.getDefault()).format(java.util.Date())
            saveAudit(c,listOf(AuditEntry(System.currentTimeMillis().toString(),"CALLER STATUS UPDATE • ${lead.name} • $status${if(callbackAt.isNotBlank())" • $callbackAt" else ""} • ${me.name}",stamp))+loadAudit(c))
            selectedStatusLead=null
            refresh++
        }
    }
    selectedNotesLead?.let{lead->
        LeadNotesDialog(lead,{selectedNotesLead=null}){notes->
            val allLeads=loadLeads(c)
            val changed=allLeads.map{if(it.id==lead.id && it.assignedTo==me.id)it.copy(notes=notes)else it}
            saveLeads(c,changed)
            val updated=changed.firstOrNull{it.id==lead.id && it.assignedTo==me.id}
            if(updated==null) callerSyncNotice="Lead is no longer assigned to you."
            else {
                callerSyncNotice="Notes saved locally • syncing to cloud…"
                Thread {
                    val error=SupabaseAuth.syncCallerLead(c,me,updated)
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        callerSyncNotice=error?.let{"Saved locally; cloud sync issue: $it"} ?: "Cloud synced: ${lead.name} notes."
                    }
                }.start()
            }
            val stamp=java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",java.util.Locale.getDefault()).format(java.util.Date())
            saveAudit(c,listOf(AuditEntry(System.currentTimeMillis().toString(),"CALLER NOTES UPDATED • ${lead.name} • ${me.name}",stamp))+loadAudit(c))
            selectedNotesLead=null
            refresh++
        }
    }
    if(showPasswordChange) CallerCloudPasswordDialog({showPasswordChange=false}){newPassword->
        if(!callerPasswordSaving){
            callerPasswordSaving=true
            Thread {
                val error=SupabaseAuth.updateOwnPassword(c,newPassword)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    callerPasswordSaving=false
                    if(error==null){
                        val stamp=java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",java.util.Locale.getDefault()).format(java.util.Date())
                        saveAudit(c,listOf(AuditEntry(System.currentTimeMillis().toString(),"CALLER CLOUD PASSWORD UPDATED • "+me.name,stamp))+loadAudit(c))
                        callerSyncNotice="Account password updated successfully."
                        showPasswordChange=false
                    } else callerSyncNotice="Password update failed • $error"
                }
            }.start()
        }
    }
}

@Composable
private fun CallerBulkStatusDialog(count:Int,close:()->Unit,apply:(String)->Unit){
    val options=listOf("New","Attempted","Connected","Not Connected","RNR","Call Busy","Follow-up","Interested","Not Interested","Converted","Invalid")
    var chosen by remember{mutableStateOf("Attempted")}
    var expanded by remember{mutableStateOf(false)}
    AlertDialog(
        onDismissRequest=close,
        title={Text("Bulk update lead status")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text("Update $count selected leads assigned to you. Existing callback schedules are not changed by this action.",fontSize=12.sp,color=muted)
                Box{
                    OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()){
                        Text(chosen,modifier=Modifier.weight(1f));Icon(Icons.Default.ArrowDropDown,null)
                    }
                    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
                        options.forEach{status->DropdownMenuItem(text={Text(status)},onClick={chosen=status;expanded=false})}
                    }
                }
                Text("Schedule Call Back is excluded because each callback needs its own date and time. Use the individual lead status action for callbacks.",fontSize=11.sp,color=muted)
            }
        },
        confirmButton={Button(onClick={apply(chosen)}){Text("Update $count leads")}},
        dismissButton={TextButton(onClick=close){Text("Cancel")}}
    )
}

@Composable
private fun TeamLeadPanel(c:Context,me:User,users:List<User>,updateUsers:(List<User>)->Unit,logout:()->Unit){
    var refresh by remember{mutableIntStateOf(0)}
    var teamLeadSection by remember{mutableStateOf("Overview")}
    BackHandler(enabled=teamLeadSection!="Overview"){teamLeadSection="Overview"}
    var showPasswordChange by remember{mutableStateOf(false)}
    var selectedFollowUpCaller by remember{mutableStateOf("All callers")};var selectedFollowUpLeadIds by remember{mutableStateOf(setOf<String>())};var showBulkFollowUpActions by remember{mutableStateOf(false)}
    var followUpFilterExpanded by remember{mutableStateOf(false)}
    var selectedReassignLead by remember{mutableStateOf<CrmLead?>(null)}
    var leadSyncNotice by remember{mutableStateOf("")}
    var workspaceRefreshing by remember{mutableStateOf(false)}
    var selectedTargetCaller by remember{mutableStateOf<User?>(null)}
    var selectedStatusLead by remember{mutableStateOf<CrmLead?>(null)}
    var selectedNotesLead by remember{mutableStateOf<CrmLead?>(null)}
    var followUpSearch by remember{mutableStateOf("")}
    var callbackSearch by remember{mutableStateOf("")}
    var selectedCallbackCaller by remember{mutableStateOf("All callers")}
    var callbackFilterExpanded by remember{mutableStateOf(false)}
    var selectedCallbackTiming by remember{mutableStateOf("All dates")}
    var callbackTimingExpanded by remember{mutableStateOf(false)}
    fun refreshTeamLeadWorkspace() {
        if (workspaceRefreshing) return
        workspaceRefreshing = true
        leadSyncNotice = "Refreshing projects, teams, Caller allocations and leads…"
        Thread {
            val (workspace, error) = SupabaseAuth.downloadTeamLeadWorkspace(c, me)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                workspaceRefreshing = false
                if (workspace == null) {
                    leadSyncNotice = "Cloud sync failed: ${error ?: "No workspace data returned."}"
                } else {
                    val oldOwnedNames = loadProjects(c).filter { it.leadId == me.id }.map { it.name }.toSet()
                    val newOwnedNames = workspace.projects.map { it.name }.toSet()
                    val allOwnedNames = oldOwnedNames + newOwnedNames
                    saveProjects(c, loadProjects(c).filterNot { it.leadId == me.id } + workspace.projects)
                    saveTeams(c, loadTeams(c).filterNot { it.leadId == me.id } + workspace.teams)
                    saveAssignments(c, loadAssignments(c).filterNot { it.leadId == me.id } + workspace.assignments)
                    saveLeads(c, loadLeads(c).filterNot { it.projectName in allOwnedNames } + workspace.leads)
                    val mergedUsers = (users.filterNot { old -> workspace.callers.any { it.id == old.id } } + workspace.callers)
                    updateUsers(mergedUsers)
                    refresh++
                    leadSyncNotice = "Cloud sync complete • ${workspace.projects.size} projects • ${workspace.teams.size} teams • ${workspace.callers.size} callers • ${workspace.leads.size} leads."
                }
            }
        }.start()
    }
    LaunchedEffect(me.id) { refreshTeamLeadWorkspace() }
    val canViewPerformance=me.permissions.isEmpty()||"View team performance" in me.permissions
    val canViewFollowUps=me.permissions.isEmpty()||"View follow-ups" in me.permissions
    val canReassignLeads=me.permissions.isEmpty()||"Reassign leads" in me.permissions||"Assign leads" in me.permissions
    val canExportReports=me.permissions.isEmpty()||"Export Excel reports" in me.permissions
    val canSetCallerTargets=me.permissions.isEmpty()||"Set caller targets" in me.permissions
    val canViewProjectData=me.permissions.isEmpty()||"View project data" in me.permissions
    val visibleSections=buildList { add("Overview"); if(canViewProjectData)add("Teams"); if(canViewFollowUps){add("Callbacks");add("Follow-ups")}; if(canViewPerformance||canExportReports)add("Reports"); add("Updates") }
    val projects=remember(refresh){loadProjects(c).filter{it.leadId==me.id}}
    val teams=remember(refresh){loadTeams(c).filter{it.leadId==me.id}}
    val assignments=remember(refresh){loadAssignments(c).filter{it.leadId==me.id}}
    val assignedCallers=remember(refresh){users.filter{u->u.role=="Caller" && assignments.any{it.userId==u.id}}}
    val team=assignedCallers.filter{it.active}
    val projectNames=projects.map{it.name}.toSet()
    val leads=remember(refresh){loadLeads(c).filter{it.projectName in projectNames}}
    val notices=remember(refresh){loadNotices(c).filter{it.audience=="All"||it.audience=="Team Leads"}.asReversed()}
    val connected=leads.count{it.status=="Connected" || it.status=="Interested" || it.status=="Converted"}
    fun persistTeamLeadChanges(changes: List<Pair<CrmLead, String>>, auditLabel: String) {
        if (changes.isEmpty()) return
        leadSyncNotice = "Syncing ${changes.size} lead change(s)…"
        Thread {
            var error: String? = null
            val completedChanges = mutableListOf<Pair<CrmLead, String>>()
            for ((updatedLead, callerId) in changes) {
                // Revalidate against current local ownership immediately before every cloud write.
                // A dialog may remain open while Admin changes project or Caller allocation.
                val currentProjects = loadProjects(c)
                val ownedProject = currentProjects.singleOrNull { it.name == updatedLead.projectName && it.leadId == me.id && it.status == "Active" }
                if (ownedProject == null) {
                    error = "Project ownership changed or the project is no longer active. Refresh and try again."
                    break
                }
                val currentLead = loadLeads(c).singleOrNull { it.id == updatedLead.id && it.projectName == updatedLead.projectName }
                if (currentLead == null) {
                    error = "This lead is no longer available in your project. Refresh and try again."
                    break
                }
                if (callerId.isNotBlank()) {
                    val activeCaller = users.any { it.id == callerId && it.role == "Caller" && it.active }
                    val callerAssignments = loadAssignments(c).filter {
                        it.leadId == me.id && it.userId == callerId && it.projectName == updatedLead.projectName
                    }
                    if (!activeCaller || callerAssignments.size != 1) {
                        error = "Selected Caller is no longer active or assigned to this project. Refresh and try again."
                        break
                    }
                }
                val localTeamMatches = if (callerId.isBlank()) emptyList() else loadAssignments(c).filter {
                    it.leadId == me.id && it.userId == callerId && it.projectName == updatedLead.projectName
                }
                val localTeamId = localTeamMatches.singleOrNull()?.teamId.orEmpty()
                error = SupabaseAuth.syncTeamLeadLead(c, me, updatedLead, callerId, localTeamId)
                if (error != null) break
                completedChanges.add(updatedLead to callerId)
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (completedChanges.isNotEmpty()) {
                    // Persist each cloud-confirmed item even if a later item in this batch fails.
                    // This keeps the device and cloud aligned after a partial remote success.
                    val changed = completedChanges.associate { it.first.id to it.first }
                    saveLeads(c, loadLeads(c).map { changed[it.id] ?: it })
                    val stamp = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
                    saveAudit(c, listOf(AuditEntry(System.currentTimeMillis().toString(), "$auditLabel • ${completedChanges.size}/${changes.size} lead(s) • ${me.name}", stamp)) + loadAudit(c))
                    refresh++
                }
                leadSyncNotice = if (error != null) {
                    "Cloud sync stopped after ${completedChanges.size}/${changes.size} lead(s): $error"
                } else {
                    "Cloud synced successfully • ${completedChanges.size} lead(s)."
                }
            }
        }.start()
    }
    val scheduledCallbacks=leads.filter{it.status=="Schedule Call Back" && it.callbackAt.isNotBlank()}.sortedBy{it.callbackAt}
    val todayCallbackDate=java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.getDefault()).format(java.util.Date())
    val overdueCallbacks=scheduledCallbacks.count{isCallbackOverdue(it.callbackAt)}
    val todayCallbacks=scheduledCallbacks.count{it.callbackAt.substringBefore(" ").trim()==todayCallbackDate && !isCallbackOverdue(it.callbackAt)}
    val upcomingCallbacks=scheduledCallbacks.count{it.callbackAt.substringBefore(" ").trim()>todayCallbackDate}
    val callerFilteredCallbacks=when(selectedCallbackCaller){"All callers"->scheduledCallbacks;"Unassigned"->scheduledCallbacks.filter{it.assignedTo.isBlank()};else->scheduledCallbacks.filter{lead->lead.assignedTo==selectedCallbackCaller}}
    val searchedCallbacks=callerFilteredCallbacks.filter{lead->lead.name.contains(callbackSearch.trim(),true)||lead.phone.contains(callbackSearch.trim(),true)||lead.projectName.contains(callbackSearch.trim(),true)}
    val timingFilteredCallbacks=searchedCallbacks.filter{lead->when(selectedCallbackTiming){"Overdue"->isCallbackOverdue(lead.callbackAt);"Today"->lead.callbackAt.substringBefore(" ").trim()==todayCallbackDate && !isCallbackOverdue(lead.callbackAt);"Upcoming"->lead.callbackAt.substringBefore(" ").trim()>todayCallbackDate;else->true}}
    val followUpLeads=leads.filter{it.status=="Follow-up"}
    val filteredFollowUpLeads=when(selectedFollowUpCaller){ "All callers"->followUpLeads; "Unassigned"->followUpLeads.filter{it.assignedTo.isBlank()}; else->followUpLeads.filter{lead->lead.assignedTo==selectedFollowUpCaller} }
    val searchedFollowUpLeads=filteredFollowUpLeads.filter{lead->lead.name.contains(followUpSearch.trim(),true)||lead.phone.contains(followUpSearch.trim(),true)}
    val selectedVisibleFollowUps=searchedFollowUpLeads.filter{it.id in selectedFollowUpLeadIds}
    val bulkEligibleCallers=team.filter{caller->selectedVisibleFollowUps.isNotEmpty()&&selectedVisibleFollowUps.all{lead->assignments.any{a->a.userId==caller.id&&a.projectName==lead.projectName}}}
    Scaffold(containerColor=canvas,bottomBar={NavigationBar(containerColor=Color.White){visibleSections.forEach{section->NavigationBarItem(selected=teamLeadSection==section,onClick={teamLeadSection=section},icon={Icon(when(section){"Overview"->Icons.Default.Dashboard;"Teams"->Icons.Default.Groups;"Callbacks"->Icons.Default.Schedule;"Follow-ups"->Icons.Default.EventNote;"Reports"->Icons.Default.Assessment;else->Icons.Default.Campaign},null)},label={Text(section,fontSize=9.sp)})}}}){innerPadding->
    LazyColumn(Modifier.fillMaxSize().background(canvas).padding(innerPadding).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        if (leadSyncNotice.isNotBlank()) item { Text(leadSyncNotice, color=if ((leadSyncNotice.startsWith("Cloud sync failed") || leadSyncNotice.startsWith("Cloud sync stopped"))) Color(0xFFD45B68) else violet, fontSize=11.sp, modifier=Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(12.dp)).padding(10.dp)) }
        item{
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text("STARLETTE",fontSize=21.sp,fontWeight=FontWeight.ExtraBold,color=ink)
                    Text("TEAM LEAD WORKSPACE",fontSize=10.sp,color=violet,fontWeight=FontWeight.Bold)
                }
                TextButton(onClick={refresh++}){Icon(Icons.Default.Refresh,null);Text("Refresh")}
                TextButton(onClick={refreshTeamLeadWorkspace()}){Icon(Icons.Default.CloudDownload,null);Text(if(workspaceRefreshing)"Syncing…" else "Cloud sync")}
                TextButton(onClick=logout){Text("Logout")}
            }
            Spacer(Modifier.height(8.dp))
            Text("Hello, "+me.name+" 👋",fontSize=22.sp,fontWeight=FontWeight.Bold,color=ink)
            Text("Your projects, teams and caller performance",fontSize=12.sp,color=muted)
            Spacer(Modifier.height(10.dp))
        }
        if(teamLeadSection=="Overview"){
        item{AttendanceCard(c,me)}
        if(canViewPerformance){ item{TeamAttendanceOverview(c,team)} }
        if(canViewProjectData){
        item{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Stat("Projects",projects.size.toString(),Modifier.weight(1f))
                Stat("Active callers",team.size.toString(),Modifier.weight(1f))
            }
        }
        item{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Stat("Project leads",leads.size.toString(),Modifier.weight(1f))
                Stat("Connected / Interested",connected.toString(),Modifier.weight(1f))
            }
        }
        item{Text("My Projects",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)}
        if(projects.isEmpty()) item{Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Text("No projects assigned yet. Please contact Admin.",Modifier.padding(16.dp),color=muted)}}
        items(projects){p->
            Surface(color=Color.White,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(p.name,fontWeight=FontWeight.SemiBold,color=ink,modifier=Modifier.weight(1f))
                        Text(p.status,fontSize=10.sp,color=if(p.status=="Active")Color(0xFF26845B) else muted)
                    }
                    Text(p.client,fontSize=11.sp,color=muted)
                    val projectLeads=leads.count{it.projectName==p.name}
                    val projectCallers=assignments.count{it.projectName==p.name && users.any{u->u.id==it.userId && u.active}}
                    Text("$projectLeads leads • $projectCallers assigned callers",fontSize=11.sp,color=violet)
                }
            }
        }
        }
        item{Text("My Teams",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)}
        if(teams.isEmpty())item{Text("No dedicated teams created for you yet. Contact Admin.",fontSize=12.sp,color=muted)}
        items(teams){team->
            val members=assignments.filter{it.teamId==team.id}.mapNotNull{a->users.firstOrNull{it.id==a.userId&&it.active}}
            val memberIds=members.map{it.id}.toSet()
            val teamLeads=leads.filter{it.projectName==team.projectName&&it.assignedTo in memberIds}
            Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Column(Modifier.fillMaxWidth().padding(13.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                Text(team.name,fontWeight=FontWeight.SemiBold,color=ink);Text(team.projectName+" • "+members.size+" active callers",fontSize=11.sp,color=violet)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Leads",teamLeads.size.toString(),Modifier.weight(1f));Stat("Converted",teamLeads.count{it.status=="Converted"}.toString(),Modifier.weight(1f));Stat("Follow-ups",teamLeads.count{it.status=="Follow-up"}.toString(),Modifier.weight(1f))}
                Text(if(members.isEmpty())"No callers assigned." else members.joinToString(" • "){it.name},fontSize=11.sp,color=muted)
            }}
        }
        item{Text("My Callers",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)}
        if(team.isEmpty()) item{Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Text("No active callers assigned to you yet.",Modifier.padding(16.dp),color=muted)}}
        items(team){caller->
            val a=assignments.firstOrNull{it.userId==caller.id}
            val teamName=teams.firstOrNull{it.id==a?.teamId}?.name
            val callerLeads=leads.count{it.assignedTo==caller.id}
            Surface(color=Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){
                Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically){
                    Icon(Icons.Default.Person,null,tint=violet)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)){
                        Text(caller.name,fontWeight=FontWeight.SemiBold,color=ink)
                        Text("ID: "+caller.id+" • "+(teamName?.plus(" • ")?: "")+(a?.projectName?: "Project not set"),fontSize=10.sp,color=muted)
                    }
                    Text("$callerLeads leads",fontSize=11.sp,color=violet)
                    if(canSetCallerTargets){
                        TextButton(onClick={selectedTargetCaller=caller}){Text("Set target",fontSize=11.sp)}
                    }
                }
            }
        }
        }
        if(teamLeadSection=="Teams"){
            if(!canViewProjectData){
                item{Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Text("Your account does not have permission to view project and team data. Contact Admin if access is required.",Modifier.padding(16.dp),fontSize=12.sp,color=muted)}}
            }else{
                item{
                    Text("My Teams & Caller Allocation",fontSize=19.sp,fontWeight=FontWeight.Bold,color=ink)
                    Text("Only teams and callers assigned to your Team Lead account are shown here.",fontSize=11.sp,color=muted)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Stat("Teams",teams.size.toString(),Modifier.weight(1f))
                        Stat("Active callers",team.size.toString(),Modifier.weight(1f))
                    }
                }
                if(teams.isEmpty())item{Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Text("No teams are assigned to you yet. Contact Admin to create or allocate a team.",Modifier.padding(14.dp),fontSize=12.sp,color=muted)}}
                items(teams,key={it.id}){ownedTeam->
                    val members=assignments.filter{a->a.leadId==me.id&&a.teamId==ownedTeam.id&&a.projectName==ownedTeam.projectName}
                        .mapNotNull{a->users.firstOrNull{u->u.id==a.userId&&u.role=="Caller"&&u.active}}
                        .distinctBy{it.id}
                    val memberIds=members.map{it.id}.toSet()
                    val teamLeads=leads.filter{it.projectName==ownedTeam.projectName&&it.assignedTo in memberIds}
                    Surface(color=Color.White,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()){
                        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                            Text(ownedTeam.name,fontWeight=FontWeight.Bold,color=ink,fontSize=15.sp)
                            Text(ownedTeam.projectName,fontSize=11.sp,color=violet)
                            Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
                                Stat("Callers",members.size.toString(),Modifier.weight(1f))
                                Stat("Leads",teamLeads.size.toString(),Modifier.weight(1f))
                                Stat("Converted",teamLeads.count{it.status=="Converted"}.toString(),Modifier.weight(1f))
                            }
                            Text("Caller roster",fontWeight=FontWeight.SemiBold,color=ink,fontSize=12.sp)
                            if(members.isEmpty())Text("No active callers are assigned to this team.",fontSize=11.sp,color=muted)
                            members.forEach{caller->
                                val callerLeads=teamLeads.filter{it.assignedTo==caller.id}
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    Column(Modifier.weight(1f)){
                                        Text(caller.name,fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=ink)
                                        Text(caller.id,fontSize=10.sp,color=muted)
                                    }
                                    Text("${callerLeads.size} leads • ${callerLeads.count{it.status=="Converted"}} converted",fontSize=10.sp,color=violet)
                                }
                                if(caller!=members.last())Divider(color=lavender)
                            }
                        }
                    }
                }
                item{
                    Text("Project-level callers",fontSize=16.sp,fontWeight=FontWeight.Bold,color=ink)
                    Text("Callers assigned to your projects without a dedicated team.",fontSize=11.sp,color=muted)
                }
                val projectLevelAssignments=assignments.filter{a->a.leadId==me.id&&a.teamId.isBlank()&&projects.any{p->p.name==a.projectName}}
                val projectLevelCallers=projectLevelAssignments.mapNotNull{a->users.firstOrNull{u->u.id==a.userId&&u.role=="Caller"&&u.active}?.let{u->u to a.projectName}}.distinctBy{it.first.id to it.second}
                if(projectLevelCallers.isEmpty())item{Text("No project-level Caller assignments.",fontSize=11.sp,color=muted)}
                items(projectLevelCallers){entry->
                    val caller=entry.first
                    val callerLeads=leads.filter{it.projectName==entry.second&&it.assignedTo==caller.id}
                    Surface(color=Color.White,shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()){
                        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){Text(caller.name,fontWeight=FontWeight.SemiBold,color=ink,fontSize=12.sp);Text(entry.second,fontSize=10.sp,color=muted)}
                            Text("${callerLeads.size} leads",fontSize=11.sp,color=violet)
                        }
                    }
                }
            }
        }
        if(teamLeadSection=="Reports" && canViewPerformance){
            item{Text("Caller Performance",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)}
            if(team.isEmpty()) item{Text("Caller performance will appear when callers are assigned.",fontSize=12.sp,color=muted)}
            items(team){caller->
                val callerLeads=leads.filter{it.assignedTo==caller.id}
                val total=callerLeads.size
                val connectedCount=callerLeads.count{it.status in listOf("Connected","Interested","Converted")}
                val followUps=callerLeads.count{it.status=="Follow-up"}
                val converted=callerLeads.count{it.status=="Converted"}
                val monthConverted=currentMonthConversions(callerLeads)
                val targetRemaining=(caller.target-monthConverted).coerceAtLeast(0)
                val targetProgress=if(caller.target>0)(monthConverted*100/caller.target).coerceAtMost(100) else 0
                val rate=if(total==0) 0 else (connectedCount*100)/total
                Surface(color=Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text(caller.name,fontWeight=FontWeight.SemiBold,color=ink,modifier=Modifier.weight(1f))
                            Text("$rate% connect rate",fontSize=12.sp,fontWeight=FontWeight.Bold,color=violet)
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Stat("Assigned",total.toString(),Modifier.weight(1f))
                            Stat("Connected",connectedCount.toString(),Modifier.weight(1f))
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Stat("Follow-ups",followUps.toString(),Modifier.weight(1f))
                            Stat("Converted",converted.toString(),Modifier.weight(1f))
                        }
                        Text(if(caller.target>0)"Monthly target: $monthConverted / ${caller.target} • $targetProgress% • $targetRemaining remaining" else "Monthly conversion target not set",fontSize=11.sp,color=violet,fontWeight=FontWeight.Medium)
                    }
                }
            }
            item{
                val targetRows=team.map{caller->
                    val callerLeads=leads.filter{it.assignedTo==caller.id}
                    val achieved=currentMonthConversions(callerLeads)
                    val target=caller.target
                    val progress=if(target>0) achieved*100/target else 0
                    val remaining=(target-achieved).coerceAtLeast(0)
                    val status=if(target<=0) "Not set" else if(achieved>=target) "Achieved" else {
                        val day=java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_MONTH)
                        val days=java.util.Calendar.getInstance().getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
                        val expected=target*day/days
                        if(achieved>=expected) "On track" else "Behind pace"
                    }
                    listOf(caller,achieved,target,remaining,progress,status)
                }
                val targetSetRows=targetRows.filter{it[2] as Int>0}
                val totalTarget=targetSetRows.sumOf{it[2] as Int}
                val totalAchieved=targetSetRows.sumOf{it[1] as Int}
                val totalRemaining=targetSetRows.sumOf{it[3] as Int}
                Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                    Text("Monthly Target Control Center",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)
                    Text("Live team target pace, monthly conversions and the gap to target.",fontSize=11.sp,color=muted)
                    Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
                        Stat("Target",totalTarget.toString(),Modifier.weight(1f))
                        Stat("Achieved",totalAchieved.toString(),Modifier.weight(1f))
                        Stat("Remaining",totalRemaining.toString(),Modifier.weight(1f))
                    }
                    Text("${targetSetRows.size} of ${team.size} active callers have a monthly target set.",fontSize=11.sp,color=muted)
                    targetRows.sortedWith(compareByDescending<List<Any>>{it[1] as Int}.thenBy{(it[0] as User).name}).forEach{row->
                        val caller=row[0] as User
                        val achieved=row[1] as Int
                        val target=row[2] as Int
                        val remaining=row[3] as Int
                        val progress=row[4] as Int
                        val status=row[5] as String
                        Surface(color=Color.White,shape=RoundedCornerShape(12.dp)){
                            Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    Text(caller.name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,color=ink,fontSize=13.sp)
                                    Text(status,fontSize=10.sp,fontWeight=FontWeight.Bold,color=when(status){"Achieved"->Color(0xFF26845B);"Behind pace"->Color(0xFFD08A35);else->violet})
                                }
                                if(target>0){
                                    Text("$achieved / $target conversions • $progress% • $remaining remaining",fontSize=11.sp,color=muted)
                                    LinearProgressIndicator(progress={ (progress.coerceAtMost(100)/100f) },modifier=Modifier.fillMaxWidth(),color=violet,trackColor=lavender)
                                }else Text("Monthly target not set",fontSize=11.sp,color=muted)
                            }
                        }
                    }
                    OutlinedButton(onClick={
                        val header="Caller,Login ID,Active,Monthly Target,Conversions This Month,Remaining,Achievement %,Target Status"
                        val rows=targetRows.map{row->val caller=row[0] as User;listOf(caller.name,caller.id,caller.active,row[2],row[1],row[3],row[4],row[5]).joinToString(","){csvCell(it.toString())}}
                        val csv=(listOf(header)+rows).joinToString("\n")
                        val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Monthly Target Tracker");putExtra(Intent.EXTRA_TEXT,csv)}
                        c.startActivity(Intent.createChooser(send,"Share monthly target report"))
                    },modifier=Modifier.fillMaxWidth(),enabled=targetRows.isNotEmpty()){
                        Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(7.dp));Text("Export Monthly Target Tracker CSV")
                    }
                }
            }
        }
        if(teamLeadSection=="Callbacks" && canViewFollowUps){
            item{
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Team Scheduled Callbacks",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink,modifier=Modifier.weight(1f))
                    Surface(color=lavender,shape=RoundedCornerShape(20.dp)){Text(searchedCallbacks.size.toString(),Modifier.padding(horizontal=10.dp,vertical=5.dp),fontSize=12.sp,color=violet,fontWeight=FontWeight.Bold)}
                }
            }
            item{
                OutlinedTextField(value=callbackSearch,onValueChange={callbackSearch=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Search callback name, phone or project")},leadingIcon={Icon(Icons.Default.Search,null)})
                Box{
                    OutlinedButton(onClick={callbackFilterExpanded=true},modifier=Modifier.fillMaxWidth()){
                        Text("Caller: "+(assignedCallers.firstOrNull{it.id==selectedCallbackCaller}?.name?:selectedCallbackCaller))
                        Icon(Icons.Default.ArrowDropDown,null)
                    }
                    DropdownMenu(expanded=callbackFilterExpanded,onDismissRequest={callbackFilterExpanded=false}){
                        DropdownMenuItem(text={Text("All callers")},onClick={selectedCallbackCaller="All callers";callbackFilterExpanded=false})
                        assignedCallers.forEach{caller->DropdownMenuItem(text={Text(caller.name+(if(caller.active)"" else " • Inactive"))},onClick={selectedCallbackCaller=caller.id;callbackFilterExpanded=false})}
                        DropdownMenuItem(text={Text("Unassigned")},onClick={selectedCallbackCaller="Unassigned";callbackFilterExpanded=false})
                    }
                }
                Box{
                    OutlinedButton(onClick={callbackTimingExpanded=true},modifier=Modifier.fillMaxWidth()){
                        Text("Date: "+selectedCallbackTiming)
                        Icon(Icons.Default.ArrowDropDown,null)
                    }
                    DropdownMenu(expanded=callbackTimingExpanded,onDismissRequest={callbackTimingExpanded=false}){
                        listOf("All dates","Overdue","Today","Upcoming").forEach{option->
                            DropdownMenuItem(text={Text(option)},onClick={selectedCallbackTiming=option;callbackTimingExpanded=false})
                        }
                    }
                }
                Text("Showing "+timingFilteredCallbacks.size+" of "+scheduledCallbacks.size+" callbacks",fontSize=11.sp,color=muted)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Stat("Overdue",overdueCallbacks.toString(),Modifier.weight(1f))
                    Stat("Today",todayCallbacks.toString(),Modifier.weight(1f))
                    Stat("Upcoming",upcomingCallbacks.toString(),Modifier.weight(1f))
                }
            }
            if(timingFilteredCallbacks.isEmpty()) item{Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Text(if(scheduledCallbacks.isEmpty()) "No team callbacks scheduled." else "No callbacks match your search or filters.",Modifier.padding(14.dp),fontSize=12.sp,color=muted)}}
            items(timingFilteredCallbacks,key={it.id}){callback->
                Surface(color=Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().clickable{selectedStatusLead=callback}){
                    Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                            Text(callback.name,fontWeight=FontWeight.SemiBold,color=ink)
                            Text(callback.phone,fontSize=12.sp,color=muted)
                            Text(callback.callbackAt,fontSize=12.sp,color=violet,fontWeight=FontWeight.Bold)
                            Surface(color=when{isCallbackOverdue(callback.callbackAt)->Color(0xFFFFEEEE);callback.callbackAt.substringBefore(" ").trim()==todayCallbackDate->Color(0xFFFFF4DF);else->Color(0xFFEAF7EF)},shape=RoundedCornerShape(20.dp)){
                                Text(when{isCallbackOverdue(callback.callbackAt)->"OVERDUE";callback.callbackAt.substringBefore(" ").trim()==todayCallbackDate->"TODAY";else->"UPCOMING"},Modifier.padding(horizontal=9.dp,vertical=4.dp),fontSize=10.sp,fontWeight=FontWeight.Bold,color=ink)
                            }
                            Text("Caller: "+(team.firstOrNull{it.id==callback.assignedTo}?.name ?: "Unassigned")+" • "+callback.projectName,fontSize=10.sp,color=muted)
                        }
                        Icon(Icons.Default.Schedule,null,tint=violet)
                    }
                }
            }
    
        }
        if(teamLeadSection=="Reports" && canExportReports){
            item{
                Button(onClick={
                    val csv=buildLeadReportCsv(leads,users)
                    val send=Intent(Intent.ACTION_SEND).apply{
                        type="text/csv"
                        putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Team Lead Report")
                        putExtra(Intent.EXTRA_TEXT,csv)
                    }
                    c.startActivity(Intent.createChooser(send,"Share team lead report"))
                },modifier=Modifier.fillMaxWidth()){
                    Icon(Icons.Default.FileDownload,null)
                    Spacer(Modifier.width(8.dp))
                    Text("Export Team Lead CSV Report")
                }
            }
        }
        if(canExportReports && canViewPerformance){
            item{
                OutlinedButton(onClick={
                    val reportCallers=users.filter{it.role=="Caller" && assignments.any{a->a.userId==it.id}}
                    val rows=reportCallers.map{caller->
                        val callerLeads=leads.filter{it.assignedTo==caller.id}
                        val connectedCount=callerLeads.count{it.status in listOf("Connected","Interested","Converted","Not Interested","Follow-up","Schedule Call Back")}
                        val converted=callerLeads.count{it.status=="Converted"}
                        val monthConverted=currentMonthConversions(callerLeads)
                        val remaining=(caller.target-monthConverted).coerceAtLeast(0)
                        val achievement=if(caller.target>0)monthConverted*100/caller.target else 0
                        listOf(caller.name,caller.id,if(caller.active)"Active" else "Inactive",callerLeads.size,connectedCount,callerLeads.count{it.status=="Interested"},callerLeads.count{it.status=="Follow-up"},callerLeads.count{it.status=="Schedule Call Back"},converted,if(callerLeads.isEmpty())0 else connectedCount*100/callerLeads.size,if(callerLeads.isEmpty())0 else converted*100/callerLeads.size,monthConverted,caller.target,remaining,achievement).joinToString(","){csvCell(it.toString())}
                    }
                    val csv=(listOf("Caller Name,Login ID,Account Status,Assigned Leads,Connected,Interested,Follow-ups,Callbacks,Total Converted,Connect Rate %,Conversion Rate %,This Month Converted,Monthly Target,Target Remaining,Target Achievement %")+rows).joinToString("\n")
                    val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Team Caller Performance");putExtra(Intent.EXTRA_TEXT,csv)}
                    c.startActivity(Intent.createChooser(send,"Share caller performance CSV"))
                },modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Caller Performance CSV")}
            }
        }
        if(canExportReports && canViewProjectData){
            item{
                OutlinedButton(onClick={
                    val rows=projects.map{project->
                        val projectLeads=leads.filter{it.projectName==project.name}
                        val assigned=projectLeads.count{it.assignedTo.isNotBlank()}
                        val connectedCount=projectLeads.count{it.status in listOf("Connected","Interested","Converted","Not Interested","Follow-up","Schedule Call Back")}
                        val converted=projectLeads.count{it.status=="Converted"}
                        val projectCallers=assignments.filter{it.projectName==project.name}.map{it.userId}.distinct()
                        listOf(project.name,project.client,project.status,projectLeads.size,assigned,projectLeads.size-assigned,connectedCount,projectLeads.count{it.status=="Interested"},projectLeads.count{it.status=="Follow-up"},projectLeads.count{it.status=="Schedule Call Back"},converted,if(projectLeads.isEmpty())0 else converted*100/projectLeads.size,projectCallers.size,projectCallers.count{id->users.any{it.id==id && it.active}}).joinToString(","){csvCell(it.toString())}
                    }
                    val csv=(listOf("Project,Client,Status,Total Leads,Assigned Leads,Unassigned Leads,Connected,Interested,Follow-ups,Callbacks,Converted,Conversion Rate %,Assigned Callers,Active Callers")+rows).joinToString("\n")
                    val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Project Performance");putExtra(Intent.EXTRA_TEXT,csv)}
                    c.startActivity(Intent.createChooser(send,"Share project performance CSV"))
                },modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Project Performance CSV")}
            }
        }
        if(teamLeadSection=="Follow-ups" && canViewFollowUps){
            item{Text("Follow-up Queue",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)}
            fun exportFollowUps(rows:List<CrmLead>,subject:String){
                val csvRows=rows.map{lead->listOf(lead.name,lead.phone,lead.projectName,team.firstOrNull{it.id==lead.assignedTo}?.name?:"Unassigned",lead.status,lead.notes).joinToString(","){csvCell(it)}}
                val csv=(listOf("Lead Name,Phone,Project,Caller,Status,Notes")+csvRows).joinToString("\n")
                val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,subject);putExtra(Intent.EXTRA_TEXT,csv)}
                c.startActivity(Intent.createChooser(send,"Share follow-up CSV"))
            }
            item{
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Stat("Pending follow-ups",followUpLeads.size.toString(),Modifier.weight(1f))
                    Stat("Unassigned",followUpLeads.count{it.assignedTo.isBlank()}.toString(),Modifier.weight(1f))
                }
            }
            item{
                Box{
                    OutlinedButton(onClick={followUpFilterExpanded=true},modifier=Modifier.fillMaxWidth()){
                        Text("Filter: "+(assignedCallers.firstOrNull{it.id==selectedFollowUpCaller}?.name?:selectedFollowUpCaller))
                        Icon(Icons.Default.ArrowDropDown,null)
                    }
                    DropdownMenu(expanded=followUpFilterExpanded,onDismissRequest={followUpFilterExpanded=false}){
                        DropdownMenuItem(text={Text("All callers")},onClick={selectedFollowUpCaller="All callers";followUpFilterExpanded=false})
                        assignedCallers.forEach{caller->DropdownMenuItem(text={Text(caller.name+(if(caller.active)"" else " • Inactive"))},onClick={selectedFollowUpCaller=caller.id;followUpFilterExpanded=false})}
                        DropdownMenuItem(text={Text("Unassigned")},onClick={selectedFollowUpCaller="Unassigned";followUpFilterExpanded=false})
                    }
                }
            }
            item{
                OutlinedTextField(
                    value=followUpSearch,
                    onValueChange={followUpSearch=it},
                    modifier=Modifier.fillMaxWidth(),
                    singleLine=true,
                    label={Text("Search lead name or phone")},
                    leadingIcon={Icon(Icons.Default.Search,null)}
                )
            }
            if(searchedFollowUpLeads.isNotEmpty())item{
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(onClick={exportFollowUps(searchedFollowUpLeads,"STARLETTE CRM Filtered Follow-ups")},modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(6.dp));Text("Export Filtered Follow-ups CSV (${searchedFollowUpLeads.size})") }
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("${selectedFollowUpLeadIds.intersect(searchedFollowUpLeads.map{it.id}.toSet()).size} selected",fontSize=12.sp,color=violet,modifier=Modifier.weight(1f))
                    TextButton(onClick={selectedFollowUpLeadIds=if(searchedFollowUpLeads.all{it.id in selectedFollowUpLeadIds})selectedFollowUpLeadIds-searchedFollowUpLeads.map{it.id}.toSet() else selectedFollowUpLeadIds+searchedFollowUpLeads.map{it.id}}){Text("Select all")}
                    TextButton(onClick={selectedFollowUpLeadIds=emptySet()}){Text("Clear")}
                }
                if(selectedVisibleFollowUps.isNotEmpty())OutlinedButton(onClick={exportFollowUps(selectedVisibleFollowUps,"STARLETTE CRM Selected Follow-ups")},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(6.dp));Text("Export Selected (${selectedVisibleFollowUps.size}) CSV")}
                }
            }
            if(selectedVisibleFollowUps.isNotEmpty()&&canReassignLeads)item{
                Button(onClick={showBulkFollowUpActions=true},modifier=Modifier.fillMaxWidth()){
                    Icon(Icons.Default.Groups,null);Spacer(Modifier.width(7.dp));Text("Bulk reassign / update (${selectedVisibleFollowUps.size})")
                }
            }
            if(followUpLeads.isEmpty()) item{Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Text("No leads are currently marked for follow-up.",Modifier.padding(14.dp),color=muted)}}
            else if(searchedFollowUpLeads.isEmpty()) item{Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Text(if(followUpSearch.isBlank()) "No follow-ups for "+selectedFollowUpCaller+"." else "No matching leads found.",Modifier.padding(14.dp),color=muted)}}
            items(searchedFollowUpLeads.take(30)){lead->
                val callerName=team.firstOrNull{it.id==lead.assignedTo}?.name?: "Unassigned"
                Surface(color=Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Checkbox(checked=lead.id in selectedFollowUpLeadIds,onCheckedChange={checked->selectedFollowUpLeadIds=if(checked)selectedFollowUpLeadIds+lead.id else selectedFollowUpLeadIds-lead.id})
                            Text(lead.name,fontWeight=FontWeight.SemiBold,color=ink,modifier=Modifier.weight(1f))
                            Text("Follow-up",fontSize=10.sp,color=violet,fontWeight=FontWeight.Bold)
                        }
                        Text(lead.phone,fontSize=12.sp,color=ink)
                        Text(lead.projectName+" • "+callerName,fontSize=11.sp,color=muted)
                        if(lead.notes.isNotBlank()) Text(lead.notes,fontSize=11.sp,color=muted)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
                            OutlinedButton(onClick={selectedStatusLead=lead},modifier=Modifier.weight(1f),contentPadding=PaddingValues(vertical=7.dp)){
                                Icon(Icons.Default.Edit,null)
                                Spacer(Modifier.width(4.dp))
                                Text("Update status")
                            }
                            if(canReassignLeads)OutlinedButton(onClick={selectedReassignLead=lead},modifier=Modifier.weight(1f),contentPadding=PaddingValues(vertical=7.dp)){
                                Icon(Icons.Default.Person,null)
                                Spacer(Modifier.width(4.dp))
                                Text("Reassign")
                            }
                        }
                        OutlinedButton(onClick={selectedNotesLead=lead},modifier=Modifier.fillMaxWidth(),contentPadding=PaddingValues(vertical=7.dp)){
                            Icon(Icons.Default.EditNote,null)
                            Spacer(Modifier.width(5.dp))
                            Text("Edit notes")
                        }
                        }
                    }
                }
    
        }
        item{Text("Team Announcements",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)}
        if(notices.isEmpty()) item{Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Text("No announcements yet.",Modifier.padding(14.dp),color=muted)}}
        items(notices){n->
            Surface(color=Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(14.dp)){
                    Text(n.title,fontWeight=FontWeight.SemiBold,color=ink)
                    Text(n.message,fontSize=12.sp,color=muted)
                    Text(n.createdAt,fontSize=10.sp,color=violet)
                }
            }
        }
        if(canViewProjectData){
        item{Text("Lead Status Overview",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink)}
        val statusNames=listOf("New","Attempted","Connected","Not Connected","RNR","Call Busy","Follow-up","Schedule Call Back","Interested","Not Interested","Converted","Invalid")
        items(statusNames){status->
            val count=leads.count{it.status==status}
            Row(Modifier.fillMaxWidth().background(Color.White,RoundedCornerShape(10.dp)).padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                Text(status,Modifier.weight(1f),color=ink,fontSize=12.sp)
                Text(count.toString(),color=violet,fontWeight=FontWeight.Bold)
            }
        }
        }
        if(canViewProjectData)item{Text("Note: This panel currently reads the same device's local CRM data. Multi-device live sync will require a shared backend.",fontSize=10.sp,color=muted)}
    }
    }
    if(showBulkFollowUpActions)BulkLeadActionsDialog(
        count=selectedVisibleFollowUps.size,
        users=bulkEligibleCallers,
        close={showBulkFollowUpActions=false},
        apply={callerId,status->
            val chosenIds=selectedFollowUpLeadIds.intersect(searchedFollowUpLeads.map{it.id}.toSet())
            val changes=loadLeads(c).filter{it.id in chosenIds}.map{lead->
                val changed=if(status=="No change")lead else withLeadStatus(lead,status,"")
                changed.copy(assignedTo=callerId) to callerId
            }
            persistTeamLeadChanges(changes,"BULK FOLLOW-UP UPDATE • caller ${callerId.ifBlank{"Unassigned"}} • status $status")
            selectedFollowUpLeadIds=emptySet()
            showBulkFollowUpActions=false
            refresh++
        }
    )
    selectedTargetCaller?.let{caller->
        CallerTargetDialog(caller,{selectedTargetCaller=null}){target->
            updateUsers(users.map{if(it.id==caller.id)it.copy(target=target)else it})
            selectedTargetCaller=null
            refresh++
        }
    }
    selectedStatusLead?.let{lead->
        LeadStatusDialog(lead,{selectedStatusLead=null}){status,callbackAt->
            val updated=withLeadStatus(lead,status,callbackAt)
            persistTeamLeadChanges(listOf(updated to updated.assignedTo),"TEAM LEAD STATUS UPDATE • ${lead.name} • $status")
            selectedStatusLead=null
        }
    }
    selectedNotesLead?.let{lead->
        LeadNotesDialog(lead,{selectedNotesLead=null}){notes->
            val updated=lead.copy(notes=notes)
            persistTeamLeadChanges(listOf(updated to updated.assignedTo),"TEAM LEAD NOTES UPDATED • ${lead.name}")
            selectedNotesLead=null
        }
    }
    selectedReassignLead?.let{lead->
        val eligibleCallers=team.filter{caller->assignments.any{it.userId==caller.id && it.projectName==lead.projectName}}
        ReassignLeadDialog(lead,eligibleCallers,{selectedReassignLead=null}){callerId->
            val updated=lead.copy(assignedTo=callerId)
            val newCaller=team.firstOrNull{it.id==callerId}?.name ?: "Unassigned"
            persistTeamLeadChanges(listOf(updated to callerId),"LEAD REASSIGNED • ${lead.name} • $newCaller")
            selectedReassignLead=null
        }
    }
    if(showPasswordChange) AccountPasswordDialog(me,{showPasswordChange=false}){newPassword->
        updateUsers(users.map{if(it.id==me.id)it.copy(pass=hash(newPassword))else it})
        val stamp=java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",java.util.Locale.getDefault()).format(java.util.Date())
        saveAudit(c,listOf(AuditEntry(System.currentTimeMillis().toString(),"PASSWORD CHANGE • "+me.role+" • "+me.name,stamp))+loadAudit(c))
        showPasswordChange=false
    }
}

@Composable
private fun ReassignLeadDialog(lead:CrmLead,callers:List<User>,close:()->Unit,save:(String)->Unit){
    var chosen by remember{mutableStateOf(lead.assignedTo)}
    var expanded by remember{mutableStateOf(false)}
    AlertDialog(
        onDismissRequest=close,
        title={Text("Reassign lead")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(lead.name,fontWeight=FontWeight.SemiBold,color=ink)
                Text(lead.projectName+" • "+lead.phone,fontSize=12.sp,color=muted)
                Box{
                    OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()){
                        Text(callers.firstOrNull{it.id==chosen}?.name?:if(chosen.isBlank())"Unassigned" else "Select caller")
                        Icon(Icons.Default.ArrowDropDown,null)
                    }
                    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
                        DropdownMenuItem(text={Text("Unassigned")},onClick={chosen="";expanded=false})
                        callers.forEach{caller->
                            DropdownMenuItem(text={Text(caller.name+" • "+caller.id)},onClick={chosen=caller.id;expanded=false})
                        }
                    }
                }
                if(callers.isEmpty()) Text("No active caller is assigned to this project.",fontSize=11.sp,color=muted)
            }
        },
        confirmButton={Button(onClick={save(chosen)}){Text("Save assignment")}},
        dismissButton={TextButton(onClick=close){Text("Cancel")}}
    )
}


@Composable private fun CallerTargetDialog(user:User,close:()->Unit,save:(Int)->Unit){
 var value by remember(user.id){mutableStateOf(if(user.target>0)user.target.toString() else "")}
 AlertDialog(onDismissRequest=close,title={Text("Set caller target")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text(user.name+" • "+user.id,fontSize=12.sp,color=muted);OutlinedTextField(value,{value=it.filter{ch->ch.isDigit()}.take(6)},label={Text("Monthly conversion target")},singleLine=true,keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number));Text("Enter the number of conversions expected for this caller.",fontSize=11.sp,color=muted)}},confirmButton={Button(onClick={val n=value.toIntOrNull();if(n!=null&&n>0)save(n)}){Text("Save target")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}
@Composable private fun Auth(title:String,sub:String,button:String,setup:Boolean,error:String,submit:(String,String,String)->Unit){
 var name by remember{mutableStateOf("")};var id by remember{mutableStateOf("")};var pw by remember{mutableStateOf("")}
 Column(Modifier.fillMaxSize().background(canvas).padding(24.dp),verticalArrangement=Arrangement.Center){
 Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(violet,Color(0xFFAA8AF5)))),contentAlignment=Alignment.Center){Text("S",color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Bold)};Spacer(Modifier.width(12.dp));Column{Text("STARLETTE",fontWeight=FontWeight.ExtraBold,fontSize=20.sp,color=ink);Text("CALL CENTER WORKSPACE",fontSize=9.sp,color=muted)}}
 Spacer(Modifier.height(32.dp));Text(title,fontSize=26.sp,fontWeight=FontWeight.Bold,color=ink);Text(sub,color=muted,fontSize=13.sp)
 if(setup){Spacer(Modifier.height(12.dp));OutlinedTextField(name,{name=it},label={Text("Admin name")},modifier=Modifier.fillMaxWidth(),singleLine=true)}
 Spacer(Modifier.height(12.dp));OutlinedTextField(id,{id=it},label={Text("Email address")},modifier=Modifier.fillMaxWidth(),singleLine=true)
 Spacer(Modifier.height(10.dp));OutlinedTextField(pw,{pw=it},label={Text("Password")},modifier=Modifier.fillMaxWidth(),singleLine=true,visualTransformation=PasswordVisualTransformation())
 if(error.isNotBlank())Text(error,color=Color.Red,fontSize=12.sp);Spacer(Modifier.height(18.dp));Button(onClick={submit(name,id,pw)},modifier=Modifier.fillMaxWidth().height(52.dp)){Text(button)}
 }
}
@Composable private fun Admin(c:Context,me:User,users:List<User>,change:(List<User>)->Unit,logout:()->Unit){
 var creatingAccount by remember{mutableStateOf(false)};var cloudSyncing by remember{mutableStateOf(false)};var legacyImporting by remember{mutableStateOf(false)};var cloudSyncMessage by remember{mutableStateOf("")};var cloudRestoreConfirm by remember{mutableStateOf(false)};var tab by remember{mutableStateOf("Dashboard")};BackHandler(enabled=tab!="Dashboard"){tab="Dashboard"};var teamSearch by remember{mutableStateOf("")};var add by remember{mutableStateOf(false)};var editTeamLeadTarget by remember{mutableStateOf<User?>(null)};var profileSaving by remember{mutableStateOf(false)};var notice by remember{mutableStateOf("")};var selected by remember{mutableStateOf<User?>(null)};var showSecurity by remember{mutableStateOf(false)};var showBackup by remember{mutableStateOf(false)}
 var audit by remember{mutableStateOf(loadAudit(c))};fun record(action:String){val stamp=java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",java.util.Locale.getDefault()).format(java.util.Date());audit=listOf(AuditEntry(System.currentTimeMillis().toString(),action,stamp))+audit;audit=audit.take(200);saveAudit(c,audit)}
 var teams by remember{mutableStateOf(loadTeams(c))};var showTeamCreate by remember{mutableStateOf(false)};var selectedTeamForCaller by remember{mutableStateOf<Team?>(null)};var projects by remember{mutableStateOf(loadProjects(c))};var notices by remember{mutableStateOf(loadNotices(c))};var showNotice by remember{mutableStateOf(false)};var assignments by remember{mutableStateOf(loadAssignments(c))};var leads by remember{mutableStateOf(loadLeads(c))};var leadSearch by remember{mutableStateOf("")};var showLead by remember{mutableStateOf(false)};var showImport by remember{mutableStateOf(false)};var distributeProject by remember{mutableStateOf(false)};var showProject by remember{mutableStateOf(false)};var resetTarget by remember{mutableStateOf<User?>(null)};var removeTarget by remember{mutableStateOf<User?>(null)};var callerTarget by remember{mutableStateOf<User?>(null)};var targetEdit by remember{mutableStateOf<User?>(null)};var projectTarget by remember{mutableStateOf<Project?>(null)};var leadStatusTarget by remember{mutableStateOf<CrmLead?>(null)};var deleteLeadTarget by remember{mutableStateOf<CrmLead?>(null)};var adminCallbackSearch by remember{mutableStateOf("")};var adminCallbackTiming by remember{mutableStateOf("All dates")};var adminCallbackTimingExpanded by remember{mutableStateOf(false)};var leadStatusFilter by remember{mutableStateOf("All statuses")};var leadProjectFilter by remember{mutableStateOf("All projects")};var leadAssignmentFilter by remember{mutableStateOf("All assignments")};var leadAssignmentExpanded by remember{mutableStateOf(false)};var leadStatusExpanded by remember{mutableStateOf(false)};var leadProjectExpanded by remember{mutableStateOf(false)};var leadQualityFilter by remember{mutableStateOf("All records")};var leadQualityExpanded by remember{mutableStateOf(false)};var teamRoleFilter by remember{mutableStateOf("All roles")};var teamStatusFilter by remember{mutableStateOf("All accounts")};var teamRoleExpanded by remember{mutableStateOf(false)};var teamStatusExpanded by remember{mutableStateOf(false)};var projectSearch by remember{mutableStateOf("")};var projectStatusFilter by remember{mutableStateOf("All projects")};var projectStatusExpanded by remember{mutableStateOf(false)};var reportConversionPeriod by remember{mutableStateOf("All time")};var reportProjectFilter by remember{mutableStateOf("All projects")};var reportStatusFilter by remember{mutableStateOf("All statuses")};var reportProjectExpanded by remember{mutableStateOf(false)};var reportStatusExpanded by remember{mutableStateOf(false)};var reportConversionPeriodExpanded by remember{mutableStateOf(false)};var auditSearch by remember{mutableStateOf("")};var auditCategory by remember{mutableStateOf("All activity")};var auditCategoryExpanded by remember{mutableStateOf(false)};var selectedLeadIds by remember{mutableStateOf(setOf<String>())};var showBulkLeadActions by remember{mutableStateOf(false)};var confirmBulkDelete by remember{mutableStateOf(false)};var editLeadTarget by remember{mutableStateOf<CrmLead?>(null)};var editProjectTarget by remember{mutableStateOf<Project?>(null)};var showBulkTargetDialog by remember{mutableStateOf(false)};var bulkTargetInput by remember{mutableStateOf("")};var confirmClearAudit by remember{mutableStateOf(false)};var bulkAccountAction by remember{mutableStateOf("")}
 Scaffold(containerColor=canvas,bottomBar={NavigationBar(containerColor=Color.White){listOf("Dashboard","Team","Projects","Leads","More").forEach{NavigationBarItem(selected=if(tab in listOf("Reports","Updates","Activity"))it=="More" else tab==it,onClick={tab=it},icon={Icon(when(it){"Dashboard"->Icons.Default.Dashboard;"Team"->Icons.Default.Groups;"Projects"->Icons.Default.FolderOpen;"Leads"->Icons.Default.ContactPhone;else->Icons.Default.MoreHoriz},null)},label={Text(it,fontSize=10.sp)})}}}){pad->
 LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
 item{Column(verticalArrangement=Arrangement.spacedBy(5.dp)){Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("STARLETTE CRM",fontWeight=FontWeight.ExtraBold,color=ink,fontSize=18.sp);Text("ADMIN WORKSPACE",color=violet,fontSize=10.sp)};TextButton(onClick={showBackup=true}){Text("Backup")};TextButton(onClick={showSecurity=true}){Text("Security")};TextButton(onClick=logout){Text("Logout")}};Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){Button(enabled=!cloudSyncing,onClick={cloudSyncing=true;cloudSyncMessage="Uploading secure cloud backup…";Thread{val error=SupabaseAuth.uploadAdminSnapshot(c,createBackupJson(c));android.os.Handler(android.os.Looper.getMainLooper()).post{cloudSyncing=false;cloudSyncMessage=error?:("Cloud backup saved • "+java.text.SimpleDateFormat("dd MMM, hh:mm a",java.util.Locale.getDefault()).format(java.util.Date()))}}.start()},modifier=Modifier.weight(1f)){Text(if(cloudSyncing)"Saving…" else "Save Cloud Backup")};OutlinedButton(enabled=!cloudSyncing,onClick={cloudRestoreConfirm=true}){Text("Restore")};};Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(enabled=!cloudSyncing&&!legacyImporting,onClick={legacyImporting=true;cloudSyncMessage="Importing local backup into shared database…";AdminCloudBackupScheduler.syncNow(c){summary,error->legacyImporting=false;cloudSyncMessage=error?:summary.orEmpty()}}){Text(if(legacyImporting)"Syncing…" else "Sync CRM Data")};Text("Safely sync projects, teams, leads and assignments to Supabase. Repeat sync updates matching records.",fontSize=10.sp,color=muted)};if(cloudSyncMessage.isNotBlank()){Surface(color=if(cloudSyncMessage.contains("failed",true)||cloudSyncMessage.contains("error",true)||cloudSyncMessage.contains("expired",true))Color(0xFFFFEEEE) else lavender,shape=RoundedCornerShape(12.dp)){Text(cloudSyncMessage,fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=if(cloudSyncMessage.contains("failed",true)||cloudSyncMessage.contains("error",true)||cloudSyncMessage.contains("expired",true))Color(0xFFB54755) else ink,modifier=Modifier.fillMaxWidth().padding(12.dp))}}}}
 item{Text("Hello, "+me.name+" 👋",fontSize=25.sp,fontWeight=FontWeight.Bold,color=ink);Text("Manage people, projects and performance",color=muted,fontSize=12.sp)}
  item{AttendanceOverview(c,users)}
 when(tab){
 "More"->{
 item{Text("More workspace tools",fontSize=19.sp,fontWeight=FontWeight.Bold,color=ink)}
 item{Tile("Reports & Analytics","Conversion, project and caller performance reports",Icons.Default.Assessment){tab="Reports"}}
 item{Tile("Team Announcements","Publish important updates for Team Leads and Callers",Icons.Default.Campaign){tab="Updates"}}
 item{Tile("Activity Log","Review important changes made in this workspace",Icons.Default.History){tab="Activity"}}
 }
 "Dashboard"->{
 item{Surface(color=violet,shape=RoundedCornerShape(22.dp)){Column(Modifier.fillMaxWidth().padding(20.dp)){Text("SHINE LIKE THE STARS",color=Color.White.copy(.8f),fontSize=10.sp);Text("Your team. Your projects. Your control.",color=Color.White,fontSize=21.sp,fontWeight=FontWeight.Bold)}}}
 item{Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Stat("Team members",users.size.toString(),Modifier.weight(1f));Stat("Active accounts",users.count{it.active}.toString(),Modifier.weight(1f))}}
 item{Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Stat("Team Leads",users.count{it.role=="Team Lead"}.toString(),Modifier.weight(1f));Stat("Active Projects",projects.count{it.status=="Active"}.toString(),Modifier.weight(1f))}}
 item{
 val teamRows=teams.map{team->
  val memberIds=assignments.filter{it.teamId==team.id}.map{it.userId}.toSet()
  val members=users.filter{it.id in memberIds && it.role=="Caller" && it.active}
  val teamLeads=leads.filter{it.projectName==team.projectName && it.assignedTo in memberIds}
  val converted=teamLeads.count{it.status=="Converted"}
  val connected=teamLeads.count{it.status in listOf("Connected","Interested","Converted")}
  listOf(team,members.size,teamLeads.size,connected,converted,if(teamLeads.isEmpty())0 else converted*100/teamLeads.size)
 }
 Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
  Row(verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f)){Text("Team Performance Overview",fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink);Text("Team-wise workload and conversion comparison",fontSize=11.sp,color=muted)}
   TextButton(onClick={
    val csv=buildString{
     append("Team,Team Lead,Project,Active Callers,Assigned Leads,Connected or Interested,Converted,Conversion Rate\n")
     teamRows.forEach{row->
      val team=row[0] as Team
      val leader=users.firstOrNull{it.id==team.leadId}?.name?:team.leadId
      append(listOf(team.name,leader,team.projectName,row[1].toString(),row[2].toString(),row[3].toString(),row[4].toString(),row[5].toString()+"%").joinToString(","){csvCell(it)}).append("\n")
     }
    }
    val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Team Performance");putExtra(Intent.EXTRA_TEXT,csv)}
    c.startActivity(Intent.createChooser(send,"Share team performance CSV"))
   },enabled=teamRows.isNotEmpty()){Icon(Icons.Default.FileDownload,null);Text("CSV")}
  }
  if(teamRows.isEmpty()) Text("Create teams to see team-wise performance.",fontSize=12.sp,color=muted)
  teamRows.forEach{row->
   val team=row[0] as Team
   Surface(color=Color.White,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){
    Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){Text(team.name,fontWeight=FontWeight.SemiBold,color=ink,modifier=Modifier.weight(1f));Text("${row[5]}% conversion",fontSize=11.sp,fontWeight=FontWeight.Bold,color=violet)}
     Text((users.firstOrNull{it.id==team.leadId}?.name?: "Team Lead")+"• "+team.projectName,fontSize=11.sp,color=muted)
     Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
      Stat("Callers",row[1].toString(),Modifier.weight(1f))
      Stat("Leads",row[2].toString(),Modifier.weight(1f))
      Stat("Connected",row[3].toString(),Modifier.weight(1f))
      Stat("Converted",row[4].toString(),Modifier.weight(1f))
     }
    }
   }
  }
 }
 }
 item{
 val convertedCount=leads.count{it.status=="Converted"}
 val conversionRate=if(leads.isEmpty()) 0 else (convertedCount*100/leads.size)
 val activeCallers=users.count{it.role=="Caller" && it.active}
 val activeLeads=leads.count{it.status=="New" || it.status=="Attempted" || it.status=="Connected" || it.status=="Follow-up" || it.status=="Schedule Call Back"}
 val interestedLeads=leads.count{it.status=="Interested"}
 Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
 Text("Lead Pipeline & Conversion",fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink)
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Total Leads",leads.size.toString(),Modifier.weight(1f));Stat("Converted",convertedCount.toString(),Modifier.weight(1f));Stat("Conversion", "$conversionRate%",Modifier.weight(1f))}
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("In Progress",activeLeads.toString(),Modifier.weight(1f));Stat("Interested",interestedLeads.toString(),Modifier.weight(1f));Stat("Active Callers",activeCallers.toString(),Modifier.weight(1f))}
 Text("Pipeline by status",fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=ink)
 listOf("New","Attempted","Connected","Not Connected","RNR","Call Busy","Follow-up","Schedule Call Back","Interested","Not Interested","Converted","Invalid").forEach{status->
 val count=leads.count{it.status==status}
 if(count>0) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(status,color=muted,fontSize=12.sp);Text(count.toString(),color=ink,fontWeight=FontWeight.SemiBold,fontSize=12.sp)}
 }
 }
 }
 item{
 val unassignedCount=leads.count{it.assignedTo.isBlank()}
 val followUpCount=leads.count{it.status=="Follow-up"}
 val invalidPhoneCount=leads.count{it.phone.filter{ch->ch.isDigit()}.length !in 7..15}
 val duplicateCount=leads.groupBy{leadDuplicateKey(it)}.values.filter{it.size>1}.sumOf{it.size}
 Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
  Text("Operations Action Center",fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink)
  Text("Tap an item to open the matching lead records for review.",fontSize=11.sp,color=muted)
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
   Surface(color=Color.White,shape=RoundedCornerShape(13.dp),modifier=Modifier.weight(1f).clickable{tab="Leads";leadAssignmentFilter="Unassigned";leadStatusFilter="All statuses";leadQualityFilter="All records"}){
    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(unassignedCount.toString(),fontSize=22.sp,fontWeight=FontWeight.Bold,color=violet);Text("Unassigned leads",fontSize=11.sp,color=ink);Text("Review allocation",fontSize=9.sp,color=muted)}
   }
   Surface(color=Color.White,shape=RoundedCornerShape(13.dp),modifier=Modifier.weight(1f).clickable{tab="Leads";leadStatusFilter="Follow-up";leadAssignmentFilter="All assignments";leadQualityFilter="All records"}){
    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(followUpCount.toString(),fontSize=22.sp,fontWeight=FontWeight.Bold,color=violet);Text("Follow-ups",fontSize=11.sp,color=ink);Text("Open follow-up queue",fontSize=9.sp,color=muted)}
   }
  }
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
   Surface(color=Color.White,shape=RoundedCornerShape(13.dp),modifier=Modifier.weight(1f).clickable{tab="Leads";leadQualityFilter="Invalid phone";leadStatusFilter="All statuses";leadAssignmentFilter="All assignments"}){
    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(invalidPhoneCount.toString(),fontSize=22.sp,fontWeight=FontWeight.Bold,color=violet);Text("Invalid phones",fontSize=11.sp,color=ink);Text("Fix lead data",fontSize=9.sp,color=muted)}
   }
   Surface(color=Color.White,shape=RoundedCornerShape(13.dp),modifier=Modifier.weight(1f).clickable{tab="Leads";leadQualityFilter="Duplicates";leadStatusFilter="All statuses";leadAssignmentFilter="All assignments"}){
    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(duplicateCount.toString(),fontSize=22.sp,fontWeight=FontWeight.Bold,color=violet);Text("Duplicate records",fontSize=11.sp,color=ink);Text("Review possible matches",fontSize=9.sp,color=muted)}
   }
  }
 }
 }
 item{
 Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
 Text("Project Performance",fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink)
 if(projects.isEmpty()) Text("No projects added yet.",color=muted,fontSize=12.sp)
 projects.forEach{project->
 val projectLeads=leads.filter{it.projectName==project.name}
 val projectConverted=projectLeads.count{it.status=="Converted"}
 val projectRate=if(projectLeads.isEmpty()) 0 else projectConverted*100/projectLeads.size
 Surface(color=Color(0xFFF7F4FF),shape=RoundedCornerShape(14.dp)){
 Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
 Row(verticalAlignment=Alignment.CenterVertically){Text(project.name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,color=ink,fontSize=13.sp);Text(project.status,color=violet,fontSize=11.sp)}
 Text("${projectLeads.size} leads  •  ${projectConverted} converted  •  ${projectRate}% conversion",color=muted,fontSize=11.sp)
 }
 }
 }
 }
 }
 item{
 val unassignedLeads=leads.filter{it.assignedTo.isBlank()}
 val inactiveAssignedLeads=leads.filter{lead->lead.assignedTo.isNotBlank() && users.firstOrNull{it.id==lead.assignedTo}?.let{!it.active || it.role!="Caller"}==true}
 val activeCallers=users.filter{it.role=="Caller" && it.active}
 val coveredProjects=projects.count{project->activeCallers.any{caller->assignments.any{a->a.userId==caller.id && a.projectName==project.name}}}
 Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
 Text("Lead Allocation & Coverage",fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink)
 Text("Spot unassigned leads and leads attached to inactive or invalid caller accounts.",fontSize=11.sp,color=muted)
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Unassigned",unassignedLeads.size.toString(),Modifier.weight(1f));Stat("Inactive / Invalid",inactiveAssignedLeads.size.toString(),Modifier.weight(1f))}
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Active callers",activeCallers.size.toString(),Modifier.weight(1f));Stat("Covered projects","${coveredProjects}/${projects.size}",Modifier.weight(1f))}
 projects.forEach{project->
 val rows=leads.filter{it.projectName==project.name}
 val unassigned=rows.count{it.assignedTo.isBlank()}
 val inactive=rows.count{lead->lead.assignedTo.isNotBlank() && users.firstOrNull{it.id==lead.assignedTo}?.let{!it.active || it.role!="Caller"}==true}
 val eligible=activeCallers.count{caller->assignments.any{it.userId==caller.id && it.projectName==project.name}}
 Surface(color=Color.White,shape=RoundedCornerShape(12.dp)){
 Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
 Row(verticalAlignment=Alignment.CenterVertically){Text(project.name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,color=ink,fontSize=12.sp);Text("${eligible} active callers",fontSize=10.sp,color=violet)}
 Text("${rows.size} total • ${rows.size-unassigned-inactive} currently assigned • ${unassigned} unassigned • ${inactive} inactive/invalid",fontSize=10.sp,color=muted)
 }
 }
 }
 Button(onClick={val csv=buildLeadAllocationHealthCsv(projects,leads,users);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Lead Allocation Health");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Share allocation health CSV"))},modifier=Modifier.fillMaxWidth(),enabled=projects.isNotEmpty()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Allocation Health CSV")}
 }
 }
 item{
 val callerStats=users.filter{it.role=="Caller"}.map{caller->
 val assigned=leads.filter{it.assignedTo==caller.id}
 val converted=assigned.count{it.status=="Converted"}
 Triple(caller,assigned.size,converted)
 }.sortedWith(compareByDescending<Triple<User,Int,Int>>{it.third}.thenByDescending{it.second})
 Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
 Text("Caller Performance Overview",fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink)
 Text("Assigned lead workload and conversions by caller",fontSize=11.sp,color=muted)
 if(callerStats.isEmpty()) Text("No callers added yet.",fontSize=12.sp,color=muted)
 callerStats.forEach{(caller,assignedCount,convertedCount)->
 val rate=if(assignedCount==0)0 else convertedCount*100/assignedCount
 Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){
 Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
 Row(verticalAlignment=Alignment.CenterVertically){Text(caller.name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,color=ink,fontSize=13.sp);Text(if(caller.active)"ACTIVE" else "INACTIVE",fontSize=9.sp,fontWeight=FontWeight.Bold,color=if(caller.active)violet else muted)}
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Assigned",assignedCount.toString(),Modifier.weight(1f));Stat("Converted",convertedCount.toString(),Modifier.weight(1f));Stat("Rate","$rate%",Modifier.weight(1f))}
 }
 }
 }
 }
 }
 item{
 val adminCallbacks=leads.filter{it.status=="Schedule Call Back" && it.callbackAt.isNotBlank()}.sortedBy{it.callbackAt}
 val adminToday=java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.getDefault()).format(java.util.Date())
 val adminOverdue=adminCallbacks.count{isCallbackOverdue(it.callbackAt)}
 val adminTodayCount=adminCallbacks.count{it.callbackAt.substringBefore(" ").trim()==adminToday && !isCallbackOverdue(it.callbackAt)}
 val adminUpcoming=adminCallbacks.count{it.callbackAt.substringBefore(" ").trim()>adminToday}
 Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
 Text("Company Callback Overview",fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink)
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Total",adminCallbacks.size.toString(),Modifier.weight(1f));Stat("Overdue",adminOverdue.toString(),Modifier.weight(1f))}
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Today",adminTodayCount.toString(),Modifier.weight(1f));Stat("Upcoming",adminUpcoming.toString(),Modifier.weight(1f))}
 Text("Next scheduled callbacks",fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=ink)
 val searchedAdminCallbacks=adminCallbacks.filter{it.name.contains(adminCallbackSearch.trim(),true)||it.phone.contains(adminCallbackSearch.trim(),true)||it.projectName.contains(adminCallbackSearch.trim(),true)||(users.firstOrNull{u->u.id==it.assignedTo}?.name?:"").contains(adminCallbackSearch.trim(),true)}
 val visibleAdminCallbacks=searchedAdminCallbacks.filter{lead->when(adminCallbackTiming){"Overdue"->isCallbackOverdue(lead.callbackAt);"Today"->lead.callbackAt.substringBefore(" ").trim()==adminToday && !isCallbackOverdue(lead.callbackAt);"Upcoming"->lead.callbackAt.substringBefore(" ").trim()>adminToday;else->true}}
 OutlinedTextField(value=adminCallbackSearch,onValueChange={adminCallbackSearch=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Search callback, phone, project or caller")},leadingIcon={Icon(Icons.Default.Search,null)})
 Box{OutlinedButton(onClick={adminCallbackTimingExpanded=true},modifier=Modifier.fillMaxWidth()){Text("Date: "+adminCallbackTiming);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=adminCallbackTimingExpanded,onDismissRequest={adminCallbackTimingExpanded=false}){listOf("All dates","Overdue","Today","Upcoming").forEach{option->DropdownMenuItem(text={Text(option)},onClick={adminCallbackTiming=option;adminCallbackTimingExpanded=false})}}}
 Text("Showing "+visibleAdminCallbacks.size+" of "+adminCallbacks.size+" callbacks",fontSize=11.sp,color=muted)
 Button(onClick={val csv=buildCallbackScheduleCsv(visibleAdminCallbacks,users);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Callback Schedule");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Share callback schedule CSV"))},modifier=Modifier.fillMaxWidth(),enabled=visibleAdminCallbacks.isNotEmpty()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Filtered Callback Schedule CSV")}
 if(visibleAdminCallbacks.isEmpty()) Text(if(adminCallbacks.isEmpty()) "No callbacks scheduled." else "No callbacks match your search or date filter.",fontSize=12.sp,color=muted)
 visibleAdminCallbacks.take(5).forEach{callback->
 Surface(color=Color.White,shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth().clickable{leadStatusTarget=callback}){
 Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
 Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
 Text(callback.name,fontWeight=FontWeight.SemiBold,color=ink)
 Text(callback.callbackAt+" • "+callback.projectName,fontSize=11.sp,color=violet)
 Text("Caller: "+(users.firstOrNull{it.id==callback.assignedTo}?.name?:if(callback.assignedTo.isBlank())"Unassigned" else callback.assignedTo),fontSize=10.sp,color=muted)
 }
 Text(if(isCallbackOverdue(callback.callbackAt))"OVERDUE" else if(callback.callbackAt.substringBefore(" ").trim()==adminToday)"TODAY" else "UPCOMING",fontSize=9.sp,fontWeight=FontWeight.Bold,color=if(isCallbackOverdue(callback.callbackAt))Color(0xFFD45B68) else violet)
 }
 }
 }
 }
 }
 item{
 val activeCallers=users.filter{it.role=="Caller" && it.active}
 val targetRows=activeCallers.map{caller->val achieved=currentMonthConversions(leads.filter{it.assignedTo==caller.id});Triple(caller,achieved,caller.target)}
 val configured=targetRows.filter{it.third>0}
 val totalTarget=configured.sumOf{it.third};val achieved=configured.sumOf{it.second};val remaining=(totalTarget-achieved).coerceAtLeast(0)
 Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
 Text("Admin Target & Incentive Control",fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink)
 Text("Set a consistent monthly conversion target for active callers and monitor achievement.",fontSize=11.sp,color=muted)
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Target",totalTarget.toString(),Modifier.weight(1f));Stat("Achieved",achieved.toString(),Modifier.weight(1f));Stat("Remaining",remaining.toString(),Modifier.weight(1f))}
 Text("${configured.size} of ${activeCallers.size} active callers have targets configured.",fontSize=11.sp,color=muted)
 targetRows.sortedWith(compareByDescending<Triple<User,Int,Int>>{it.second}.thenBy{it.first.name}).forEach{(caller,done,target)->
 val percent=if(target>0)done*100/target else 0
 Surface(color=Color.White,shape=RoundedCornerShape(12.dp)){
 Column(Modifier.fillMaxWidth().padding(11.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
 Row(verticalAlignment=Alignment.CenterVertically){Text(caller.name,Modifier.weight(1f),fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=ink);Text(if(target<=0)"Not set" else if(done>=target)"Achieved" else "In progress",fontSize=10.sp,color=if(target>0&&done>=target)Color(0xFF26845B) else violet)}
 Text(if(target>0)"$done / $target conversions • $percent% • ${(target-done).coerceAtLeast(0)} remaining" else "$done conversions • target not set",fontSize=10.sp,color=muted)
 LinearProgressIndicator(progress={if(target>0)(done.toFloat()/target).coerceIn(0f,1f) else 0f},modifier=Modifier.fillMaxWidth(),color=violet,trackColor=Color(0xFFEDE8FA))
 TextButton(onClick={targetEdit=caller}){Text(if(target>0)"Edit caller target" else "Set caller target",fontSize=11.sp)}
 }
 }
 }
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
 Button(onClick={bulkTargetInput="";showBulkTargetDialog=true},modifier=Modifier.weight(1f),enabled=activeCallers.isNotEmpty()){Text("Set Target for All Active")}
 OutlinedButton(onClick={val header="Caller,Login ID,Active,Monthly Target,Conversions This Month,Remaining,Achievement %";val rows=targetRows.map{(caller,done,target)->listOf(caller.name,caller.id,caller.active,target,done,(target-done).coerceAtLeast(0),if(target>0)done*100/target else 0).joinToString(","){csvCell(it.toString())}};val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Admin Target Report");putExtra(Intent.EXTRA_TEXT,(listOf(header)+rows).joinToString("\n"))};c.startActivity(Intent.createChooser(send,"Share admin target report"))},modifier=Modifier.weight(1f),enabled=activeCallers.isNotEmpty()){Text("Export Target CSV")}
 }
 }
 }
 item{Tile("Add Team Lead / Caller","Create login ID and password",Icons.Default.PersonAdd){add=true}}
 item{Tile("Manage Team & Permissions","Activate accounts and control Team Lead access",Icons.Default.Groups){tab="Team"}}
 item{Tile("Create Projects","Set up clients and campaigns",Icons.Default.FolderOpen){tab="Projects"}}
 item{Tile("Lead Management","Add, import and distribute campaign leads",Icons.Default.ContactPhone){tab="Leads"}}
 item{Tile("Reports & Excel","Performance reports will activate with calling data",Icons.Default.Assessment){tab="Reports"}}
 item{Tile("Team Announcements","Publish important updates for your team",Icons.Default.Campaign){tab="Updates"}}
 item{Tile("Admin Activity Log","Review important changes made in this workspace",Icons.Default.History){tab="Activity"}}
 item{
  val inactiveAccounts=users.count{!it.active}
  val adminAccounts=users.count{it.role=="Admin"&&it.active}
  val teamLeadsWithoutPermissions=users.count{it.role=="Team Lead"&&it.active&&it.permissions.isEmpty()}
  val callersWithoutAssignment=users.count{caller->caller.role=="Caller"&&caller.active&&assignments.none{it.userId==caller.id}}
  val accessFindings=inactiveAccounts+teamLeadsWithoutPermissions+callersWithoutAssignment
  Surface(color=Color.White,shape=RoundedCornerShape(18.dp)){
   Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Security,null,tint=violet);Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){Text("Access & Account Review",fontWeight=FontWeight.Bold,color=ink);Text("Review account status, role access and assignments",fontSize=10.sp,color=muted)};Text(if(accessFindings==0)"Clear" else "Review",fontSize=11.sp,fontWeight=FontWeight.Bold,color=if(accessFindings==0)Color(0xFF16865B) else Color(0xFFD08A35))}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Active Admins",adminAccounts.toString(),Modifier.weight(1f));Stat("Inactive",inactiveAccounts.toString(),Modifier.weight(1f))}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("TL no permissions",teamLeadsWithoutPermissions.toString(),Modifier.weight(1f));Stat("Callers unassigned",callersWithoutAssignment.toString(),Modifier.weight(1f))}
    Text("Inactive accounts remain unable to log in. Review Team Lead permissions and Caller assignments before enabling accounts.",fontSize=11.sp,color=muted)
    if(teamLeadsWithoutPermissions>0)Text("• Active Team Leads without configured permissions: ${teamLeadsWithoutPermissions}",fontSize=11.sp,color=ink)
    if(callersWithoutAssignment>0)Text("• Active Callers without a Team Lead/project assignment: ${callersWithoutAssignment}",fontSize=11.sp,color=ink)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
     OutlinedButton(onClick={val csv=buildAccessReviewCsv(users,projects,assignments);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Access Review");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Export access review CSV"))},modifier=Modifier.weight(1f)){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(6.dp));Text("Export Access CSV")}
     TextButton(onClick={tab="Team"}){Text("Manage Team")}
    }
   }
  }
 }
 item{
  val healthIssues=buildSystemHealthIssues(users,projects,assignments,leads)
  Surface(color=Color.White,shape=RoundedCornerShape(18.dp)){
   Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.VerifiedUser,null,tint=violet);Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){Text("System Health & Data Integrity",fontWeight=FontWeight.Bold,color=ink);Text("Local CRM validation • non-destructive checks",fontSize=10.sp,color=muted)};Text(if(healthIssues.isEmpty())"Healthy" else "Review",fontSize=11.sp,fontWeight=FontWeight.Bold,color=if(healthIssues.isEmpty())Color(0xFF16865B) else Color(0xFFD08A35))}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Issues",healthIssues.size.toString(),Modifier.weight(1f));Stat("Accounts",users.size.toString(),Modifier.weight(1f));Stat("Projects",projects.size.toString(),Modifier.weight(1f));Stat("Leads",leads.size.toString(),Modifier.weight(1f))}
    Text(if(healthIssues.isEmpty())"No data integrity issues detected." else "${healthIssues.size} findings need review.",fontSize=12.sp,color=muted)
    healthIssues.take(5).forEach{Text("• "+it,fontSize=11.sp,color=ink)}
    if(healthIssues.size>5)Text("And ${healthIssues.size-5} more findings.",fontSize=11.sp,color=muted)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
     OutlinedButton(onClick={val csv=buildSystemHealthCsv(healthIssues);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM System Health Report");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Export system health report"))},modifier=Modifier.weight(1f),enabled=healthIssues.isNotEmpty()){Text("Export Issues CSV")}
     TextButton(onClick={showBackup=true}){Text("Backup data")}
    }
   }
  }
 }
 }

 "Team"->{
 val filteredTeamUsers=users.filter{u->val q=teamSearch.trim();(q.isBlank()||u.name.contains(q,true)||u.id.contains(q,true)||u.role.contains(q,true))&&(teamRoleFilter=="All roles"||u.role==teamRoleFilter)&&(teamStatusFilter=="All accounts"||(teamStatusFilter=="Active"&&u.active)||(teamStatusFilter=="Inactive"&&!u.active))}
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Team Management",fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.weight(1f));Button(onClick={showTeamCreate=true}){Text("+ Create Team")}}}
item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Teams",teams.size.toString(),Modifier.weight(1f));Stat("Team Leaders",users.count{it.role=="Team Lead"&&it.active}.toString(),Modifier.weight(1f));Stat("Team callers",assignments.count{it.teamId.isNotBlank()}.toString(),Modifier.weight(1f))}}
if(teams.isEmpty())item{Text("Create multiple teams under any active Team Leader. Each team is linked to a project and can have multiple callers.",fontSize=12.sp,color=muted)}
items(teams){team->
 val leader=users.firstOrNull{it.id==team.leadId};val members=assignments.filter{it.teamId==team.id}.mapNotNull{a->users.firstOrNull{it.id==a.userId&&it.role=="Caller"}};val rows=leads.filter{it.projectName==team.projectName&&it.assignedTo in members.map{m->m.id}}
 Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
  Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(team.name,fontWeight=FontWeight.Bold,color=ink);Text((leader?.name?:team.leadId)+" • "+team.projectName,fontSize=11.sp,color=violet)};TextButton(onClick={selectedTeamForCaller=team}){Text("+ Caller")}}
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Callers",members.size.toString(),Modifier.weight(1f));Stat("Leads",rows.size.toString(),Modifier.weight(1f));Stat("Converted",rows.count{it.status=="Converted"}.toString(),Modifier.weight(1f))}
  if(members.isEmpty()) Text("No callers assigned yet.",fontSize=11.sp,color=muted) else {
   Text("Team members",fontSize=11.sp,fontWeight=FontWeight.SemiBold,color=ink)
   members.forEach{member->Row(verticalAlignment=Alignment.CenterVertically){Text(member.name,fontSize=11.sp,color=muted,modifier=Modifier.weight(1f));TextButton(onClick={assignments=assignments.map{if(it.userId==member.id&&it.teamId==team.id)it.copy(teamId="")else it};saveAssignments(c,assignments);record("Removed caller ${member.name} from team ${team.name}; project assignment retained");notice="${member.name} removed from ${team.name}. Their project assignment was kept."}){Text("Remove",fontSize=11.sp,color=Color(0xFFD45B68))}}}
  }
  Row(horizontalArrangement=Arrangement.End,modifier=Modifier.fillMaxWidth()){TextButton(onClick={selectedTeamForCaller=team}){Text("Manage callers")};TextButton(onClick={val removedTeam=team;notice="Deleting ${removedTeam.name} from cloud…";Thread{val error=SupabaseAuth.deleteAdminLegacyRecords(c,"team",listOf(removedTeam.id));android.os.Handler(android.os.Looper.getMainLooper()).post{if(error==null){teams=teams.filterNot{it.id==removedTeam.id};saveTeams(c,teams);assignments=assignments.map{if(it.teamId==removedTeam.id)it.copy(teamId="")else it};saveAssignments(c,assignments);record("Removed team "+removedTeam.name+"; project assignments retained");notice="${removedTeam.name} deleted. Project-level caller assignments were retained."}else{notice="Cloud delete failed; ${removedTeam.name} was kept locally: $error"}}}.start()}){Text("Delete team",color=Color(0xFFD45B68))}}
 }}
}
item{Divider(color=lavender)}
item{Row(verticalAlignment=Alignment.CenterVertically){Text("Team accounts",fontWeight=FontWeight.Bold,fontSize=17.sp,modifier=Modifier.weight(1f));Button(onClick={add=true}){Text("+ Add account")}}}
 item{OutlinedTextField(value=teamSearch,onValueChange={teamSearch=it},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(14.dp),label={Text("Search team members")},placeholder={Text("Name, login ID or role")},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={if(teamSearch.isNotBlank())IconButton(onClick={teamSearch=""}){Icon(Icons.Default.Close,"Clear search")}else null})}
 item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.weight(1f)){OutlinedButton(onClick={teamRoleExpanded=true},modifier=Modifier.fillMaxWidth()){Text(teamRoleFilter,fontSize=11.sp);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=teamRoleExpanded,onDismissRequest={teamRoleExpanded=false}){listOf("All roles","Admin","Team Lead","Caller").forEach{v->DropdownMenuItem(text={Text(v)},onClick={teamRoleFilter=v;teamRoleExpanded=false})}}};Box(Modifier.weight(1f)){OutlinedButton(onClick={teamStatusExpanded=true},modifier=Modifier.fillMaxWidth()){Text(teamStatusFilter,fontSize=11.sp);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=teamStatusExpanded,onDismissRequest={teamStatusExpanded=false}){listOf("All accounts","Active","Inactive").forEach{v->DropdownMenuItem(text={Text(v)},onClick={teamStatusFilter=v;teamStatusExpanded=false})}}}}}
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Showing ${filteredTeamUsers.size} of ${users.size} accounts",fontSize=12.sp,color=muted,modifier=Modifier.weight(1f));TextButton(onClick={teamSearch="";teamRoleFilter="All roles";teamStatusFilter="All accounts"}){Text("Clear filters")}}}
 item{OutlinedButton(onClick={val csv=buildTeamDirectoryCsv(users,projects,assignments);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Team Directory");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Export team directory CSV"))},modifier=Modifier.fillMaxWidth(),enabled=filteredTeamUsers.isNotEmpty()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Filtered Team Directory CSV")}}
  item{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Bulk account controls",fontWeight=FontWeight.SemiBold,color=ink,fontSize=14.sp);Text("Apply an account status change to the currently filtered list. Your own Admin account and all Admin accounts are protected from bulk deactivation.",fontSize=11.sp,color=muted);Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={bulkAccountAction="Activate"},modifier=Modifier.weight(1f),enabled=filteredTeamUsers.any{!it.active}){Text("Activate filtered")};OutlinedButton(onClick={bulkAccountAction="Deactivate"},modifier=Modifier.weight(1f),enabled=filteredTeamUsers.any{it.active&&it.role!="Admin"&&it.id!=me.id}){Text("Deactivate filtered")}}}}
 items(filteredTeamUsers){u->Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Column(Modifier.fillMaxWidth().padding(13.dp)){Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(u.name,fontWeight=FontWeight.SemiBold,color=ink);Text(u.role+" • ID: "+u.id,fontSize=11.sp,color=muted);if(u.role=="Team Lead"){val names=projects.filter{it.leadId==u.id}.joinToString{it.name};Text(if(names.isBlank())"No projects assigned" else "Projects: "+names,fontSize=10.sp,color=violet)}else if(u.role=="Caller"){val a=assignments.firstOrNull{it.userId==u.id};Text(if(a==null)"Not assigned" else "Team Lead: "+(users.firstOrNull{it.id==a.leadId}?.name?:a.leadId)+" • "+a.projectName,fontSize=10.sp,color=violet)}};Switch(checked=u.active,onCheckedChange={v->Thread{val error=SupabaseAuth.updateProfile(c,u.id,u.name,v,u.permissions,u.target);android.os.Handler(android.os.Looper.getMainLooper()).post{if(error==null){change(users.map{if(it.id==u.id)it.copy(active=v)else it});record("${if(v)"Activated" else "Deactivated"} account: ${u.name} (${u.id})");notice="${u.name} ${if(v)"activated" else "deactivated"} in Supabase."}else notice="Account status update failed: $error"}}.start()})}
 Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){if(u.role=="Caller")TextButton(onClick={callerTarget=u}){Text("Assign")};TextButton(onClick={targetEdit=u}){Text("Target")};TextButton(onClick={resetTarget=u}){Text("Reset password")};if(u.role=="Team Lead"){TextButton(onClick={editTeamLeadTarget=u}){Text("Edit details")};TextButton(onClick={selected=u}){Text("Permissions")}};if(u.role!="Admin"&&u.id!=me.id)TextButton(onClick={removeTarget=u}){Text("Remove",color=Color(0xFFD45B68))}}
 }}}
 }
 "Projects"->{
 val filteredProjects=projects.filter{p->val q=projectSearch.trim();(q.isBlank()||p.name.contains(q,true)||p.client.contains(q,true)||users.firstOrNull{it.id==p.leadId}?.name.orEmpty().contains(q,true))&&(projectStatusFilter=="All projects"||(projectStatusFilter=="Active"&&p.status=="Active")||(projectStatusFilter=="Paused"&&p.status!="Active"))}
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Projects & clients",fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.weight(1f));Button(onClick={showProject=true}){Text("+ New project")}}}
 item{OutlinedTextField(value=projectSearch,onValueChange={projectSearch=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Search project, client or Team Lead")},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={if(projectSearch.isNotBlank())IconButton(onClick={projectSearch=""}){Icon(Icons.Default.Close,"Clear search")}else null})}
 item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.weight(1f)){OutlinedButton(onClick={projectStatusExpanded=true},modifier=Modifier.fillMaxWidth()){Text(projectStatusFilter);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=projectStatusExpanded,onDismissRequest={projectStatusExpanded=false}){listOf("All projects","Active","Paused").forEach{v->DropdownMenuItem(text={Text(v)},onClick={projectStatusFilter=v;projectStatusExpanded=false})}}};Text("${filteredProjects.size} of ${projects.size} projects",fontSize=11.sp,color=muted)}}
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Showing ${filteredProjects.size} projects",fontSize=11.sp,color=muted,modifier=Modifier.weight(1f));TextButton(onClick={projectSearch="";projectStatusFilter="All projects"}){Text("Clear filters")}}}
 item{OutlinedButton(onClick={val csv=buildProjectPerformanceCsv(filteredProjects,leads,users);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Project Performance");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Export project performance CSV"))},modifier=Modifier.fillMaxWidth(),enabled=filteredProjects.isNotEmpty()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Filtered Project Performance CSV")}}
 if(projects.isEmpty())item{Text("No projects yet. Create your first client campaign.",color=muted)}
 items(filteredProjects){p->Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(p.name,fontWeight=FontWeight.SemiBold,color=ink);Text(p.client+" • "+p.status,fontSize=12.sp,color=muted);val leadName=users.firstOrNull{it.id==p.leadId}?.name;Text(if(leadName==null)"No Team Lead assigned" else "Team Lead: "+leadName,fontSize=11.sp,color=violet);val projectLeads=leads.filter{it.projectName==p.name};val projectConverted=projectLeads.count{it.status=="Converted"};val projectAssigned=projectLeads.count{it.assignedTo.isNotBlank()};Text("${projectLeads.size} leads  •  ${projectAssigned} assigned  •  ${projectConverted} converted",fontSize=10.sp,color=muted)};Switch(checked=p.status=="Active",onCheckedChange={active->projects=projects.map{if(it.name==p.name)it.copy(status=if(active)"Active" else "Paused")else it};saveProjects(c,projects);record("${if(active)"Activated" else "Paused"} project: ${p.name}")});TextButton(onClick={editProjectTarget=p}){Text("Edit")};TextButton(onClick={projectTarget=p}){Text("Assign lead")};TextButton(enabled=leads.none{it.projectName==p.name},onClick={val removedProject=p;notice="Deleting project ${removedProject.name} from cloud…";Thread{val error=SupabaseAuth.deleteAdminLegacyRecords(c,"project",listOf(removedProject.name));android.os.Handler(android.os.Looper.getMainLooper()).post{if(error==null){val removedTeamIds=teams.filter{it.projectName==removedProject.name}.map{it.id}.toSet();teams=teams.filterNot{it.projectName==removedProject.name};saveTeams(c,teams);projects=projects.filterNot{it.name==removedProject.name};saveProjects(c,projects);assignments=assignments.filterNot{it.projectName==removedProject.name}.map{if(it.teamId in removedTeamIds)it.copy(teamId="")else it};saveAssignments(c,assignments);record("Removed project: ${removedProject.name}");notice="Project ${removedProject.name} and its cloud team records deleted."}else{notice="Cloud delete failed; project ${removedProject.name} and local records were kept: $error"}}}.start()}){Text(if(leads.any{it.projectName==p.name})"Leads linked" else "Remove",color=if(leads.any{it.projectName==p.name})muted else Color(0xFFD45B68),fontSize=11.sp)}}}}
 }
 "Leads"->{
 val filteredAdminLeads=leads.filter{lead->val q=leadSearch.trim();val matchesSearch=q.isBlank()||lead.name.contains(q,true)||lead.phone.contains(q,true)||lead.projectName.contains(q,true)||lead.notes.contains(q,true);val matchesStatus=leadStatusFilter=="All statuses"||lead.status==leadStatusFilter;val matchesProject=leadProjectFilter=="All projects"||lead.projectName==leadProjectFilter;val matchesAssignment=leadAssignmentFilter=="All assignments"||(leadAssignmentFilter=="Unassigned"&&lead.assignedTo.isBlank())||(leadAssignmentFilter=="Assigned"&&lead.assignedTo.isNotBlank())||(leadAssignmentFilter=="Inactive / invalid caller"&&lead.assignedTo.isNotBlank()&&users.firstOrNull{it.id==lead.assignedTo}?.let{!it.active||it.role!="Caller"}==true);val isDuplicate=leads.count{other->other.id!=lead.id&&leadDuplicateKey(other)==leadDuplicateKey(lead)}.let{it>0};val digitCount=lead.phone.count{it.isDigit()};val matchesQuality=when(leadQualityFilter){"Duplicates"->isDuplicate;"Invalid phone"->digitCount !in 7..15;"Incomplete"->lead.name.isBlank()||lead.phone.isBlank()||lead.projectName.isBlank();else->true};matchesSearch&&matchesStatus&&matchesProject&&matchesAssignment&&matchesQuality}
 val duplicateLeadGroups=leads.filter{it.phone.filter{ch->ch.isDigit()}.length>=7}.groupBy{leadDuplicateKey(it)}.values.filter{it.size>1}
 val duplicateLeads=duplicateLeadGroups.flatten().distinctBy{it.id}
 val invalidPhoneLeads=leads.filter{it.phone.filter{ch->ch.isDigit()}.length !in 7..15}
 val incompleteLeads=leads.filter{it.name.isBlank()||it.phone.isBlank()||it.projectName.isBlank()}

 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Lead Management",fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.weight(1f));TextButton(onClick={showImport=true}){Text("Import CSV")};Button(onClick={showLead=true}){Text("+ Add")}}}
 item{OutlinedTextField(value=leadSearch,onValueChange={leadSearch=it},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(14.dp),label={Text("Search leads")},placeholder={Text("Name, phone, project or notes")},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={if(leadSearch.isNotBlank())IconButton(onClick={leadSearch=""}){Icon(Icons.Default.Close,"Clear search")}else null})}
  item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.weight(1f)){OutlinedButton(onClick={leadStatusExpanded=true},modifier=Modifier.fillMaxWidth()){Text(leadStatusFilter,fontSize=10.sp,maxLines=1);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=leadStatusExpanded,onDismissRequest={leadStatusExpanded=false}){(listOf("All statuses","New","Attempted","Connected","Not Connected","RNR","Call Busy","Follow-up","Schedule Call Back","Interested","Not Interested","Converted","Invalid")).forEach{option->DropdownMenuItem(text={Text(option)},onClick={leadStatusFilter=option;leadStatusExpanded=false})}}};Box(Modifier.weight(1f)){OutlinedButton(onClick={leadProjectExpanded=true},modifier=Modifier.fillMaxWidth()){Text(leadProjectFilter,fontSize=10.sp,maxLines=1);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=leadProjectExpanded,onDismissRequest={leadProjectExpanded=false}){(listOf("All projects")+projects.map{it.name}.distinct()).forEach{option->DropdownMenuItem(text={Text(option)},onClick={leadProjectFilter=option;leadProjectExpanded=false})}}}}}
 item{Box{OutlinedButton(onClick={leadQualityExpanded=true},modifier=Modifier.fillMaxWidth()){Text("Data quality: "+leadQualityFilter);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=leadQualityExpanded,onDismissRequest={leadQualityExpanded=false}){listOf("All records","Duplicates","Invalid phone","Incomplete").forEach{option->DropdownMenuItem(text={Text(option)},onClick={leadQualityFilter=option;leadQualityExpanded=false})}}}}
 item{Box{OutlinedButton(onClick={leadAssignmentExpanded=true},modifier=Modifier.fillMaxWidth()){Text("Assignment: "+leadAssignmentFilter);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=leadAssignmentExpanded,onDismissRequest={leadAssignmentExpanded=false}){listOf("All assignments","Assigned","Unassigned","Inactive / invalid caller").forEach{option->DropdownMenuItem(text={Text(option)},onClick={leadAssignmentFilter=option;leadAssignmentExpanded=false})}}}}
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Showing ${filteredAdminLeads.size} of ${leads.size} leads",fontSize=12.sp,color=muted,modifier=Modifier.weight(1f));TextButton(onClick={leadSearch="";leadStatusFilter="All statuses";leadProjectFilter="All projects";leadAssignmentFilter="All assignments";leadQualityFilter="All records"}){Text("Clear filters")}}}
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("${leads.count{it.id in selectedLeadIds}} selected",fontSize=12.sp,color=violet,modifier=Modifier.weight(1f));TextButton(onClick={selectedLeadIds=if(filteredAdminLeads.isNotEmpty()&&filteredAdminLeads.all{it.id in selectedLeadIds})selectedLeadIds-filteredAdminLeads.map{it.id}.toSet() else selectedLeadIds+filteredAdminLeads.map{it.id}}){Text("Select all filtered")};TextButton(onClick={selectedLeadIds=emptySet()}){Text("Clear")}}}
 if(selectedLeadIds.intersect(leads.map{it.id}.toSet()).isNotEmpty())item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={showBulkLeadActions=true},modifier=Modifier.weight(1f)){Icon(Icons.Default.Edit,null);Spacer(Modifier.width(6.dp));Text("Bulk actions (${leads.count{it.id in selectedLeadIds}})",fontSize=11.sp)};OutlinedButton(onClick={confirmBulkDelete=true},modifier=Modifier.weight(1f)){Icon(Icons.Default.Delete,null);Spacer(Modifier.width(6.dp));Text("Delete selected",fontSize=11.sp,color=Color(0xFFD45B68))}}}
 item{Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Stat("Filtered",filteredAdminLeads.size.toString(),Modifier.weight(1f));Stat("Unassigned",filteredAdminLeads.count{it.assignedTo.isBlank()}.toString(),Modifier.weight(1f));Stat("Assigned",filteredAdminLeads.count{it.assignedTo.isNotBlank()}.toString(),Modifier.weight(1f))}}
 item{Text("Lead Data Quality",fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink)}
 item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Duplicate groups",duplicateLeadGroups.size.toString(),Modifier.weight(1f));Stat("Invalid phones",invalidPhoneLeads.size.toString(),Modifier.weight(1f));Stat("Incomplete",incompleteLeads.size.toString(),Modifier.weight(1f))}}
 if(invalidPhoneLeads.isNotEmpty()||incompleteLeads.isNotEmpty())item{OutlinedButton(onClick={
    val exceptions=(invalidPhoneLeads+incompleteLeads).distinctBy{it.id}
    val csv=buildLeadReportCsv(exceptions,users)
    val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Lead Quality Exceptions");putExtra(Intent.EXTRA_TEXT,csv)}
    c.startActivity(Intent.createChooser(send,"Export lead quality exceptions CSV"))
 },modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Invalid + Incomplete Leads CSV")}}
 if(duplicateLeads.isNotEmpty())item{Column(Modifier.fillMaxWidth().background(Color.White,RoundedCornerShape(14.dp)).padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text("Possible duplicate leads",fontWeight=FontWeight.SemiBold,color=ink);Text("${duplicateLeadGroups.size} groups • ${duplicateLeads.size} records share the same phone and project. Records are not deleted automatically.",fontSize=11.sp,color=muted);duplicateLeadGroups.take(5).forEach{group->Text(group.joinToString(" / "){it.name}+" • "+group.first().phone+" • "+group.first().projectName,fontSize=11.sp,color=ink)};if(duplicateLeadGroups.size>5)Text("And ${duplicateLeadGroups.size-5} more groups.",fontSize=11.sp,color=muted);OutlinedButton(onClick={val csv=buildLeadReportCsv(duplicateLeads,users);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Possible Duplicate Leads");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Share duplicate leads CSV"))},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Duplicate Leads CSV")}}}

 item{OutlinedButton(onClick={val csv=buildLeadReportCsv(filteredAdminLeads,users);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"Starlette CRM Filtered Leads");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Share filtered leads CSV"))},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export filtered leads CSV")}}
 item{Tile("Distribute leads","Automatically distribute project leads among its assigned active callers",Icons.Default.Send){distributeProject=true}}
 if(leads.isEmpty())item{Text("No leads yet. Add a lead or import a CSV file.",color=muted)}
 items(filteredAdminLeads){lead->Surface(color=Color.White,shape=RoundedCornerShape(15.dp)){Column(Modifier.fillMaxWidth().padding(14.dp)){Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=lead.id in selectedLeadIds,onCheckedChange={checked->selectedLeadIds=if(checked)selectedLeadIds+lead.id else selectedLeadIds-lead.id});Column(Modifier.weight(1f)){Text(lead.name,fontWeight=FontWeight.SemiBold,color=ink);Text(lead.phone.ifBlank{"No phone"}+" • "+lead.projectName,fontSize=11.sp,color=muted)};Text(lead.status,color=violet,fontSize=11.sp)};Text(if(lead.assignedTo.isBlank())"Unassigned" else "Caller: "+(users.firstOrNull{it.id==lead.assignedTo}?.name?:lead.assignedTo),fontSize=11.sp,color=violet);if(lead.notes.isNotBlank())Text(lead.notes,fontSize=11.sp,color=muted);Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){TextButton(onClick={editLeadTarget=lead}){Text("Edit")};TextButton(onClick={leadStatusTarget=lead}){Text("Update status")};TextButton(onClick={deleteLeadTarget=lead}){Text("Delete",color=Color(0xFFD45B68))}}}}
 }
 }
 "Activity"->{
 val activityCategories=listOf("All activity","Leads","Accounts","Projects","Other")
 val filteredAudit=audit.filter{entry->
  val q=auditSearch.trim()
  val matchesSearch=q.isBlank()||entry.action.contains(q,true)||entry.createdAt.contains(q,true)
  val category=when{entry.action.contains("lead",true)||entry.action.contains("CSV",true)||entry.action.contains("distribut",true)->"Leads";entry.action.contains("account",true)||entry.action.contains("password",true)||entry.action.contains("caller",true)||entry.action.contains("Team Lead",true)->"Accounts";entry.action.contains("project",true)->"Projects";else->"Other"}
  matchesSearch&&(auditCategory=="All activity"||category==auditCategory)
 }
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Admin Activity Log",fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.weight(1f));TextButton(onClick={confirmClearAudit=true},enabled=audit.isNotEmpty()){Text("Clear log")}}}
 item{Text("Latest 200 activity entries are stored locally on this device; they are not yet shared across staff devices.",fontSize=12.sp,color=muted)}
 item{OutlinedTextField(value=auditSearch,onValueChange={auditSearch=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Search action or date")},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={if(auditSearch.isNotBlank())IconButton(onClick={auditSearch=""}){Icon(Icons.Default.Close,"Clear search")}else null})}
 item{Box{OutlinedButton(onClick={auditCategoryExpanded=true},modifier=Modifier.fillMaxWidth()){Text("Category: "+auditCategory);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=auditCategoryExpanded,onDismissRequest={auditCategoryExpanded=false}){activityCategories.forEach{option->DropdownMenuItem(text={Text(option)},onClick={auditCategory=option;auditCategoryExpanded=false})}}}}
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Showing ${filteredAudit.size} of ${audit.size} activities",fontSize=11.sp,color=muted,modifier=Modifier.weight(1f));TextButton(onClick={auditSearch="";auditCategory="All activity"}){Text("Clear filters")}}}
 item{OutlinedButton(onClick={val csv=buildActivityCsv(filteredAudit);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Activity Log");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Export activity log CSV"))},modifier=Modifier.fillMaxWidth(),enabled=filteredAudit.isNotEmpty()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Filtered Activity Log CSV")}}
 if(filteredAudit.isEmpty())item{Text(if(audit.isEmpty())"No activity recorded yet." else "No activity matches your search or category.",color=muted)}
 items(filteredAudit){entry->Surface(color=Color.White,shape=RoundedCornerShape(14.dp)){Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){Text(entry.action,fontSize=13.sp,fontWeight=FontWeight.Medium,color=ink);Text(entry.createdAt,fontSize=10.sp,color=violet)}}}
 }
 "Updates"->{
 item{Row(verticalAlignment=Alignment.CenterVertically){Text("Team Announcements",fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.weight(1f));Button(onClick={showNotice=true}){Text("+ New")}}}
 item{Text("Announcements are currently saved on this device only and are not delivered to other staff devices yet.",fontSize=12.sp,color=muted)}
 if(notices.isEmpty())item{Text("No announcements yet. Publish your first team update.",color=muted)}
 items(notices){noticeItem->Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Column(Modifier.fillMaxWidth().padding(15.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Row(verticalAlignment=Alignment.CenterVertically){Text(noticeItem.title,fontWeight=FontWeight.SemiBold,color=ink,modifier=Modifier.weight(1f));TextButton(onClick={notices=notices.filterNot{it.id==noticeItem.id};saveNotices(c,notices);record("Deleted announcement: ${noticeItem.title}")}){Text("Delete",color=Color(0xFFD45B68))}};Text(noticeItem.message,color=muted,fontSize=13.sp);Text(noticeItem.audience+" • "+noticeItem.createdAt,fontSize=10.sp,color=violet)}}}
 }
 "Reports"->{
 val reportStatuses=listOf("All statuses","New","Attempted","Connected","Not Connected","RNR","Call Busy","Follow-up","Schedule Call Back","Interested","Not Interested","Converted","Invalid")
 val reportLeads=leads.filter{(reportProjectFilter=="All projects"||it.projectName==reportProjectFilter)&&(reportStatusFilter=="All statuses"||it.status==reportStatusFilter)}
 val conversionBaseLeads=leads.filter{reportProjectFilter=="All projects"||it.projectName==reportProjectFilter}
 val reportMonthFormat=java.text.SimpleDateFormat("yyyy-MM",java.util.Locale.ROOT)
 val reportCurrentMonth=reportMonthFormat.format(java.util.Date())
 val reportLastMonth=java.util.Calendar.getInstance().apply{add(java.util.Calendar.MONTH,-1)}
 val reportLastMonthKey=reportMonthFormat.format(reportLastMonth.time)
 val periodConversions=conversionBaseLeads.filter{lead->lead.status=="Converted" && when(reportConversionPeriod){"This month"->lead.convertedAt.startsWith(reportCurrentMonth);"Last month"->lead.convertedAt.startsWith(reportLastMonthKey);else->lead.convertedAt.isNotBlank()}}
 val periodConversionRate=if(conversionBaseLeads.isEmpty())0 else periodConversions.size*100/conversionBaseLeads.size
 item{Text("Performance reports",fontWeight=FontWeight.Bold,fontSize=19.sp,color=ink)}
 item{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
 Box{OutlinedButton(onClick={reportProjectExpanded=true},modifier=Modifier.fillMaxWidth()){Text("Project: "+reportProjectFilter);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=reportProjectExpanded,onDismissRequest={reportProjectExpanded=false}){(listOf("All projects")+projects.map{it.name}).forEach{option->DropdownMenuItem(text={Text(option)},onClick={reportProjectFilter=option;reportProjectExpanded=false})}}}
 Box{OutlinedButton(onClick={reportStatusExpanded=true},modifier=Modifier.fillMaxWidth()){Text("Status: "+reportStatusFilter);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=reportStatusExpanded,onDismissRequest={reportStatusExpanded=false}){reportStatuses.forEach{option->DropdownMenuItem(text={Text(option)},onClick={reportStatusFilter=option;reportStatusExpanded=false})}}}
 Box{OutlinedButton(onClick={reportConversionPeriodExpanded=true},modifier=Modifier.fillMaxWidth()){Text("Conversion period: "+reportConversionPeriod);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=reportConversionPeriodExpanded,onDismissRequest={reportConversionPeriodExpanded=false}){listOf("All time","This month","Last month").forEach{option->DropdownMenuItem(text={Text(option)},onClick={reportConversionPeriod=option;reportConversionPeriodExpanded=false})}}}
 Row(verticalAlignment=Alignment.CenterVertically){Text("Showing ${reportLeads.size} of ${leads.size} leads",fontSize=11.sp,color=muted,modifier=Modifier.weight(1f));TextButton(onClick={reportProjectFilter="All projects";reportStatusFilter="All statuses";reportConversionPeriod="All time"}){Text("Clear filters")}}
 }}
 item{Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Stat("Total leads",reportLeads.size.toString(),Modifier.weight(1f));Stat("Assigned",reportLeads.count{it.assignedTo.isNotBlank()}.toString(),Modifier.weight(1f));Stat("Unassigned",reportLeads.count{it.assignedTo.isBlank()}.toString(),Modifier.weight(1f))}}
 item{Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){Text("Lead status breakdown",fontWeight=FontWeight.SemiBold,color=ink);val statusNames=listOf("New","Attempted","Connected","Not Connected","RNR","Call Busy","Follow-up","Schedule Call Back","Interested","Not Interested","Converted","Invalid");statusNames.forEach{status->Row(verticalAlignment=Alignment.CenterVertically){Text(status,color=muted,fontSize=12.sp,modifier=Modifier.weight(1f));Text(reportLeads.count{it.status==status}.toString(),fontWeight=FontWeight.Bold,color=ink)}}}}}
 item{
 Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){
 Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
 Text("Conversion Analytics",fontWeight=FontWeight.SemiBold,color=ink,fontSize=16.sp)
 Text("Based on the date each lead was marked Converted. This filter is independent of the lead-status filter above.",fontSize=11.sp,color=muted)
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
 Stat("Conversions",periodConversions.size.toString(),Modifier.weight(1f))
 Stat("Conversion rate","$periodConversionRate%",Modifier.weight(1f))
 Stat("Eligible leads",conversionBaseLeads.size.toString(),Modifier.weight(1f))
 }
 Text("Project-wise conversions • $reportConversionPeriod",fontWeight=FontWeight.SemiBold,color=ink,fontSize=13.sp)
 if(conversionBaseLeads.isEmpty()) Text("No leads match this project filter.",fontSize=11.sp,color=muted)
 projects.filter{reportProjectFilter=="All projects"||it.name==reportProjectFilter}.forEach{project->
 val base=conversionBaseLeads.filter{it.projectName==project.name}
 val converted=periodConversions.count{it.projectName==project.name}
 Row(verticalAlignment=Alignment.CenterVertically){
 Column(Modifier.weight(1f)){Text(project.name,fontSize=12.sp,fontWeight=FontWeight.Medium,color=ink);Text("$converted conversions • ${base.size} leads",fontSize=10.sp,color=muted)}
 Text(if(base.isEmpty())"—" else "${converted*100/base.size}%",fontSize=13.sp,fontWeight=FontWeight.Bold,color=violet)
 }
 }
 }
 }
 }
 item{Button(onClick={
 val rows=periodConversions.map{lead->listOf(lead.name,lead.phone,lead.projectName,users.firstOrNull{it.id==lead.assignedTo}?.name?: "Unassigned",lead.convertedAt,lead.notes).joinToString(","){csvCell(it)}}
 val header="Lead Name,Phone,Project,Assigned Caller,Converted At,Notes"
 val csv=(listOf(header)+rows).joinToString("\n")
 val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Conversion Report - $reportConversionPeriod");putExtra(Intent.EXTRA_TEXT,csv)}
 c.startActivity(Intent.createChooser(send,"Share conversion report"))
 },modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Conversion Report CSV")}}
 item{Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){Text("Project-wise lead summary",fontWeight=FontWeight.SemiBold,color=ink);if(projects.isEmpty())Text("No projects created yet.",color=muted,fontSize=12.sp);projects.forEach{project->val projectLeads=reportLeads.filter{it.projectName==project.name};Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(project.name,fontWeight=FontWeight.Medium,color=ink);Text(project.client,fontSize=11.sp,color=muted)};Column(horizontalAlignment=Alignment.End){Text(projectLeads.size.toString()+" leads",fontWeight=FontWeight.SemiBold,color=ink);Text(projectLeads.count{it.assignedTo.isNotBlank()}.toString()+" assigned",fontSize=11.sp,color=violet)}}}}}}
 item{
 Surface(color=Color.White,shape=RoundedCornerShape(16.dp)){
  Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
   Text("Caller-wise Performance",fontWeight=FontWeight.SemiBold,color=ink,fontSize=16.sp)
   val activeCallers=users.filter{it.role=="Caller"}
   if(activeCallers.isEmpty())Text("No caller accounts created yet.",fontSize=12.sp,color=muted)
   activeCallers.forEach{caller->
    val callerLeads=leads.filter{it.assignedTo==caller.id}
    val connectedCount=callerLeads.count{it.status in listOf("Connected","Interested","Not Interested","Converted","Follow-up","Schedule Call Back")}
    val convertedCount=callerLeads.count{it.status=="Converted"}
    val monthConverted=currentMonthConversions(callerLeads)
    val targetRemaining=(caller.target-monthConverted).coerceAtLeast(0)
    val targetProgress=if(caller.target>0)(monthConverted*100/caller.target).coerceAtMost(100) else 0
    val interestedCount=callerLeads.count{it.status=="Interested"}
    val callbackCount=callerLeads.count{it.status=="Schedule Call Back"}
    val connectRate=if(callerLeads.isEmpty())0 else connectedCount*100/callerLeads.size
    val conversionRate=if(callerLeads.isEmpty())0 else convertedCount*100/callerLeads.size
    Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){
      Column(Modifier.weight(1f)){Text(caller.name,fontWeight=FontWeight.SemiBold,color=ink);Text((if(caller.active)"Active caller" else "Inactive caller")+" • Target: "+if(caller.target>0)caller.target.toString() else "Not set",fontSize=10.sp,color=if(caller.active)violet else muted)}
      Column(horizontalAlignment=Alignment.End){Text("$convertedCount total converted",fontWeight=FontWeight.Bold,color=violet,fontSize=12.sp);Text(if(caller.target>0)"$monthConverted / ${caller.target} this month" else "Monthly target not set",fontSize=10.sp,color=muted)}
     }
     Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
      Stat("Assigned",callerLeads.size.toString(),Modifier.weight(1f))
      Stat("Connected",connectedCount.toString(),Modifier.weight(1f))
      Stat("Interested",interestedCount.toString(),Modifier.weight(1f))
     }
     Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
      Stat("Callbacks",callbackCount.toString(),Modifier.weight(1f))
      Stat("Connect rate","$connectRate%",Modifier.weight(1f))
      Stat("Conversion","$conversionRate%",Modifier.weight(1f))
      Stat("Month left",if(caller.target>0)targetRemaining.toString() else "—",Modifier.weight(1f))
      Stat("Target hit",if(caller.target>0)"$targetProgress%" else "—",Modifier.weight(1f))
     }
    }
    if(caller!=activeCallers.last())Divider(color=lavender)
   }
  }
 }
 }
 item{Button(onClick={
 val rows=users.filter{it.role=="Caller"}.map{caller->
  val assigned=leads.filter{it.assignedTo==caller.id}
  val connected=assigned.count{it.status in listOf("Connected","Interested","Not Interested","Converted","Follow-up","Schedule Call Back")}
  val interested=assigned.count{it.status=="Interested"}
  val converted=assigned.count{it.status=="Converted"}
  val callbacks=assigned.count{it.status=="Schedule Call Back"}
  val monthConverted=currentMonthConversions(assigned);val remaining=(caller.target-monthConverted).coerceAtLeast(0);val progress=if(caller.target>0)(monthConverted*100/caller.target).coerceAtMost(100) else 0
   listOf(caller.name,caller.id,if(caller.active)"Active" else "Inactive",assigned.size,connected,interested,converted,callbacks,if(assigned.isEmpty())0 else connected*100/assigned.size,if(assigned.isEmpty())0 else converted*100/assigned.size,monthConverted,caller.target,remaining,progress).joinToString(","){csvCell(it.toString())}
 }
 val csv=(listOf("Caller Name,Login ID,Account Status,Assigned Leads,Connected,Interested,Converted,Callbacks,Connect Rate %,Conversion Rate %,This Month Converted,Monthly Target,Target Remaining,Target Achievement %")+rows).joinToString("\n")
 val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"Starlette CRM Caller Performance");putExtra(Intent.EXTRA_TEXT,csv)}
 c.startActivity(Intent.createChooser(send,"Share caller performance CSV"))
 },modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Caller Performance CSV")}}
 item{Button(onClick={
 val rows=projects.map{project->
  val projectLeads=leads.filter{it.projectName==project.name}
  val callerIds=assignments.filter{it.projectName==project.name}.map{it.userId}.distinct()
  val converted=projectLeads.count{it.status=="Converted"}
  val leadName=users.firstOrNull{it.id==project.leadId}?.name?: "Unassigned"
  listOf(project.name,project.client,project.status,leadName,projectLeads.size,projectLeads.count{it.assignedTo.isNotBlank()},projectLeads.count{it.assignedTo.isBlank()},projectLeads.count{it.status=="Connected"},projectLeads.count{it.status=="Interested"},projectLeads.count{it.status=="Follow-up"},projectLeads.count{it.status=="Schedule Call Back"},converted,if(projectLeads.isEmpty())0 else converted*100/projectLeads.size,callerIds.size,callerIds.count{id->users.any{it.id==id&&it.active}}).joinToString(","){csvCell(it.toString())}
 }
 val header="Project,Client,Status,Team Lead,Total Leads,Assigned Leads,Unassigned Leads,Connected,Interested,Follow-ups,Callbacks,Converted,Conversion Rate %,Assigned Callers,Active Callers"
 val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"Starlette CRM Project Performance");putExtra(Intent.EXTRA_TEXT,(listOf(header)+rows).joinToString("\n"))}
 c.startActivity(Intent.createChooser(send,"Share project performance CSV"))
 },modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Project Performance CSV")}}
 item{Button(onClick={
 val rows=users.filter{it.role=="Team Lead"}.map{lead->
  val ownedProjects=projects.filter{it.leadId==lead.id}
  val projectNames=ownedProjects.map{it.name}.toSet()
  val teamAssignments=assignments.filter{it.leadId==lead.id}
  val callerIds=teamAssignments.map{it.userId}.distinct()
  val teamLeads=leads.filter{it.projectName in projectNames}
  val converted=teamLeads.count{it.status=="Converted"}
  listOf(lead.name,lead.id,if(lead.active)"Active" else "Inactive",ownedProjects.size,callerIds.size,callerIds.count{id->users.any{it.id==id&&it.active}},teamLeads.size,teamLeads.count{it.assignedTo.isNotBlank()},teamLeads.count{it.assignedTo.isBlank()},teamLeads.count{it.status=="Follow-up"},teamLeads.count{it.status=="Schedule Call Back"},converted,if(teamLeads.isEmpty())0 else converted*100/teamLeads.size).joinToString(","){csvCell(it.toString())}
 }
 val header="Team Lead,Login ID,Account Status,Projects,Assigned Callers,Active Callers,Total Leads,Assigned Leads,Unassigned Leads,Follow-ups,Callbacks,Converted,Conversion Rate %"
 val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"Starlette CRM Team Lead Performance");putExtra(Intent.EXTRA_TEXT,(listOf(header)+rows).joinToString("\n"))}
 c.startActivity(Intent.createChooser(send,"Share team lead performance CSV"))
 },modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Team Lead Performance CSV")}}
 item{Button(onClick={val csv=buildLeadReportCsv(reportLeads,users);val send=Intent(Intent.ACTION_SEND).apply{type="text/csv";putExtra(Intent.EXTRA_SUBJECT,"Starlette CRM Lead Report");putExtra(Intent.EXTRA_TEXT,csv)};c.startActivity(Intent.createChooser(send,"Share lead report"))},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export / Share Lead CSV")}}
 item{Text("These reports use leads saved on this device only. Cross-device lead sync, call-time tracking and attendance-based productivity reporting are not connected yet.",fontSize=11.sp,color=muted)}
 }
 }
 }
 if(add)AddDialog({add=false},creatingAccount,notice.takeIf{it.startsWith("Account creation failed:")}){n,r,email,p->
     if(creatingAccount)return@AddDialog
     creatingAccount=true
     notice=""
     Thread{
         val result=SupabaseAuth.createAccount(c,n,r,email,p)
         android.os.Handler(android.os.Looper.getMainLooper()).post{
             creatingAccount=false
             if(result.user!=null){
                 val created=result.user
                 change(users.filterNot{it.id==created.id}+created)
                 record("Created Supabase \${r} account: \${n} (\${email})")
                 notice="Account created in Supabase. The user can now sign in with this email and temporary password."
                 add=false
             }else notice="Account creation failed: "+(result.error?: "Unknown server error.")
         }
     }.start()
 }
 if(showNotice)NoticeDialog({showNotice=false}){title,message,audience->val stamp=java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",java.util.Locale.getDefault()).format(java.util.Date());notices=listOf(TeamNotice(System.currentTimeMillis().toString(),title,message,stamp,audience))+notices;saveNotices(c,notices);record("Published ${audience} announcement: ${title}");showNotice=false;notice="Announcement published on this device for: ${audience}."}
 if(showProject)ProjectDialog({showProject=false}){name,client->if(projects.any{it.name.equals(name,true)})notice="Project already exists." else{projects=projects+Project(name,client);saveProjects(c,projects);record("Created project: ${name} for ${client}");showProject=false}}
 if(editProjectTarget!=null)EditProjectDialog(editProjectTarget!!,{editProjectTarget=null}){name,client->val oldName=editProjectTarget!!.name;if(projects.any{it.name!=oldName&&it.name.equals(name,true)})notice="Project name already exists." else{projects=projects.map{if(it.name==oldName)it.copy(name=name,client=client)else it};leads=leads.map{if(it.projectName==oldName)it.copy(projectName=name)else it};assignments=assignments.map{if(it.projectName==oldName)it.copy(projectName=name)else it};saveProjects(c,projects);saveLeads(c,leads);saveAssignments(c,assignments);record("Edited project: ${oldName} → ${name}; linked leads and assignments updated");editProjectTarget=null;notice="Project updated. Linked leads and caller assignments were kept."}}
 if(showLead)LeadDialog(projects,{showLead=false}){name,phone,project,notes->val candidate=CrmLead(System.currentTimeMillis().toString(),name,phone,project,notes);if(leads.any{leadDuplicateKey(it)==leadDuplicateKey(candidate)}){notice="This phone number already exists in the selected project."}else{leads=leads+candidate;saveLeads(c,leads);record("Added lead: ${name} to ${project}");showLead=false;notice="Lead added."}}
 if(showImport)ImportLeadsDialog(projects,leads,{showImport=false}){fresh->if(fresh.isNotEmpty()){leads=leads+fresh;saveLeads(c,leads);record("Imported ${fresh.size} new leads after duplicate filtering");notice="${fresh.size} new leads imported. Existing and in-file duplicates were skipped."}else{notice="No new leads to import. All valid rows were duplicates."};showImport=false}
 if(distributeProject)DistributeLeadsDialog(projects,{distributeProject=false}){projectName->val eligible=assignments.filter{it.projectName==projectName}.mapNotNull{a->users.firstOrNull{it.id==a.userId&&it.role=="Caller"&&it.active}}.distinctBy{it.id};val pending=leads.filter{it.projectName==projectName&&it.assignedTo.isBlank()};if(eligible.isEmpty())notice="No active callers are assigned to this project." else if(pending.isEmpty())notice="No unassigned leads in this project." else{val counts=eligible.associate{it.id to leads.count{l->l.projectName==projectName&&l.assignedTo==it.id}}.toMutableMap();val updated=leads.map{l->if(l.projectName==projectName&&l.assignedTo.isBlank()){val target=eligible.minByOrNull{counts[it.id]?:0}!!;counts[target.id]=(counts[target.id]?:0)+1;l.copy(assignedTo=target.id)}else l};leads=updated;saveLeads(c,leads);record("Distributed ${pending.size} leads in ${projectName} among ${eligible.size} callers");notice="${pending.size} leads distributed among ${eligible.size} active callers."};distributeProject=false}

 if(confirmBulkDelete)AlertDialog(
    onDismissRequest={confirmBulkDelete=false},
    title={Text("Delete ${selectedLeadIds.size} selected leads?")},
    text={Text("This permanently removes the selected lead records from this device. This action cannot be undone. Export a backup first if you may need these records later.")},
    confirmButton={TextButton(onClick={
        val chosenIds=selectedLeadIds.intersect(leads.map{it.id}.toSet())
        val removedLeads=leads.filter{it.id in chosenIds}
        val removedCount=removedLeads.size
        notice="Deleting $removedCount leads from cloud…"
        Thread{
            val error=SupabaseAuth.deleteAdminLegacyRecords(c,"lead",removedLeads.map{it.id})
            android.os.Handler(android.os.Looper.getMainLooper()).post{
                if(error==null){
                    leads=leads.filterNot{it.id in chosenIds}
                    saveLeads(c,leads)
                    record("Bulk deleted $removedCount leads")
                    selectedLeadIds=emptySet()
                    confirmBulkDelete=false
                    notice="$removedCount selected leads deleted."
                }else{
                    notice="Cloud delete failed; all $removedCount leads were kept locally: $error"
                }
            }
        }.start()
    }){Text("Delete permanently",color=Color(0xFFD45B68))}},
    dismissButton={TextButton(onClick={confirmBulkDelete=false}){Text("Cancel")}}
 )
 if(showBulkLeadActions) {
    BulkLeadActionsDialog(
        count=leads.count{it.id in selectedLeadIds},
        users=users,
        enableDistribution=true,
        allowKeepAssignment=true,
        close={showBulkLeadActions=false},
        apply={callerId,status->
            val chosenIds=selectedLeadIds.intersect(leads.map{it.id}.toSet())
            val distributeEvenly=callerId=="__DISTRIBUTE__"
            val eligibleByProject=chosenIds.mapNotNull{id->leads.firstOrNull{it.id==id}?.projectName}.distinct().associateWith{projectName->
                assignments.filter{it.projectName==projectName}.mapNotNull{a->users.firstOrNull{it.id==a.userId&&it.role=="Caller"&&it.active}}.distinctBy{it.id}
            }
            val loadByCaller=users.filter{it.role=="Caller"}.associate{caller->caller.id to leads.count{it.assignedTo==caller.id}}.toMutableMap()
            var distributedCount=0
            leads=leads.map { lead ->
                if(lead.id in chosenIds) {
                    val changed=if(status=="No change") lead else withLeadStatus(lead,status,"")
                    if(distributeEvenly){
                        val eligible=eligibleByProject[lead.projectName].orEmpty()
                        if(eligible.isEmpty()) changed
                        else {
                            val target=eligible.minByOrNull{loadByCaller[it.id]?:0}!!
                            loadByCaller[target.id]=(loadByCaller[target.id]?:0)+1
                            distributedCount++
                            changed.copy(assignedTo=target.id)
                        }
                    } else if(callerId=="__KEEP__") changed else changed.copy(assignedTo=callerId)
                } else lead
            }
            saveLeads(c,leads)
            val callerLabel=if(distributeEvenly) "evenly across active project callers ($distributedCount distributed)" else if(callerId.isBlank()) "Unassigned" else (users.firstOrNull{it.id==callerId}?.name ?: callerId)
            record("Bulk updated ${chosenIds.size} leads: caller $callerLabel, status $status")
            selectedLeadIds=emptySet()
            showBulkLeadActions=false
            notice="Bulk action applied to ${chosenIds.size} leads."
        }
    )
}
 if(projectTarget!=null)AssignProjectDialog(projectTarget!!,users,{projectTarget=null}){leadId->val selectedProject=projectTarget!!;val validLead=users.any{it.id==leadId&&it.role=="Team Lead"&&it.active};val validProject=projects.any{it.name==selectedProject.name};val linkedTeams=teams.filter{it.projectName==selectedProject.name&&it.leadId!=leadId};val linkedAssignments=assignments.filter{it.projectName==selectedProject.name&&it.leadId!=leadId};if(!validLead)notice="Selected Team Lead is no longer active. Refresh and try again." else if(!validProject)notice="This project no longer exists. Refresh and try again." else if(selectedProject.leadId!=leadId&&(linkedTeams.isNotEmpty()||linkedAssignments.isNotEmpty()))notice="Remove existing teams and caller assignments before changing this project’s Team Lead." else{projects=projects.map{if(it.name==selectedProject.name)it.copy(leadId=leadId)else it};saveProjects(c,projects);record("Assigned project ${selectedProject.name} to Team Lead ${users.firstOrNull{it.id==leadId}?.name?:leadId}");notice="Project assigned to Team Lead."};projectTarget=null}
 if(showBulkTargetDialog)AlertDialog(onDismissRequest={showBulkTargetDialog=false},title={Text("Set monthly target for active callers")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text("This applies one monthly conversion target to all currently active Caller accounts. Existing targets will be replaced.",fontSize=12.sp,color=muted);OutlinedTextField(value=bulkTargetInput,onValueChange={bulkTargetInput=it.filter{ch->ch.isDigit()}.take(5)},label={Text("Monthly conversion target")},singleLine=true,modifier=Modifier.fillMaxWidth());Text("${users.count{it.role=="Caller"&&it.active}} active callers will be updated.",fontSize=11.sp,color=muted)}},confirmButton={Button(enabled=(bulkTargetInput.toIntOrNull()?:0)>0,onClick={val target=bulkTargetInput.toInt();val changed=users.map{if(it.role=="Caller"&&it.active)it.copy(target=target)else it};change(changed);record("Bulk monthly conversion target set to $target for ${users.count{it.role=="Caller"&&it.active}} active callers");showBulkTargetDialog=false;notice="Monthly target $target applied to ${users.count{it.role=="Caller"&&it.active}} active callers."}){Text("Apply target")}},dismissButton={TextButton(onClick={showBulkTargetDialog=false}){Text("Cancel")}})
 if(targetEdit!=null)CallerTargetDialog(targetEdit!!,{targetEdit=null}){target->val edited=targetEdit!!;profileSaving=true;Thread{val error=SupabaseAuth.updateProfile(c,edited.id,edited.name,edited.active,edited.permissions,target);android.os.Handler(android.os.Looper.getMainLooper()).post{profileSaving=false;if(error==null){change(users.map{if(it.id==edited.id)it.copy(target=target)else it});record("Updated caller target in Supabase: ${edited.name} = ${target}");notice="Caller target saved to Supabase."}else notice="Caller target update failed: $error";targetEdit=null}}.start()}
 if(showTeamCreate)CreateTeamDialog(users,projects,{showTeamCreate=false}){name,leadId,projectName->val validLeader=users.any{it.id==leadId&&it.role=="Team Lead"&&it.active};val validProject=projects.any{it.name==projectName&&it.leadId==leadId&&it.status=="Active"};val duplicate=teams.any{it.leadId==leadId&&it.projectName==projectName&&it.name.trim().equals(name.trim(),true)};if(!validLeader)notice="Selected Team Lead is no longer active. Refresh and try again." else if(!validProject)notice="Selected project is no longer active or assigned to this Team Lead." else if(duplicate)notice="A team with this name already exists in this project." else{val t=Team("TEAM-"+System.currentTimeMillis().toString(),name,leadId,projectName);teams=teams+t;saveTeams(c,teams);record("Created team "+name+" under "+leadId);notice="Team created successfully."};showTeamCreate=false}
  if(selectedTeamForCaller!=null)AssignCallerToTeamDialog(selectedTeamForCaller!!,users,assignments,{selectedTeamForCaller=null}){caller->val t=selectedTeamForCaller!!;val validCaller=users.any{it.id==caller.id&&it.role=="Caller"&&it.active};val validLead=users.any{it.id==t.leadId&&it.role=="Team Lead"&&it.active};val validProject=projects.any{it.name==t.projectName&&it.leadId==t.leadId&&it.status=="Active"};val validTeam=teams.any{it.id==t.id&&it.leadId==t.leadId&&it.projectName==t.projectName};val conflict=assignments.any{it.userId==caller.id&&!(it.leadId==t.leadId&&it.projectName==t.projectName&&(it.teamId.isBlank()||it.teamId==t.id))};if(!validCaller)notice="Selected Caller is no longer active. Refresh and try again." else if(!validLead||!validProject||!validTeam)notice="This Team, Team Lead or project is no longer active or valid." else if(conflict)notice="This Caller is already assigned to another project or team." else{assignments=assignments.filterNot{it.userId==caller.id}+Assignment(caller.id,t.leadId,t.projectName,t.id);saveAssignments(c,assignments);record("Assigned "+caller.name+" to "+t.name);notice=caller.name+" added to "+t.name+"."};selectedTeamForCaller=null}
  if(callerTarget!=null)AssignCallerDialog(callerTarget!!,users,projects,assignments.firstOrNull{it.userId==callerTarget!!.id},{callerTarget=null}){a->val validCaller=users.any{it.id==a.userId&&it.role=="Caller"&&it.active};val validLead=users.any{it.id==a.leadId&&it.role=="Team Lead"&&it.active};val validProject=projects.any{it.name==a.projectName&&it.leadId==a.leadId&&it.status=="Active"};val conflict=assignments.count{it.userId==a.userId}>1;if(!validCaller)notice="Selected Caller is no longer active. Refresh and try again." else if(!validLead||!validProject)notice="Selected Team Lead or active project is no longer valid." else if(conflict)notice="Caller has a conflicting assignment. Refresh and try again." else{assignments=assignments.filterNot{it.userId==a.userId}+a.copy(teamId="");saveAssignments(c,assignments);record("Assigned caller ${callerTarget!!.name} to project ${a.projectName} under Team Lead ${users.firstOrNull{it.id==a.leadId}?.name?:a.leadId}");notice="Caller assigned to Team Lead and project."};callerTarget=null}
 if(editTeamLeadTarget!=null)EditTeamLeadDialog(editTeamLeadTarget!!,profileSaving,{editTeamLeadTarget=null}){newName->
     val edited=editTeamLeadTarget!!
     profileSaving=true
     Thread {
         val error=SupabaseAuth.updateProfile(c,edited.id,newName,edited.active,edited.permissions,edited.target)
         android.os.Handler(android.os.Looper.getMainLooper()).post {
             profileSaving=false
             if(error==null){
                 change(users.map{if(it.id==edited.id)it.copy(name=newName)else it})
                 record("Updated Team Lead profile: $newName (${edited.id})")
                 editTeamLeadTarget=null
                 notice="Team Lead profile updated in Supabase."
             }else notice="Profile update failed: $error"
         }
     }.start()
 }
 if(selected!=null)PermissionDialog(selected!!,{selected=null}){perms->val edited=selected!!;profileSaving=true;Thread{val error=SupabaseAuth.updateProfile(c,edited.id,edited.name,edited.active,perms,edited.target);android.os.Handler(android.os.Looper.getMainLooper()).post{profileSaving=false;if(error==null){change(users.map{if(it.id==edited.id)it.copy(permissions=perms)else it});record("Updated permissions for Team Lead: ${edited.name} (${edited.id}) • ${perms.size} permissions enabled");notice="Team Lead permissions updated in Supabase."}else notice="Permission update failed: $error";selected=null}}.start()}
 if(resetTarget!=null)ResetPasswordDialog(resetTarget!!,{resetTarget=null}){pw->
      val target=resetTarget!!
      if(profileSaving)return@ResetPasswordDialog
      profileSaving=true
      Thread {
          val error=SupabaseAuth.adminResetPassword(c,target.id,pw)
          android.os.Handler(android.os.Looper.getMainLooper()).post {
              profileSaving=false
              if(error==null){
                  change(users.map{if(it.id==target.id)it.copy(pass=hash(pw))else it})
                  record("Reset Supabase Auth password for account: ${target.name} (${target.id})")
                  notice="Password reset successfully in Supabase Auth."
              }else notice="Password reset failed: $error"
              resetTarget=null
          }
      }.start()
  }
 if(removeTarget!=null)AlertDialog(onDismissRequest={if(!profileSaving)removeTarget=null},title={Text("Remove account?")},text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){Text("Permanently delete ${removeTarget!!.name}'s Supabase Auth account and CRM profile. Related cloud assignments and attendance will be cleaned up.");Text("This action cannot be undone.",fontSize=12.sp,color=Color(0xFFD45B68))}},confirmButton={TextButton(enabled=!profileSaving,onClick={
      val removed=removeTarget!!
      profileSaving=true
      Thread {
          val error=SupabaseAuth.adminDeleteUser(c,removed.id)
          android.os.Handler(android.os.Looper.getMainLooper()).post {
              profileSaving=false
              if(error==null){
                  change(users.filterNot{it.id==removed.id})
                  if(removed.role=="Caller"){
                      assignments=assignments.filterNot{it.userId==removed.id};saveAssignments(c,assignments)
                      leads=leads.map{if(it.assignedTo==removed.id)it.copy(assignedTo="")else it};saveLeads(c,leads)
                  }else if(removed.role=="Team Lead"){
                      val removedTeamIds=teams.filter{it.leadId==removed.id}.map{it.id}.toSet()
                      teams=teams.filterNot{it.leadId==removed.id};saveTeams(c,teams)
                      assignments=assignments.filterNot{it.leadId==removed.id}.map{if(it.teamId in removedTeamIds)it.copy(teamId="")else it};saveAssignments(c,assignments)
                      projects=projects.map{if(it.leadId==removed.id)it.copy(leadId="")else it};saveProjects(c,projects)
                  }
                  record("Deleted Supabase Auth account and cleaned CRM links: ${removed.name} (${removed.id})")
                  notice="Account permanently deleted from Supabase Auth and CRM."
              }else notice="Account deletion failed: $error"
              removeTarget=null
          }
      }.start()
  }){Text(if(profileSaving)"Removing…" else "Permanently delete",color=Color(0xFFD45B68))}},dismissButton={TextButton(enabled=!profileSaving,onClick={removeTarget=null}){Text("Cancel")}})
 if(editLeadTarget!=null)EditLeadDialog(editLeadTarget!!,projects,{editLeadTarget=null}){name,phone,project,notes->val updated=editLeadTarget!!.copy(name=name,phone=phone,projectName=project,notes=notes);if(leads.any{it.id!=updated.id&&leadDuplicateKey(it)==leadDuplicateKey(updated)}){notice="This phone number already exists in the selected project."}else{leads=leads.map{if(it.id==updated.id)updated else it};saveLeads(c,leads);record("Edited lead details: ${name} (${phone})");editLeadTarget=null;notice="Lead details updated."}}
  if(leadStatusTarget!=null)LeadStatusDialog(leadStatusTarget!!,{leadStatusTarget=null}){status,callbackAt->leads=leads.map{if(it.id==leadStatusTarget!!.id)withLeadStatus(it,status,callbackAt)else it};saveLeads(c,leads);record("Updated lead ${leadStatusTarget!!.name} status to ${status}");leadStatusTarget=null;notice="Lead status updated."}
 if(deleteLeadTarget!=null)AlertDialog(onDismissRequest={deleteLeadTarget=null},title={Text("Delete lead?")},text={Text("This permanently removes "+deleteLeadTarget!!.name+" from this device and Supabase.")},confirmButton={TextButton(onClick={val removedLead=deleteLeadTarget!!;notice="Deleting lead from cloud…";Thread{val error=SupabaseAuth.deleteAdminLegacyRecords(c,"lead",listOf(removedLead.id));android.os.Handler(android.os.Looper.getMainLooper()).post{if(error==null){leads=leads.filterNot{it.id==removedLead.id};saveLeads(c,leads);record("Deleted lead: ${removedLead.name}");deleteLeadTarget=null;notice="Lead ${removedLead.name} deleted."}else{notice="Cloud delete failed; ${removedLead.name} was kept locally: $error"}}}.start()}){Text("Delete",color=Color(0xFFD45B68))}},dismissButton={TextButton(onClick={deleteLeadTarget=null}){Text("Cancel")}})

  if(bulkAccountAction.isNotBlank()){
      val eligible=users.filter{u->val q=teamSearch.trim();(q.isBlank()||u.name.contains(q,true)||u.id.contains(q,true)||u.role.contains(q,true))&&(teamRoleFilter=="All roles"||u.role==teamRoleFilter)&&(teamStatusFilter=="All accounts"||(teamStatusFilter=="Active"&&u.active)||(teamStatusFilter=="Inactive"&&!u.active))&&(if(bulkAccountAction=="Activate")!u.active else u.active&&u.role!="Admin"&&u.id!=me.id)}
      AlertDialog(onDismissRequest={bulkAccountAction=""},title={Text("$bulkAccountAction ${eligible.size} accounts?")},text={Text(if(bulkAccountAction=="Activate") "This will activate all inactive accounts currently shown by your Team filters." else "This will deactivate eligible non-Admin accounts currently shown by your Team filters. Admin accounts and your own account remain protected.")},confirmButton={TextButton(enabled=eligible.isNotEmpty(),onClick={val action=bulkAccountAction;val activate=action=="Activate";val targets=eligible.toList();bulkAccountAction="";Thread{val succeeded=mutableSetOf<String>();val failed=mutableListOf<String>();targets.forEach{u->val error=SupabaseAuth.updateProfile(c,u.id,u.name,activate,u.permissions,u.target);if(error==null)succeeded.add(u.id)else failed.add(u.name+": "+error)};android.os.Handler(android.os.Looper.getMainLooper()).post{change(users.map{if(it.id in succeeded)it.copy(active=activate)else it});if(succeeded.isNotEmpty())record("Bulk $action accounts: ${succeeded.size} • ${succeeded.joinToString()}");notice="${succeeded.size} accounts ${if(activate)"activated" else "deactivated"} in Supabase.${if(failed.isEmpty())"" else " Failed: "+failed.joinToString("; ")}"}}.start()}){Text("Confirm $bulkAccountAction")}},dismissButton={TextButton(onClick={bulkAccountAction=""}){Text("Cancel")}})
  }
  if(confirmClearAudit)AlertDialog(onDismissRequest={confirmClearAudit=false},title={Text("Clear activity log?")},text={Text("This permanently removes all ${audit.size} locally stored activity records. Export the log first if you need an archive.")},confirmButton={TextButton(onClick={audit=emptyList();saveAudit(c,audit);auditSearch="";auditCategory="All activity";confirmClearAudit=false}){Text("Clear permanently",color=Color(0xFFD45B68))}},dismissButton={TextButton(onClick={confirmClearAudit=false}){Text("Cancel")}})
  if (cloudRestoreConfirm) {
      AlertDialog(
          onDismissRequest = { cloudRestoreConfirm = false },
          title = { Text("Restore cloud backup?") },
          text = { Text("This will replace the CRM data currently stored on this device with the latest secure Admin cloud snapshot. Export a local backup first if you need to preserve current device data.") },
          confirmButton = {
              TextButton(
                  onClick = {
                      cloudRestoreConfirm = false
                      cloudSyncing = true
                      cloudSyncMessage = "Downloading cloud backup…"
                      Thread({
                          val result = SupabaseAuth.downloadAdminSnapshot(c)
                          android.os.Handler(android.os.Looper.getMainLooper()).post {
                              cloudSyncing = false
                              when {
                                  result.second != null -> cloudSyncMessage = result.second!!
                                  result.first.isNullOrBlank() -> cloudSyncMessage = "No cloud backup was found."
                                  restoreBackupJson(c, result.first!!) -> {
                                      change(load(c))
                                      projects = loadProjects(c)
                                      assignments = loadAssignments(c)
                                      leads = loadLeads(c)
                                      notices = loadNotices(c)
                                      audit = loadAudit(c)
                                      record("Restored cloud backup")
                                      cloudSyncMessage = "Cloud backup restored successfully."
                                  }
                                  else -> cloudSyncMessage = "Cloud backup is invalid or incompatible. No data was changed."
                              }
                          }
                      }).start()
                  }
              ) { Text("Restore cloud data") }
          },
          dismissButton = {
              TextButton(onClick = { cloudRestoreConfirm = false }) { Text("Cancel") }
          }
      )
  }
  if(showSecurity)AdminPasswordDialog(me,{showSecurity=false}){newPassword->change(users.map{if(it.id==me.id)it.copy(pass=hash(newPassword))else it});record("Admin changed own password");showSecurity=false;notice="Admin password updated successfully."}
 if(showBackup)BackupDialog({showBackup=false},{raw->
     if(restoreBackupJson(c,raw)){
         change(load(c));projects=loadProjects(c);assignments=loadAssignments(c);leads=loadLeads(c);notices=loadNotices(c);audit=loadAudit(c)
         record("Restored CRM backup");showBackup=false;notice="Backup restored successfully. CRM data has been refreshed."
     }else{notice="Backup invalid or unsupported. No data was changed."}
 }){
     val send=Intent(Intent.ACTION_SEND).apply{type="application/json";putExtra(Intent.EXTRA_SUBJECT,"STARLETTE CRM Backup");putExtra(Intent.EXTRA_TEXT,createBackupJson(c))}
     c.startActivity(Intent.createChooser(send,"Export STARLETTE CRM backup"))
 }
  if(notice.isNotBlank())AlertDialog(onDismissRequest={notice=""},title={Text("Admin status")},text={Text(notice)},confirmButton={TextButton(onClick={notice=""}){Text("OK")}})
}

}

@Composable
private fun BackupDialog(close:()->Unit,restore:(String)->Unit,export:()->Unit){
    var raw by remember{mutableStateOf("")}
    var showRestore by remember{mutableStateOf(false)}
    var confirmRestore by remember{mutableStateOf(false)}
    val preview=remember(raw){
        try {
            val data=JSONObject(raw.trim())
            val requiredKeys=listOf("users","projects","assignments","leads","notices","audit")
            val optionalKeys=listOf("attendance","teams")
            val valid=data.optString("app")=="STARLETTE_CRM" && data.optInt("version")==1 &&
                requiredKeys.all{data.opt(it) is JSONArray} &&
                optionalKeys.all{!data.has(it) || data.opt(it) is JSONArray}
            if(valid) (requiredKeys+optionalKeys).associateWith{data.optJSONArray(it)?.length() ?: 0} else emptyMap()
        } catch(_:Exception){ emptyMap() }
    }
    val previewValid=preview.size==8 && raw.isNotBlank()
    AlertDialog(
        onDismissRequest=close,
        title={Text("Data backup & restore")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text("Create a portable backup of this device's CRM records, or inspect a backup before restoring it.",fontSize=12.sp,color=muted)
                Surface(color=lavender,shape=RoundedCornerShape(12.dp)){
                    Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text("Included in backup",fontWeight=FontWeight.SemiBold,color=ink)
                        Text("Accounts, projects, teams, caller assignments, leads, announcements, attendance and activity log.",fontSize=12.sp,color=muted)
                        Text("Keep backup files private: they may contain account login details and customer phone numbers.",fontSize=11.sp,color=Color(0xFFD45B68))
                    }
                }
                Button(onClick=export,modifier=Modifier.fillMaxWidth()){Text("Export backup")}
                OutlinedButton(onClick={showRestore=!showRestore},modifier=Modifier.fillMaxWidth()){Text(if(showRestore)"Hide restore field" else "Restore from backup")}
                if(showRestore){
                    Text("Paste the complete JSON backup. Current CRM data will only be replaced after your confirmation.",fontSize=11.sp,color=Color(0xFFD45B68))
                    OutlinedTextField(raw,{raw=it},modifier=Modifier.fillMaxWidth().height(150.dp),label={Text("Backup JSON")},minLines=4)
                    if(raw.isNotBlank()){
                        if(previewValid){
                            Text("Backup preview • Version 1",fontWeight=FontWeight.SemiBold,color=ink)
                            Text("Accounts: ${preview["users"]}  •  Projects: ${preview["projects"]}  •  Assignments: ${preview["assignments"]}",fontSize=11.sp,color=muted)
                            Text("Leads: ${preview["leads"]}  •  Announcements: ${preview["notices"]}  •  Attendance: ${preview["attendance"]}  •  Teams: ${preview["teams"]}",fontSize=11.sp,color=muted)
                            Text("Activity records: ${preview["audit"]}",fontSize=11.sp,color=muted)
                        }else Text("Backup format not recognised. Check that the complete STARLETTE_CRM JSON is pasted.",fontSize=11.sp,color=Color(0xFFD45B68))
                    }
                }
            }
        },
        confirmButton={if(showRestore)Button(enabled=previewValid,onClick={confirmRestore=true}){Text("Review restore")}else TextButton(onClick=close){Text("Close")}},
        dismissButton={TextButton(onClick=close){Text("Cancel")}}
    )
    if(confirmRestore)AlertDialog(
        onDismissRequest={confirmRestore=false},
        title={Text("Replace current CRM data?")},
        text={Text("You are about to replace locally stored accounts, projects, teams, assignments, leads, announcements, attendance and activity records with this backup. Older backups without team or attendance data remain supported. This cannot be undone. Export your current data first if needed.")},
        confirmButton={TextButton(onClick={confirmRestore=false;restore(raw.trim())}){Text("Confirm restore",color=Color(0xFFD45B68))}},
        dismissButton={TextButton(onClick={confirmRestore=false}){Text("Go back")}}
    )
}

@Composable
private fun CallerCloudPasswordDialog(close:()->Unit,save:(String)->Unit){
    var next by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=close,title={Text("Update account password")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Your active secure session verifies your account. Choose a new password of at least 8 characters.",fontSize=12.sp,color=muted)
        OutlinedTextField(next,{next=it;error=""},label={Text("New password")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        OutlinedTextField(confirm,{confirm=it;error=""},label={Text("Confirm new password")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        if(error.isNotBlank())Text(error,color=Color(0xFFD45B68),fontSize=12.sp)
    }},confirmButton={Button(enabled=next.length>=8&&confirm.isNotBlank(),onClick={if(next!=confirm)error="New passwords do not match." else save(next)}){Text("Update password")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}

@Composable
private fun AccountPasswordDialog(user:User,close:()->Unit,save:(String)->Unit){
    var current by remember{mutableStateOf("")};var next by remember{mutableStateOf("")};var confirm by remember{mutableStateOf("")};var error by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=close,title={Text("Account security")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Verify your current password before changing it.",fontSize=12.sp,color=muted)
        OutlinedTextField(current,{current=it;error=""},label={Text("Current password")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        OutlinedTextField(next,{next=it;error=""},label={Text("New password (8+ characters)")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        OutlinedTextField(confirm,{confirm=it;error=""},label={Text("Confirm new password")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        if(error.isNotBlank())Text(error,color=Color(0xFFD45B68),fontSize=12.sp)
    }},confirmButton={Button(enabled=current.isNotBlank()&&next.length>=8&&confirm.isNotBlank(),onClick={
        when{hash(current)!=user.pass->error="Current password is incorrect.";next!=confirm->error="New passwords do not match.";current==next->error="Choose a password different from the current one.";else->save(next)}
    }){Text("Update password")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}

@Composable
private fun AdminPasswordDialog(user:User,close:()->Unit,save:(String)->Unit){
    var current by remember{mutableStateOf("")}
    var next by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    AlertDialog(
        onDismissRequest=close,
        title={Text("Admin security")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Verify your current password before setting a new one.",fontSize=12.sp,color=muted)
                OutlinedTextField(current,{current=it;error=""},label={Text("Current password")},singleLine=true,visualTransformation=PasswordVisualTransformation())
                OutlinedTextField(next,{next=it;error=""},label={Text("New password (8+ characters)")},singleLine=true,visualTransformation=PasswordVisualTransformation())
                OutlinedTextField(confirm,{confirm=it;error=""},label={Text("Confirm new password")},singleLine=true,visualTransformation=PasswordVisualTransformation())
                if(error.isNotBlank())Text(error,color=Color(0xFFD45B68),fontSize=12.sp)
            }
        },
        confirmButton={
            Button(enabled=current.isNotBlank()&&next.length>=8&&confirm.isNotBlank(),onClick={
                when{
                    hash(current)!=user.pass->error="Current password is incorrect."
                    next!=confirm->error="New passwords do not match."
                    current==next->error="Choose a password different from the current one."
                    else->save(next)
                }
            }){Text("Update password")}
        },
        dismissButton={TextButton(onClick=close){Text("Cancel")}}
    )
}

@Composable
private fun NoticeDialog(close:()->Unit,publish:(String,String,String)->Unit){
    var title by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    var audience by remember{mutableStateOf("All")}
    var expanded by remember{mutableStateOf(false)}
    AlertDialog(
        onDismissRequest=close,
        title={Text("New team announcement")},
        text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
            OutlinedTextField(title,{title=it},label={Text("Announcement title")},singleLine=true,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(message,{message=it},label={Text("Message")},modifier=Modifier.fillMaxWidth(),minLines=3)
            Box{OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()){Text("Audience: $audience");Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){listOf("All","Team Leads","Callers").forEach{option->DropdownMenuItem(text={Text(option)},onClick={audience=option;expanded=false})}}}
            Text("Choose who can see this announcement in their workspace.",fontSize=11.sp,color=muted)
        }},
        confirmButton={Button(enabled=title.isNotBlank()&&message.isNotBlank(),onClick={publish(title.trim(),message.trim(),audience)}){Text("Publish")}},
        dismissButton={TextButton(onClick=close){Text("Cancel")}}
    )
}

@Composable
private fun EditProjectDialog(project:Project,close:()->Unit,save:(String,String)->Unit){
 var name by remember{mutableStateOf(project.name)}
 var client by remember{mutableStateOf(project.client)}
 AlertDialog(onDismissRequest=close,title={Text("Edit project")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  OutlinedTextField(name,{name=it},modifier=Modifier.fillMaxWidth(),label={Text("Project / campaign name")},singleLine=true)
  OutlinedTextField(client,{client=it},modifier=Modifier.fillMaxWidth(),label={Text("Client name")},singleLine=true)
  Text("Renaming also updates linked leads and caller assignments.",fontSize=11.sp,color=muted)
 }},confirmButton={Button(enabled=name.isNotBlank()&&client.isNotBlank(),onClick={save(name.trim(),client.trim())}){Text("Save changes")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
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
@Composable private fun CreateTeamDialog(users:List<User>,projects:List<Project>,close:()->Unit,create:(String,String,String)->Unit){
 var name by remember{mutableStateOf("")};val leaders=users.filter{it.role=="Team Lead"&&it.active};var leadId by remember{mutableStateOf(leaders.firstOrNull()?.id?:"")};var projectName by remember{mutableStateOf("")};var leadExpanded by remember{mutableStateOf(false)};var projectExpanded by remember{mutableStateOf(false)}
 val available=projects.filter{it.leadId==leadId&&it.status=="Active"}
 LaunchedEffect(leadId){if(available.none{it.name==projectName})projectName=""}
 AlertDialog(onDismissRequest=close,title={Text("Create new team")},text={Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
  OutlinedTextField(name,{name=it},modifier=Modifier.fillMaxWidth(),label={Text("Team name")},singleLine=true)
  Box{OutlinedButton(onClick={leadExpanded=true},modifier=Modifier.fillMaxWidth()){Text(leaders.firstOrNull{it.id==leadId}?.name?:"Select Team Leader")};DropdownMenu(expanded=leadExpanded,onDismissRequest={leadExpanded=false}){leaders.forEach{u->DropdownMenuItem(text={Text(u.name+" • "+u.id)},onClick={leadId=u.id;leadExpanded=false})}}}
  Box{OutlinedButton(onClick={projectExpanded=true},modifier=Modifier.fillMaxWidth(),enabled=available.isNotEmpty()){Text(projectName.ifBlank{"Select project"})};DropdownMenu(expanded=projectExpanded,onDismissRequest={projectExpanded=false}){available.forEach{p->DropdownMenuItem(text={Text(p.name)},onClick={projectName=p.name;projectExpanded=false})}}}
  if(leaders.isEmpty())Text("Create an active Team Leader account first.",color=Color(0xFFD45B68),fontSize=11.sp) else if(available.isEmpty())Text("Assign an active project to this Team Leader first.",fontSize=11.sp,color=muted)
 }},confirmButton={Button(enabled=name.trim().length>=2&&leadId.isNotBlank()&&projectName.isNotBlank(),onClick={create(name.trim(),leadId,projectName)}){Text("Create team")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}
@Composable private fun AssignCallerToTeamDialog(team:Team,users:List<User>,assignments:List<Assignment>,close:()->Unit,save:(User)->Unit){
 val available=users.filter{u->u.role=="Caller"&&u.active&&assignments.none{a->a.userId==u.id&&!(a.leadId==team.leadId&&a.projectName==team.projectName&&(a.teamId.isBlank()||a.teamId==team.id))}};var chosen by remember(team.id,available){mutableStateOf(available.firstOrNull()?.id?:"")};var expanded by remember{mutableStateOf(false)}
 AlertDialog(onDismissRequest=close,title={Text("Add caller • "+team.name)},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text("Team Leader: "+team.leadId+" • Project: "+team.projectName,fontSize=11.sp,color=muted)
  Box{OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth(),enabled=available.isNotEmpty()){Text(available.firstOrNull{it.id==chosen}?.name?:"Select active Caller")};DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){available.forEach{u->DropdownMenuItem(text={Text(u.name+" • "+u.id)},onClick={chosen=u.id;expanded=false})}}}
  if(available.isEmpty())Text("No unassigned active Caller accounts available. Create or free a Caller account first.",fontSize=11.sp,color=muted)
 }},confirmButton={Button(enabled=available.any{it.id==chosen},onClick={available.firstOrNull{it.id==chosen}?.let(save)}){Text("Add to team")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}
@Composable
private fun EditTeamLeadDialog(user:User,loading:Boolean,close:()->Unit,save:(String)->Unit){
    var name by remember(user.id){mutableStateOf(user.name)}
    AlertDialog(
        onDismissRequest={if(!loading)close()},
        title={Text("Edit Team Lead profile")},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Update the display name linked to this Supabase account.",fontSize=12.sp,color=muted)
            OutlinedTextField(value=name,onValueChange={name=it},label={Text("Full name")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!loading)
            Text("Login email and account ID remain unchanged.",fontSize=11.sp,color=muted)
            if(loading){CircularProgressIndicator(modifier=Modifier.size(22.dp),strokeWidth=2.dp);Text("Saving profile securely…",fontSize=12.sp,color=violet)}
        }},
        confirmButton={Button(enabled=name.trim().length>=2&&!loading,onClick={save(name.trim())}){Text(if(loading)"Saving…" else "Save changes")}},
        dismissButton={TextButton(enabled=!loading,onClick=close){Text("Cancel")}}
    )
}
@Composable private fun AddDialog(close:()->Unit,loading:Boolean,error:String?,create:(String,String,String,String)->Unit){
 var n by remember{mutableStateOf("")};var r by remember{mutableStateOf("Caller")};var email by remember{mutableStateOf("")};var p by remember{mutableStateOf("")};var confirm by remember{mutableStateOf("")}
 val cleanEmail=email.trim()
 val validEmail=android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()
 val ready=n.trim().length>=2&&validEmail&&p.length>=8&&p==confirm
 AlertDialog(onDismissRequest={if(!loading)close()},title={Text("Create Supabase account")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
 OutlinedTextField(n,{n=it},label={Text("Full name")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!loading)
 Row{FilterChip(r=="Team Lead",{r="Team Lead"},enabled=!loading,label={Text("Team Lead")});Spacer(Modifier.width(8.dp));FilterChip(r=="Caller",{r="Caller"},enabled=!loading,label={Text("Caller")})}
 OutlinedTextField(email,{email=it},label={Text("Email address (login)")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!loading)
 Text("This creates a real Supabase Auth login and CRM profile.",fontSize=11.sp,color=muted)
 OutlinedTextField(p,{p=it},label={Text("Temporary password (8+ chars)")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!loading,visualTransformation=PasswordVisualTransformation())
 OutlinedTextField(confirm,{confirm=it},label={Text("Confirm password")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!loading,visualTransformation=PasswordVisualTransformation())
 if(n.isNotBlank()&&n.trim().length<2)Text("Enter a name with at least 2 characters.",color=Color(0xFFD45B68),fontSize=12.sp)
 if(email.isNotBlank()&&!validEmail)Text("Enter a valid email address.",color=Color(0xFFD45B68),fontSize=12.sp)
 if(p.isNotEmpty()&&p.length<8)Text("Password must be at least 8 characters.",color=Color(0xFFD45B68),fontSize=12.sp)
 if(confirm.isNotEmpty()&&p!=confirm)Text("Passwords do not match.",color=Color(0xFFD45B68),fontSize=12.sp)
 if(!error.isNullOrBlank())Text(error,color=Color(0xFFD45B68),fontSize=12.sp)
 if(loading){CircularProgressIndicator(modifier=Modifier.size(24.dp),strokeWidth=2.dp);Text("Creating secure account…",fontSize=12.sp,color=violet)}
 }},confirmButton={Button(enabled=ready&&!loading,onClick={create(n.trim(),r,cleanEmail,p)}){Text(if(loading)"Creating…" else "Create account")}},dismissButton={TextButton(enabled=!loading,onClick=close){Text("Cancel")}})
 }
@Composable
private fun AttendanceCard(c:Context,me:User){
    var refresh by remember{mutableIntStateOf(0)}
    val row=remember(refresh){loadAttendance(c).lastOrNull{it.userId==me.id&&it.date==attendanceDate()}}
    val checkedIn=row!=null&&row.checkOut==0L
    val onBreak=row?.breakStart?.let{it>0L}?:false
    val now=System.currentTimeMillis()
    val worked=if(row==null)0L else ((if(row.checkOut>0L)row.checkOut else now)-row.checkIn-row.breakMs-(if(onBreak)now-row.breakStart else 0L)).coerceAtLeast(0L)
    Surface(color=Color.White,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){Text("My Attendance",fontWeight=FontWeight.Bold,color=ink,modifier=Modifier.weight(1f));Text(if(row==null)"Not checked in" else if(row.checkOut>0L)"Checked out" else if(onBreak)"On break" else "Working",fontSize=11.sp,fontWeight=FontWeight.Bold,color=violet)}
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Check-in",attendanceClock(row?.checkIn?:0L),Modifier.weight(1f));Stat("Working",attendanceDuration(worked),Modifier.weight(1f));Stat("Break",attendanceDuration((row?.breakMs?:0L)+(if(onBreak)now-(row?.breakStart?:now) else 0L)),Modifier.weight(1f))}
            if(row==null) Button(onClick={attendanceAction(c,me,"checkin");refresh++},modifier=Modifier.fillMaxWidth()){Text("Check in")}
            else if(row.checkOut==0L){
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
                    OutlinedButton(onClick={attendanceAction(c,me,if(onBreak)"break_end" else "break_start");refresh++},modifier=Modifier.weight(1f)){Text(if(onBreak)"End Break" else "Start Break")}
                    Button(onClick={attendanceAction(c,me,"checkout");refresh++},modifier=Modifier.weight(1f)){Text("Check out")}
                }
            }else Text("Today's attendance is complete.",fontSize=12.sp,color=muted)
        }
    }
}
@Composable
private fun AttendanceOverview(c:Context,users:List<User>){
    var refresh by remember{mutableIntStateOf(0)}
    var dateFilter by remember{mutableStateOf(attendanceDate())}
    var roleFilter by remember{mutableStateOf("All roles")}
    var search by remember{mutableStateOf("")}
    var roleExpanded by remember{mutableStateOf(false)}
    val allRows=remember(refresh){loadAttendance(c).sortedByDescending{it.checkIn}}
    val filtered=allRows.filter{entry->
        (dateFilter.isBlank()||entry.date==dateFilter.trim()) &&
        (roleFilter=="All roles"||entry.role==roleFilter) &&
        (search.isBlank()||entry.name.contains(search,true)||entry.userId.contains(search,true))
    }
    val working=filtered.count{it.checkOut==0L&&it.breakStart==0L}
    val onBreak=filtered.count{it.checkOut==0L&&it.breakStart>0L}
    val completed=filtered.count{it.checkOut>0L}
    Surface(color=Color.White,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){Text("Attendance Management",fontWeight=FontWeight.Bold,color=ink,modifier=Modifier.weight(1f));TextButton(onClick={refresh++}){Text("Refresh")}}
            OutlinedTextField(value=dateFilter,onValueChange={dateFilter=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Date filter (YYYY-MM-DD)")},placeholder={Text("Blank = all dates")},trailingIcon={if(dateFilter.isNotBlank())IconButton(onClick={dateFilter=""}){Icon(Icons.Default.Close,"Clear date")}else null})
            OutlinedTextField(value=search,onValueChange={search=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Search staff name or login ID")},leadingIcon={Icon(Icons.Default.Search,null)})
            Box{OutlinedButton(onClick={roleExpanded=true},modifier=Modifier.fillMaxWidth()){Text(roleFilter);Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=roleExpanded,onDismissRequest={roleExpanded=false}){listOf("All roles","Admin","Team Lead","Caller").forEach{option->DropdownMenuItem(text={Text(option)},onClick={roleFilter=option;roleExpanded=false})}}}
            Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){Stat("Working",working.toString(),Modifier.weight(1f));Stat("On break",onBreak.toString(),Modifier.weight(1f));Stat("Completed",completed.toString(),Modifier.weight(1f))}
            Row(verticalAlignment=Alignment.CenterVertically){Text("Showing ${filtered.size} of ${allRows.size} records",fontSize=11.sp,color=muted,modifier=Modifier.weight(1f));TextButton(onClick={dateFilter=attendanceDate();roleFilter="All roles";search=""}){Text("Today / Reset")}}
            OutlinedButton(onClick={shareAttendanceCsv(c,filtered)},modifier=Modifier.fillMaxWidth(),enabled=filtered.isNotEmpty()){Icon(Icons.Default.FileDownload,null);Spacer(Modifier.width(8.dp));Text("Export Filtered Attendance CSV")}
            if(filtered.isEmpty())Text("No attendance records match these filters.",fontSize=12.sp,color=muted)
            filtered.forEach{entry->
                val status=when{entry.checkOut>0L->"Checked out";entry.breakStart>0L->"On break";else->"Working"}
                val breakTotal=entry.breakMs+(if(entry.breakStart>0L)System.currentTimeMillis()-entry.breakStart else 0L)
                val workEnd=if(entry.checkOut>0L)entry.checkOut else System.currentTimeMillis()
                val workTotal=(workEnd-entry.checkIn-breakTotal).coerceAtLeast(0L)
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                        Text(entry.name,fontWeight=FontWeight.SemiBold,color=ink,fontSize=12.sp)
                        Text("${entry.role} • ${entry.date}",fontSize=10.sp,color=violet)
                        Text("${attendanceClock(entry.checkIn)} – ${attendanceClock(entry.checkOut)}  •  Work ${attendanceDuration(workTotal)}  •  Break ${attendanceDuration(breakTotal)}",fontSize=10.sp,color=muted)
                    }
                    Text(status,fontSize=10.sp,color=violet,fontWeight=FontWeight.Bold)
                }
                Divider(color=lavender)
            }
            Text("Attendance is stored on this device only; it is not yet synced with remote staff devices or the Admin dashboard.",fontSize=10.sp,color=muted)
        }
    }
}
@Composable
private fun TeamAttendanceOverview(c:Context,team:List<User>){
    var refresh by remember{mutableIntStateOf(0)}
    val teamIds=team.map{it.id}.toSet()
    val rows=remember(refresh,teamIds){loadAttendance(c).filter{it.date==attendanceDate()&&it.userId in teamIds}.sortedByDescending{it.checkIn}}
    Surface(color=Color.White,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){Text("Team Attendance • Today",fontWeight=FontWeight.Bold,color=ink,modifier=Modifier.weight(1f));TextButton(onClick={refresh++}){Text("Refresh")}}
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Working",rows.count{it.checkOut==0L&&it.breakStart==0L}.toString(),Modifier.weight(1f));Stat("On break",rows.count{it.checkOut==0L&&it.breakStart>0L}.toString(),Modifier.weight(1f));Stat("Completed",rows.count{it.checkOut>0L}.toString(),Modifier.weight(1f))}
            if(rows.isEmpty())Text("No team attendance found on this device today.",fontSize=12.sp,color=muted)
            rows.forEach{entry->
                val status=when{entry.checkOut>0L->"Checked out";entry.breakStart>0L->"On break";else->"Working"}
                Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(entry.name,fontWeight=FontWeight.SemiBold,color=ink,fontSize=12.sp);Text(attendanceClock(entry.checkIn)+" - "+attendanceClock(entry.checkOut),fontSize=10.sp,color=muted)};Text(status,fontSize=10.sp,fontWeight=FontWeight.Bold,color=violet)}
                Divider(color=lavender)
            }
            Text("Shows records stored on this device only.",fontSize=10.sp,color=muted)
        }
    }
}

private fun shareAttendanceCsv(c:Context,rows:List<AttendanceEntry>){
    fun csvCell(value:String):String = "\"" + value.replace("\"","\"\"") + "\""
    val csv=buildString {
        append("Name,Role,Date,Check In,Check Out,Break Minutes,Status\n")
        rows.sortedByDescending{it.checkIn}.forEach{entry->
            val status=when{entry.checkOut>0L->"Checked out";entry.breakStart>0L->"On break";else->"Working"}
            append(listOf(csvCell(entry.name),csvCell(entry.role),csvCell(entry.date),csvCell(attendanceClock(entry.checkIn)),csvCell(attendanceClock(entry.checkOut)),(entry.breakMs/60000L).toString(),csvCell(status)).joinToString(","))
            append("\n")
        }
    }
    val intent=android.content.Intent(android.content.Intent.ACTION_SEND).apply{type="text/csv";putExtra(android.content.Intent.EXTRA_SUBJECT,"STARLETTE Attendance Export");putExtra(android.content.Intent.EXTRA_TEXT,csv)}
    c.startActivity(android.content.Intent.createChooser(intent,"Share attendance CSV"))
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
    val availableProjects = projects.filter { it.leadId == leadId && it.status == "Active" }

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


@Composable
private fun LeadDialog(projects:List<Project>,close:()->Unit,save:(String,String,String,String)->Unit){
 var name by remember{mutableStateOf("")};var phone by remember{mutableStateOf("")};var project by remember{mutableStateOf(projects.firstOrNull()?.name?:"")};var notes by remember{mutableStateOf("")};var expanded by remember{mutableStateOf(false)}
 AlertDialog(onDismissRequest=close,title={Text("Add lead")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(name,{name=it},label={Text("Lead name")},singleLine=true);OutlinedTextField(phone,{phone=it},label={Text("Phone number")},singleLine=true);Box{OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth(),enabled=projects.isNotEmpty()){Text(project.ifBlank{"Select project"})};DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){projects.forEach{p->DropdownMenuItem(text={Text(p.name)},onClick={project=p.name;expanded=false})}}};OutlinedTextField(notes,{notes=it},label={Text("Notes (optional)")})}},confirmButton={Button(enabled=name.isNotBlank()&&phone.isNotBlank()&&project.isNotBlank(),onClick={save(name.trim(),phone.trim(),project,notes.trim())}){Text("Save lead")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}

private fun parseCsvRow(line:String):List<String> {
    val fields=mutableListOf<String>()
    val field=StringBuilder()
    var quoted=false
    var index=0
    while(index<line.length) {
        val ch=line[index]
        if(ch=='"') {
            if(quoted && index+1<line.length && line[index+1]=='"') {
                field.append('"')
                index++
            } else {
                quoted=!quoted
            }
        } else if(ch==',' && !quoted) {
            fields.add(field.toString().trim())
            field.setLength(0)
        } else {
            field.append(ch)
        }
        index++
    }
    fields.add(field.toString().trim())
    return fields
}

private fun parseLeadImportRows(raw:String,project:String,availableProjects:List<Project>):Pair<List<CrmLead>,Int> {
    val imported=mutableListOf<CrmLead>()
    var invalid=0
    val projectNames=availableProjects.map{it.name}
    raw.lineSequence().filter{it.isNotBlank()}.forEach { line ->
        val parts=parseCsvRow(line)
        if(parts.size>=2 && parts[0].equals("name",true) && parts[1].equals("phone",true)) return@forEach
        val phoneDigits=parts.getOrElse(1){""}.filter { it.isDigit() }
        val rowProject=parts.getOrElse(3){""}.trim().ifBlank{project}
        val matchedProject=projectNames.firstOrNull{it.equals(rowProject,true)}
        if(parts.size>=2 && parts[0].isNotBlank() && phoneDigits.length in 7..15 && matchedProject!=null) {
            imported.add(CrmLead(java.util.UUID.randomUUID().toString(),parts[0].trim(),parts[1].trim(),matchedProject,parts.getOrElse(2){""}))
        } else invalid++
    }
    return imported to invalid
}

@Composable
private fun ImportLeadsDialog(
    projects:List<Project>,
    existingLeads:List<CrmLead>,
    close:()->Unit,
    import:(List<CrmLead>)->Unit
) {
    var project by remember{mutableStateOf(projects.firstOrNull()?.name?:"")}
    var raw by remember{mutableStateOf("")}
    var expanded by remember{mutableStateOf(false)}
    val parsed=remember(raw,project,projects){parseLeadImportRows(raw,project,projects)}
    val importAnalysis=remember(parsed,existingLeads){
        val existingKeys=existingLeads.map{leadDuplicateKey(it)}.toSet()
        val seenInFile=mutableSetOf<String>()
        val fresh=mutableListOf<CrmLead>()
        var existingDuplicates=0
        var inFileDuplicates=0
        parsed.first.forEach { lead ->
            val key=leadDuplicateKey(lead)
            when {
                key in existingKeys -> existingDuplicates++
                !seenInFile.add(key) -> inFileDuplicates++
                else -> fresh.add(lead)
            }
        }
        Triple(fresh,existingDuplicates,inFileDuplicates)
    }
    val readyCount=importAnalysis.first.size
    val existingDuplicateCount=importAnalysis.second
    val inFileDuplicateCount=importAnalysis.third
    AlertDialog(
        onDismissRequest=close,
        title={Text("Import leads from CSV")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Paste CSV rows as Name,Phone,Notes,Project. Project column is optional: omit it to use the selected default project. Phone must contain 7–15 digits. Quoted fields can contain commas; doubled quotes are supported. Header row is optional.",fontSize=12.sp,color=muted)
                Box {
                    OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth(),enabled=projects.isNotEmpty()) {
                        Text(project.ifBlank{"Select project"})
                    }
                    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                        projects.forEach { p ->
                            DropdownMenuItem(text={Text(p.name)},onClick={project=p.name;expanded=false})
                        }
                    }
                }
                OutlinedTextField(
                    value=raw,
                    onValueChange={raw=it},
                    label={Text("CSV data")},
                    modifier=Modifier.fillMaxWidth().height(180.dp),
                    minLines=5
                )
                Text("Valid: ${parsed.first.size}  •  New: ${readyCount}  •  Existing duplicates: ${existingDuplicateCount}  •  CSV repeats: ${inFileDuplicateCount}  •  Invalid: ${parsed.second}",fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=if(parsed.second>0||existingDuplicateCount>0||inFileDuplicateCount>0)Color(0xFFD08A35) else violet)
                if(parsed.first.isNotEmpty()) {
                    Text("Preview: "+parsed.first.take(3).joinToString(" • "){"\${it.name} (\${it.phone})"},fontSize=11.sp,color=muted)
                }
            }
        },
        confirmButton={
            Button(enabled=readyCount>0&&projects.isNotEmpty(),onClick={import(importAnalysis.first)}) {
                Text("Import ${readyCount} new leads")
            }
        },
        dismissButton={TextButton(onClick=close){Text("Cancel")}}
    )
}

@Composable
private fun DistributeLeadsDialog(projects:List<Project>,close:()->Unit,distribute:(String)->Unit){
 var project by remember{mutableStateOf(projects.firstOrNull()?.name?:"")};var expanded by remember{mutableStateOf(false)}
 AlertDialog(onDismissRequest=close,title={Text("Distribute leads")},text={Column{Text("Unassigned leads will be distributed as evenly as possible among active callers assigned to this project.",fontSize=12.sp,color=muted);Spacer(Modifier.height(10.dp));Box{OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth(),enabled=projects.isNotEmpty()){Text(project.ifBlank{"Select project"})};DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){projects.forEach{p->DropdownMenuItem(text={Text(p.name)},onClick={project=p.name;expanded=false})}}}}},confirmButton={Button(enabled=project.isNotBlank(),onClick={distribute(project)}){Text("Distribute")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}

@Composable
private fun EditLeadDialog(lead:CrmLead,projects:List<Project>,close:()->Unit,save:(String,String,String,String)->Unit){
    var name by remember{mutableStateOf(lead.name)}
    var phone by remember{mutableStateOf(lead.phone)}
    var project by remember{mutableStateOf(lead.projectName)}
    var notes by remember{mutableStateOf(lead.notes)}
    var expanded by remember{mutableStateOf(false)}
    AlertDialog(onDismissRequest=close,title={Text("Edit lead details")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedTextField(name,{name=it},modifier=Modifier.fillMaxWidth(),label={Text("Lead name")},singleLine=true)
        OutlinedTextField(phone,{phone=it},modifier=Modifier.fillMaxWidth(),label={Text("Phone number")},singleLine=true)
        Box{OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()){Text(project.ifBlank{"Select project"});Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){projects.forEach{p->DropdownMenuItem(text={Text(p.name)},onClick={project=p.name;expanded=false})}}}
        OutlinedTextField(notes,{notes=it},modifier=Modifier.fillMaxWidth(),label={Text("Notes")},minLines=3,maxLines=5)
    }},confirmButton={Button(enabled=name.isNotBlank()&&phone.isNotBlank()&&project.isNotBlank(),onClick={save(name.trim(),phone.trim(),project,notes.trim())}){Text("Save changes")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}

@Composable
private fun LeadNotesDialog(lead:CrmLead,close:()->Unit,save:(String)->Unit){
    var notes by remember{mutableStateOf(lead.notes)}
    AlertDialog(
        onDismissRequest=close,
        title={Text("Edit lead notes")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(lead.name,fontWeight=FontWeight.SemiBold,color=ink)
                Text(lead.phone+" • "+lead.projectName,fontSize=12.sp,color=muted)
                OutlinedTextField(
                    value=notes,
                    onValueChange={notes=it},
                    modifier=Modifier.fillMaxWidth(),
                    label={Text("Notes")},
                    minLines=3,
                    maxLines=6
                )
            }
        },
        confirmButton={Button(onClick={save(notes.trim())}){Text("Save notes")}},
        dismissButton={TextButton(onClick=close){Text("Cancel")}}
    )
}

@Composable
private fun LeadStatusDialog(lead:CrmLead,close:()->Unit,save:(String,String)->Unit){
    val statuses=listOf("New","Attempted","Connected","Not Connected","RNR","Call Busy","Follow-up","Schedule Call Back","Interested","Not Interested","Converted","Invalid")
    var chosen by remember{mutableStateOf(lead.status)}
    var callbackDate by remember{mutableStateOf(lead.callbackAt.substringBefore(" ").takeIf{it.isNotBlank()}?:"")}
    var callbackTime by remember{mutableStateOf(lead.callbackAt.substringAfter(" ","").takeIf{it.isNotBlank()}?:"")}
    var callbackError by remember{mutableStateOf("")}
    AlertDialog(
        onDismissRequest=close,
        title={Text("Update lead status")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(lead.name,fontWeight=FontWeight.SemiBold,color=ink)
                if(chosen=="Schedule Call Back"){
                    OutlinedTextField(callbackDate,{callbackDate=it;callbackError=""},label={Text("Callback date (YYYY-MM-DD)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(callbackTime,{callbackTime=it;callbackError=""},label={Text("Callback time (HH:MM, 24-hour)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    if(callbackError.isNotBlank())Text(callbackError,color=Color(0xFFD45B68),fontSize=12.sp)
                }
                statuses.forEach{status->
                    Row(
                        modifier=Modifier.fillMaxWidth().clickable{chosen=status}.padding(vertical=4.dp),
                        verticalAlignment=Alignment.CenterVertically
                    ){
                        RadioButton(selected=chosen==status,onClick={chosen=status})
                        Text(status,fontSize=14.sp,color=ink)
                    }
                }
            }
        },
        confirmButton={Button(onClick={
            if(chosen=="Schedule Call Back" && !isValidFutureCallback(callbackDate,callbackTime)) callbackError="Choose a valid future date and time for the callback."
            else save(chosen,if(chosen=="Schedule Call Back") "$callbackDate $callbackTime" else "")
        }){Text("Save status")}},
        dismissButton={TextButton(onClick=close){Text("Cancel")}}
    )
}


@Composable
private fun BulkLeadActionsDialog(
    count:Int,
    users:List<User>,
    enableDistribution:Boolean=false,
    allowKeepAssignment:Boolean=false,
    close:()->Unit,
    apply:(String,String)->Unit
) {
    var callerId by remember { mutableStateOf(if(allowKeepAssignment)"__KEEP__" else "") }
    var status by remember { mutableStateOf("No change") }
    var callerExpanded by remember { mutableStateOf(false) }
    var statusExpanded by remember { mutableStateOf(false) }
    val callers=users.filter { it.role=="Caller" && it.active }
    val statusOptions=listOf("No change","New","Attempted","Connected","Not Connected","RNR","Call Busy","Follow-up","Interested","Not Interested","Converted","Invalid")
    AlertDialog(
        onDismissRequest=close,
        title={Text("Bulk actions • $count leads")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(if(enableDistribution) "Assign all selected leads to one caller, distribute evenly among active callers assigned to each project, or clear assignments. You can also update status." else "Assign all selected leads to one caller and optionally update their status. Choose Unassigned to clear current assignments.",fontSize=12.sp,color=muted)
                Box {
                    OutlinedButton(onClick={callerExpanded=true},modifier=Modifier.fillMaxWidth()) {
                        Text(when { callerId=="__KEEP__"->"Keep current assignment"; callerId.isBlank()->"Unassigned"; callerId=="__DISTRIBUTE__"->"Distribute evenly by project"; else->callers.firstOrNull{it.id==callerId}?.name ?: "Select caller" })
                        Icon(Icons.Default.ArrowDropDown,null)
                    }
                    DropdownMenu(expanded=callerExpanded,onDismissRequest={callerExpanded=false}) {
                        if(allowKeepAssignment) DropdownMenuItem(text={Text("Keep current assignment")},onClick={callerId="__KEEP__";callerExpanded=false})
                        DropdownMenuItem(text={Text("Unassigned")},onClick={callerId="";callerExpanded=false})
                        if(enableDistribution) DropdownMenuItem(text={Text("Distribute evenly by project")},onClick={callerId="__DISTRIBUTE__";callerExpanded=false})
                        callers.forEach { user ->
                            DropdownMenuItem(text={Text(user.name)},onClick={callerId=user.id;callerExpanded=false})
                        }
                    }
                }
                Box {
                    OutlinedButton(onClick={statusExpanded=true},modifier=Modifier.fillMaxWidth()) {
                        Text("Status: $status")
                        Icon(Icons.Default.ArrowDropDown,null)
                    }
                    DropdownMenu(expanded=statusExpanded,onDismissRequest={statusExpanded=false}) {
                        statusOptions.forEach { option ->
                            DropdownMenuItem(text={Text(option)},onClick={status=option;statusExpanded=false})
                        }
                    }
                }
            }
        },
        confirmButton={Button(onClick={apply(callerId,status)}){Text("Apply to $count leads")}},
        dismissButton={TextButton(onClick=close){Text("Cancel")}}
    )
}
