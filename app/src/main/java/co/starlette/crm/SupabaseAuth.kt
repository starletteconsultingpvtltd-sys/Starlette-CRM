package co.starlette.crm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal data class SupabaseLoginResult(
    val user: User?,
    val accessToken: String?,
    val refreshToken: String?,
    val error: String?
)

internal object SupabaseAuth {
    private fun request(path: String, method: String, token: String, body: String? = null): Pair<Int, String> {
        val connection = (URL(SupabaseConfig.PROJECT_URL + path).openConnection() as HttpURLConnection)
        connection.requestMethod = method
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.setRequestProperty("apikey", SupabaseConfig.PUBLISHABLE_KEY)
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.setRequestProperty("Accept", "application/json")
        if ((path.startsWith("/rest/v1/admin_data_snapshots") || path.startsWith("/rest/v1/leads") || path.startsWith("/rest/v1/assignments")) && method == "POST") {
            connection.setRequestProperty("Prefer", if (path.startsWith("/rest/v1/leads")) "resolution=merge-duplicates,return=representation" else "resolution=merge-duplicates,return=minimal")
        }
        if (path.startsWith("/rest/v1/leads") && method == "PATCH") {
            connection.setRequestProperty("Prefer", "return=representation")
        }
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        connection.disconnect()
        return status to response
    }

    fun signIn(context: Context, email: String, password: String): SupabaseLoginResult {
        return try {
            val (status, response) = request(
                "/auth/v1/token?grant_type=password",
                "POST",
                SupabaseConfig.PUBLISHABLE_KEY,
                JSONObject().put("email", email.trim()).put("password", password).toString()
            )
            val auth = JSONObject(response.ifBlank { "{}" })
            if (status !in 200..299) {
                val message = auth.optString("msg").ifBlank {
                    auth.optString("message").ifBlank { auth.optString("error_description", "Login failed.") }
                }
                return SupabaseLoginResult(null, null, null, message)
            }
            val access = auth.optString("access_token")
            val refresh = auth.optString("refresh_token")
            val authUser = auth.optJSONObject("user") ?: return SupabaseLoginResult(null, null, null, "Auth user details missing.")
            val userId = authUser.optString("id")
            if (access.isBlank() || userId.isBlank()) return SupabaseLoginResult(null, null, null, "Invalid authentication response.")

            val (profileStatus, profileBody) = request(
                "/rest/v1/profiles?select=id,full_name,role,active,target,permissions&id=eq.$userId",
                "GET",
                access
            )
            if (profileStatus !in 200..299) {
                return SupabaseLoginResult(null, null, null, "Signed in, but profile access failed ($profileStatus). Check the profiles table and RLS.")
            }
            val profiles = JSONArray(profileBody)
            if (profiles.length() == 0) {
                return SupabaseLoginResult(null, null, null, "No CRM profile found for this account. Ask the database Admin to add its profile.")
            }
            val profile = profiles.getJSONObject(0)
            val role = profile.optString("role")
            if (role !in setOf("Admin", "Team Lead", "Caller")) {
                return SupabaseLoginResult(null, null, null, "This account has no valid CRM role.")
            }
            if (!profile.optBoolean("active", true)) {
                return SupabaseLoginResult(null, null, null, "This CRM account is inactive.")
            }
            val permissionsJson = profile.optJSONArray("permissions") ?: JSONArray()
            val permissions = (0 until permissionsJson.length()).map { permissionsJson.optString(it) }.filter { it.isNotBlank() }.toSet()
            val crmUser = User(
                id = userId,
                name = profile.optString("full_name").ifBlank { authUser.optString("email") },
                role = role,
                pass = "",
                active = true,
                permissions = permissions,
                target = profile.optInt("target", 0)
            )
            context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE).edit()
                .putString("access_token", access)
                .putString("refresh_token", refresh)
                .putString("user_id", userId)
                .putString("crm_role", role)
                .apply()
            SupabaseLoginResult(crmUser, access, refresh, null)
        } catch (e: Exception) {
            SupabaseLoginResult(null, null, null, e.message ?: "Network error. Please try again.")
        }
    }


    fun createAccount(context: Context, fullName: String, role: String, email: String, password: String): SupabaseLoginResult {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            val access = prefs.getString("access_token", null)
                ?: return SupabaseLoginResult(null, null, null, "Admin session expired. Please sign in again.")
            if (prefs.getString("crm_role", "") != "Admin") {
                return SupabaseLoginResult(null, null, null, "Only Admin can create CRM accounts.")
            }
            if (fullName.isBlank() || email.isBlank() || password.length < 8 || role !in setOf("Team Lead", "Caller")) {
                return SupabaseLoginResult(null, null, null, "Enter a name, valid email, supported role and password of at least 8 characters.")
            }
            val body = JSONObject().put("full_name", fullName.trim()).put("role", role).put("email", email.trim()).put("password", password).toString()
            val (status, response) = request("/functions/v1/admin-create-user", "POST", access, body)
            val json = JSONObject(response.ifBlank { "{}" })
            if (status !in 200..299) {
                val message = json.optString("error").ifBlank { json.optString("message", "Account creation failed ($status).") }
                return SupabaseLoginResult(null, null, null, message)
            }
            val profile = json.optJSONObject("user") ?: return SupabaseLoginResult(null, null, null, "Server response did not include the created profile.")
            val id = profile.optString("id")
            if (id.isBlank()) return SupabaseLoginResult(null, null, null, "Created profile is missing its user ID.")
            val created = User(id, profile.optString("full_name", fullName.trim()), profile.optString("role", role), "", profile.optBoolean("active", true), emptySet(), profile.optInt("target", 0))
            SupabaseLoginResult(created, null, null, null)
        } catch (e: Exception) {
            SupabaseLoginResult(null, null, null, e.message ?: "Network error while creating account.")
        }
    }

    fun updateProfile(
        context: Context,
        userId: String,
        fullName: String,
        active: Boolean,
        permissions: Set<String>,
        target: Int
    ): String? {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            val access = prefs.getString("access_token", null)
                ?: return "Admin session expired. Sign in again."
            if (prefs.getString("crm_role", "") != "Admin") return "Only Admin can update CRM profiles."
            val permissionArray = JSONArray()
            permissions.sorted().forEach { permissionArray.put(it) }
            val body = JSONObject()
                .put("full_name", fullName.trim())
                .put("active", active)
                .put("permissions", permissionArray)
                .put("target", target)
            val (status, response) = request(
                "/rest/v1/profiles?id=eq.$userId",
                "PATCH",
                access,
                body.toString()
            )
            if (status !in 200..299) {
                val json = JSONObject(response.ifBlank { "{}" })
                json.optString("message").ifBlank {
                    json.optString("details").ifBlank { "Profile update failed ($status)." }
                }
            } else null
        } catch (e: Exception) {
            e.message ?: "Network error while updating profile."
        }
    }


    fun adminResetPassword(context: Context, userId: String, newPassword: String): String? {
        return adminAccountAction(context, "admin-reset-password", JSONObject()
            .put("user_id", userId).put("password", newPassword))
    }

    fun adminDeleteUser(context: Context, userId: String): String? {
        return adminAccountAction(context, "admin-delete-user", JSONObject().put("user_id", userId))
    }

    private fun adminAccountAction(context: Context, function: String, body: JSONObject): String? {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            val access = prefs.getString("access_token", null)
                ?: return "Admin session expired. Sign in again."
            if (prefs.getString("crm_role", "") != "Admin") return "Only Admin can manage accounts."
            val (status, response) = request("/functions/v1/$function", "POST", access, body.toString())
            if (status !in 200..299) {
                val json = JSONObject(response.ifBlank { "{}" })
                json.optString("error").ifBlank {
                    json.optString("message").ifBlank { "Account action failed ($status)." }
                }
            } else null
        } catch (e: Exception) {
            e.message ?: "Network error while contacting the account service."
        }
    }

    fun importLegacySnapshot(context: Context, snapshotJson: String): Pair<String?, String?> {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            val access = prefs.getString("access_token", null)
                ?: return null to "Admin session expired. Sign in again."
            if (prefs.getString("crm_role", "") != "Admin") return null to "Only Admin can import CRM data."
            val body = JSONObject().put("p_snapshot", JSONObject(snapshotJson))
            val (status, response) = request(
                "/rest/v1/rpc/admin_import_legacy_snapshot",
                "POST",
                access,
                body.toString()
            )
            if (status !in 200..299) {
                val json = JSONObject(response.ifBlank { "{}" })
                return null to json.optString("message").ifBlank {
                    json.optString("details").ifBlank { json.optString("hint").ifBlank { "Cloud import failed ($status)." } }
                }
            }
            val result = JSONObject(response.ifBlank { "{}" })
            val summary = "Imported • Projects ${result.optInt("projects")} • Teams ${result.optInt("teams")} • Leads ${result.optInt("leads")} • Assignments ${result.optInt("assignments")} • Skipped ${result.optInt("skipped")}"
            summary to null
        } catch (e: Exception) {
            null to (e.message ?: "Network error while importing CRM data.")
        }
    }

    fun deleteAdminLegacyRecords(context: Context, kind: String, keys: List<String>): String? {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            val access = prefs.getString("access_token", null)
                ?: return "Admin session expired. Sign in again."
            if (prefs.getString("crm_role", "") != "Admin") return "Only Admin can delete CRM records."
            if (kind !in setOf("project", "team", "lead")) return "Unsupported CRM record type."
            val cleanKeys = keys.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (cleanKeys.isEmpty()) return null
            if (cleanKeys.size > 500) return "Too many records in one delete request."
            val keyArray = JSONArray()
            cleanKeys.forEach { keyArray.put(it) }
            val body = JSONObject().put("p_kind", kind).put("p_keys", keyArray)
            val (status, response) = request(
                "/rest/v1/rpc/admin_delete_legacy_records",
                "POST",
                access,
                body.toString()
            )
            if (status !in 200..299) {
                val json = JSONObject(response.ifBlank { "{}" })
                json.optString("message").ifBlank {
                    json.optString("details").ifBlank { "Cloud delete failed ($status)." }
                }
            } else null
        } catch (e: Exception) {
            e.message ?: "Network error while deleting CRM records."
        }
    }

    fun uploadAdminSnapshot(context: Context, snapshotJson: String): String? {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            val access = prefs.getString("access_token", null)
                ?: return "Admin session expired. Sign in again."
            val payload = JSONObject()
                .put("owner_id", prefs.getString("user_id", null) ?: return "Admin user ID missing.")
                .put("snapshot", JSONObject(snapshotJson))
            val (status, response) = request(
                "/rest/v1/admin_data_snapshots?on_conflict=owner_id",
                "POST",
                access,
                JSONArray().put(payload).toString()
            )
            if (status !in 200..299) {
                val json = JSONObject(response.ifBlank { "{}" })
                json.optString("message").ifBlank {
                    json.optString("details").ifBlank { "Cloud backup failed ($status)." }
                }
            } else null
        } catch (e: Exception) {
            e.message ?: "Network error while uploading cloud backup."
        }
    }

    fun downloadAdminSnapshot(context: Context): Pair<String?, String?> {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            val access = prefs.getString("access_token", null)
                ?: return null to "Admin session expired. Sign in again."
            val userId = prefs.getString("user_id", null)
                ?: return null to "Admin user ID missing."
            val (status, response) = request(
                "/rest/v1/admin_data_snapshots?select=snapshot&owner_id=eq.$userId",
                "GET",
                access
            )
            if (status !in 200..299) {
                val json = JSONObject(response.ifBlank { "{}" })
                return null to json.optString("message").ifBlank {
                    json.optString("details").ifBlank { "Cloud backup download failed ($status)." }
                }
            }
            val rows = JSONArray(response)
            if (rows.length() == 0) return null to null
            val snapshot = rows.getJSONObject(0).optJSONObject("snapshot")
                ?: return null to "Cloud backup data is missing or corrupted."
            snapshot.toString() to null
        } catch (e: Exception) {
            null to (e.message ?: "Network error while downloading cloud backup.")
        }
    }

    fun syncTeamLeadLead(context: Context, teamLead: User, lead: CrmLead, callerId: String, localTeamId: String = ""): String? {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            if (prefs.getString("crm_role", "") != "Team Lead" || prefs.getString("user_id", "") != teamLead.id) return "Only the signed-in Team Lead can sync this lead."
            val access = prefs.getString("access_token", null) ?: return "Session expired. Sign in again."
            val projectName = java.net.URLEncoder.encode(lead.projectName, "UTF-8")
            val (projectStatus, projectBody) = request("/rest/v1/projects?select=id,name&name=eq.$projectName&owner_team_lead_id=eq.${teamLead.id}", "GET", access)
            if (projectStatus !in 200..299) return "Project lookup failed ($projectStatus)."
            val projectRows = JSONArray(projectBody)
            if (projectRows.length() == 0) return "This project is not available under your Team Lead account."
            if (projectRows.length() > 1) return "Multiple cloud projects match this project name under your account. Ask Admin to resolve the duplicate before syncing."
            val projectId = projectRows.getJSONObject(0).optString("id")
            if (projectId.isBlank()) return "Cloud project returned an invalid ID. Ask Admin to review the project mapping."
            val payload = JSONObject().put("client_id", lead.id).put("name", lead.name).put("phone", lead.phone)
                .put("project_id", projectId).put("notes", lead.notes).put("status", lead.status)
                .put("assigned_to", if (callerId.isBlank()) JSONObject.NULL else callerId)
                .put("callback_at", if (lead.callbackAt.isBlank()) JSONObject.NULL else lead.callbackAt)
                .put("converted_at", if (lead.convertedAt.isBlank()) JSONObject.NULL else lead.convertedAt)
            // Attach a unique matching legacy row before inserting, avoiding duplicates after Admin import.
            val encodedName = java.net.URLEncoder.encode(lead.name, "UTF-8")
            val encodedPhone = java.net.URLEncoder.encode(lead.phone, "UTF-8")
            val (legacyStatus, legacyBody) = request(
                "/rest/v1/leads?select=id&project_id=eq.$projectId&name=eq.$encodedName&phone=eq.$encodedPhone&client_id=is.null",
                "GET", access
            )
            if (legacyStatus !in 200..299) return "Legacy lead lookup failed ($legacyStatus)."
            val legacyRows = JSONArray(legacyBody)
            val serverLeadId: String
            if (legacyRows.length() > 1) {
                return "Multiple matching legacy leads found for ${lead.name}. Resolve duplicates before syncing."
            } else if (legacyRows.length() == 1) {
                serverLeadId = legacyRows.getJSONObject(0).optString("id")
                val (patchStatus, patchBody) = request("/rest/v1/leads?id=eq.$serverLeadId", "PATCH", access, payload.toString())
                if (patchStatus !in 200..299) return "Could not link the existing lead ($patchStatus): $patchBody"
            } else {
                val (leadStatus, leadBody) = request("/rest/v1/leads?on_conflict=client_id", "POST", access, JSONArray().put(payload).toString())
                if (leadStatus !in 200..299) {
                    val error = JSONObject(leadBody.ifBlank { "{}" })
                    return error.optString("message").ifBlank { error.optString("details", "Lead sync failed ($leadStatus).") }
                }
                val rows = JSONArray(leadBody)
                if (rows.length() == 0) return "Supabase returned no lead ID after saving."
                serverLeadId = rows.getJSONObject(0).optString("id")
            }
            if (callerId.isBlank()) {
                val (status, _) = request("/rest/v1/assignments?lead_id=eq.$serverLeadId", "DELETE", access)
                if (status !in 200..299) return "Lead saved, but caller allocation could not be cleared ($status)."
            } else {
                var cloudTeamId = ""
                if (localTeamId.isNotBlank()) {
                    val encodedTeamKey = java.net.URLEncoder.encode(localTeamId, "UTF-8")
                    val (teamStatus, teamBody) = request(
                        "/rest/v1/teams?select=id&legacy_key=eq.$encodedTeamKey&team_lead_id=eq.${teamLead.id}&project_id=eq.$projectId",
                        "GET", access
                    )
                    if (teamStatus !in 200..299) return "Lead saved, but team lookup failed ($teamStatus)."
                    val teamRows = JSONArray(teamBody)
                    if (teamRows.length() > 1) return "Multiple cloud teams match this Caller assignment. Ask Admin to resolve the team mapping."
                    if (teamRows.length() == 1) cloudTeamId = teamRows.getJSONObject(0).optString("id")
                }
                // Always write team_id, including JSON null, so moving a lead to
                // a project-level Caller allocation clears any previous team link.
                val assignment = JSONObject().put("caller_id", callerId).put("team_lead_id", teamLead.id)
                    .put("project_id", projectId).put("lead_id", serverLeadId)
                    .put("team_id", if (cloudTeamId.isBlank()) JSONObject.NULL else cloudTeamId)
                val (status, body) = request("/rest/v1/assignments?on_conflict=lead_id", "POST", access, JSONArray().put(assignment).toString())
                if (status !in 200..299) return "Lead saved, but caller assignment sync failed ($status): $body"
            }
            null
        } catch (e: Exception) { e.message ?: "Network error while syncing lead." }
    }
    fun downloadTeamLeadWorkspace(context: Context, teamLead: User): Pair<TeamLeadWorkspace?, String?> {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            if (prefs.getString("crm_role", "") != "Team Lead" || prefs.getString("user_id", "") != teamLead.id) {
                return null to "Only the signed-in Team Lead can refresh this workspace."
            }
            val access = prefs.getString("access_token", null) ?: return null to "Session expired. Sign in again."
            val (projectStatus, projectBody) = request(
                "/rest/v1/projects?select=id,name,client,status&owner_team_lead_id=eq.${teamLead.id}&order=name.asc",
                "GET", access
            )
            if (projectStatus !in 200..299) return null to "Project refresh failed ($projectStatus): $projectBody"
            val projectRows = JSONArray(projectBody)
            val projectById = linkedMapOf<String, Project>()
            val projectNameById = linkedMapOf<String, String>()
            for (i in 0 until projectRows.length()) {
                val row = projectRows.getJSONObject(i)
                val id = row.optString("id")
                val name = row.optString("name")
                if (id.isBlank() || name.isBlank() || projectNameById.values.any { it.equals(name, true) }) {
                    return null to "Cloud returned a missing or duplicate project mapping."
                }
                projectById[id] = Project(name, row.optString("client"), row.optString("status", "Active"), teamLead.id)
                projectNameById[id] = name
            }
            val (teamStatus, teamBody) = request(
                "/rest/v1/teams?select=id,name,project_id&team_lead_id=eq.${teamLead.id}",
                "GET", access
            )
            if (teamStatus !in 200..299) return null to "Team refresh failed ($teamStatus): $teamBody"
            val teamRows = JSONArray(teamBody)
            val teamById = linkedMapOf<String, Team>()
            for (i in 0 until teamRows.length()) {
                val row = teamRows.getJSONObject(i)
                val id = row.optString("id")
                val projectName = projectNameById[row.optString("project_id")]
                    ?: return null to "A cloud Team belongs to a project outside this Team Lead workspace."
                if (id.isBlank() || row.optString("name").isBlank() || teamById.containsKey(id)) {
                    return null to "Cloud returned an invalid or duplicate Team mapping."
                }
                teamById[id] = Team(id, row.optString("name"), teamLead.id, projectName)
            }
            val (assignmentStatus, assignmentBody) = request(
                "/rest/v1/assignments?select=caller_id,project_id,team_id&team_lead_id=eq.${teamLead.id}",
                "GET", access
            )
            if (assignmentStatus !in 200..299) return null to "Caller allocation refresh failed ($assignmentStatus): $assignmentBody"
            val assignmentRows = JSONArray(assignmentBody)
            val callerIds = linkedSetOf<String>()
            val assignmentKeys = linkedSetOf<String>()
            val assignments = mutableListOf<Assignment>()
            for (i in 0 until assignmentRows.length()) {
                val row = assignmentRows.getJSONObject(i)
                val callerId = row.optString("caller_id")
                val projectName = projectNameById[row.optString("project_id")]
                    ?: return null to "A Caller allocation belongs to a project outside this Team Lead workspace."
                val teamId = row.optString("team_id")
                if (callerId.isBlank() || (teamId.isNotBlank() && teamById[teamId]?.projectName != projectName)) {
                    return null to "Cloud returned an invalid Caller/team allocation."
                }
                callerIds.add(callerId)
                val key = "$callerId|$projectName|$teamId"
                if (assignmentKeys.add(key)) assignments.add(Assignment(callerId, teamLead.id, projectName, teamId))
            }
            val callers = mutableListOf<User>()
            if (callerIds.isNotEmpty()) {
                val filter = callerIds.joinToString(",")
                val (profileStatus, profileBody) = request(
                    "/rest/v1/profiles?select=id,full_name,role,active,target,permissions&id=in.($filter)",
                    "GET", access
                )
                if (profileStatus !in 200..299) return null to "Caller profile refresh failed ($profileStatus): $profileBody. Apply migration 0012 first."
                val profileRows = JSONArray(profileBody)
                val profileIds = linkedSetOf<String>()
                for (i in 0 until profileRows.length()) {
                    val row = profileRows.getJSONObject(i)
                    val id = row.optString("id")
                    if (id !in callerIds || row.optString("role") != "Caller" || id in profileIds) {
                        return null to "Cloud returned an invalid or duplicate Caller profile."
                    }
                    profileIds.add(id)
                    val permissionRows = row.optJSONArray("permissions") ?: JSONArray()
                    callers.add(User(id, row.optString("full_name"), "Caller", "", row.optBoolean("active", true),
                        (0 until permissionRows.length()).map { permissionRows.optString(it) }.filter { it.isNotBlank() }.toSet(),
                        row.optInt("target", 0)))
                }
                if (profileIds != callerIds) return null to "Some assigned Caller profiles are hidden by database access rules. Apply migration 0012."
            }
            val leads = mutableListOf<CrmLead>()
            for ((projectId, project) in projectById) {
                val encodedId = java.net.URLEncoder.encode(projectId, "UTF-8")
                val (leadStatus, leadBody) = request(
                    "/rest/v1/leads?select=id,client_id,name,phone,notes,status,assigned_to,callback_at,converted_at&project_id=eq.$encodedId&order=created_at.desc",
                    "GET", access
                )
                if (leadStatus !in 200..299) return null to "Lead refresh failed for ${project.name} ($leadStatus): $leadBody"
                val rows = JSONArray(leadBody)
                for (j in 0 until rows.length()) {
                    val row = rows.getJSONObject(j)
                    val stableId = row.optString("client_id").takeIf { it.isNotBlank() } ?: row.optString("id")
                    if (stableId.isBlank()) return null to "A cloud lead is missing its stable ID."
                    val assignedTo = row.optString("assigned_to")
                    if (assignedTo.isNotBlank() && assignedTo !in callerIds) {
                        return null to "A project lead is assigned to a Caller outside the Team Lead allocation list."
                    }
                    leads.add(CrmLead(stableId, row.optString("name"), row.optString("phone"), project.name,
                        row.optString("notes"), row.optString("status", "New"), assignedTo,
                        row.optString("callback_at"), row.optString("converted_at")))
                }
            }
            val duplicateLeadIds = leads.groupBy { it.id }.filterValues { it.size > 1 }.keys
            if (duplicateLeadIds.isNotEmpty()) return null to "Duplicate cloud lead mappings found (${duplicateLeadIds.size})."
            TeamLeadWorkspace(projectById.values.toList(), teamById.values.toList(), assignments, callers, leads) to null
        } catch (e: Exception) {
            null to (e.message ?: "Network error while refreshing Team Lead workspace.")
        }
    }

    fun downloadTeamLeadProjectLeads(context: Context, teamLead: User): Pair<List<CrmLead>?, String?> {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            if (prefs.getString("crm_role", "") != "Team Lead" || prefs.getString("user_id", "") != teamLead.id) {
                return null to "Only the signed-in Team Lead can refresh project leads."
            }
            val access = prefs.getString("access_token", null) ?: return null to "Session expired. Sign in again."
            val (projectStatus, projectBody) = request(
                "/rest/v1/projects?select=id,name&owner_team_lead_id=eq.${teamLead.id}&status=eq.Active",
                "GET", access
            )
            if (projectStatus !in 200..299) return null to "Project refresh failed ($projectStatus)."
            val projects = JSONArray(projectBody)
            val refreshed = mutableListOf<CrmLead>()
            for (i in 0 until projects.length()) {
                val project = projects.getJSONObject(i)
                val projectId = project.optString("id")
                val projectName = project.optString("name")
                if (projectId.isBlank() || projectName.isBlank()) return null to "Cloud returned an invalid project mapping."
                val (leadStatus, leadBody) = request(
                    "/rest/v1/leads?select=id,client_id,name,phone,notes,status,assigned_to,callback_at,converted_at&project_id=eq.$projectId&order=created_at.desc",
                    "GET", access
                )
                if (leadStatus !in 200..299) return null to "Lead refresh failed for $projectName ($leadStatus)."
                val rows = JSONArray(leadBody)
                for (j in 0 until rows.length()) {
                    val row = rows.getJSONObject(j)
                    val stableId = row.optString("client_id").takeIf { it.isNotBlank() } ?: row.optString("id")
                    if (stableId.isBlank()) return null to "A cloud lead is missing its stable ID."
                    refreshed.add(CrmLead(
                        stableId, row.optString("name"), row.optString("phone"), projectName,
                        row.optString("notes"), row.optString("status", "New"), row.optString("assigned_to"),
                        row.optString("callback_at"), row.optString("converted_at")
                    ))
                }
            }
            val duplicates = refreshed.groupBy { it.id }.filterValues { it.size > 1 }.keys
            if (duplicates.isNotEmpty()) return null to "Duplicate cloud lead mappings found (${duplicates.size}). Ask Admin to resolve them."
            refreshed to null
        } catch (e: Exception) {
            null to (e.message ?: "Network error while refreshing Team Lead project leads.")
        }
    }

    fun downloadCallerAssignedLeads(context: Context, caller: User): Pair<List<CrmLead>?, String?> {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            if (prefs.getString("crm_role", "") != "Caller" || prefs.getString("user_id", "") != caller.id) return null to "Only the signed-in Caller can refresh assigned leads."
            val access = prefs.getString("access_token", null) ?: return null to "Session expired. Sign in again."
            val (projectStatus, projectBody) = request("/rest/v1/projects?select=id,name,client,status", "GET", access)
            if (projectStatus !in 200..299) return null to "Project refresh failed ($projectStatus)."
            val projectNames = mutableMapOf<String, String>()
            val projectRows = JSONArray(projectBody)
            for (i in 0 until projectRows.length()) {
                val row = projectRows.getJSONObject(i)
                projectNames[row.optString("id")] = row.optString("name")
            }
            val (leadStatus, leadBody) = request("/rest/v1/leads?select=id,client_id,name,phone,project_id,notes,status,assigned_to,callback_at,converted_at&assigned_to=eq.${caller.id}&order=created_at.desc", "GET", access)
            if (leadStatus !in 200..299) return null to "Assigned leads refresh failed ($leadStatus)."
            val rows = JSONArray(leadBody)
            val result = mutableListOf<CrmLead>()
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val projectName = projectNames[row.optString("project_id")] ?: continue
                val stableId = row.optString("client_id").takeIf { it.isNotBlank() } ?: row.optString("id")
                result.add(CrmLead(stableId, row.optString("name"), row.optString("phone"), projectName, row.optString("notes"), row.optString("status", "New"), row.optString("assigned_to"), row.optString("callback_at"), row.optString("converted_at")))
            }
            // Stable client IDs are the local identity used by the Caller workspace.
            // Refuse an ambiguous refresh instead of rendering or editing duplicate mappings.
            val duplicateIds = result.groupBy { it.id }.filterValues { it.size > 1 }.keys
            if (duplicateIds.isNotEmpty()) {
                return null to "Duplicate cloud lead IDs found (" + duplicateIds.size + "). Ask Admin to resolve the duplicate mapping before refreshing."
            }
            // Return only Caller-owned lead data. Never replace shared projects or
            // Admin/Team Lead assignment records from a Caller-scoped refresh.
            result to null
        } catch (e: Exception) { null to (e.message ?: "Network error while refreshing assigned leads.") }
    }

    fun syncCallerLead(context: Context, caller: User, lead: CrmLead): String? {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            if (prefs.getString("crm_role", "") != "Caller" || prefs.getString("user_id", "") != caller.id) return "Only the signed-in Caller can sync assigned leads."
            val access = prefs.getString("access_token", null) ?: return "Session expired. Sign in again."
            val leadKey = java.net.URLEncoder.encode(lead.id, "UTF-8")
            val (lookupStatus, lookupBody) = request("/rest/v1/leads?select=id,assigned_to&client_id=eq.$leadKey", "GET", access)
            if (lookupStatus !in 200..299) return "Cloud lead lookup failed ($lookupStatus)."
            var rows = JSONArray(lookupBody)
            if (rows.length() == 0) {
                val (legacyStatus, legacyBody) = request("/rest/v1/leads?select=id,assigned_to&id=eq.$leadKey", "GET", access)
                if (legacyStatus !in 200..299) return "Cloud lead lookup failed ($legacyStatus)."
                rows = JSONArray(legacyBody)
            }
            if (rows.length() == 0) return "Lead is not linked to a cloud record yet. Ask your Team Lead to sync assignments."
            if (rows.length() > 1) return "Duplicate cloud lead mapping found. Ask your Team Lead to resolve it."
            val row = rows.getJSONObject(0)
            if (row.optString("assigned_to") != caller.id) return "This lead is not assigned to your Caller account in cloud."
            val payload = JSONObject().put("status", lead.status).put("notes", lead.notes)
                .put("callback_at", if (lead.callbackAt.isBlank()) JSONObject.NULL else lead.callbackAt)
                .put("converted_at", if (lead.convertedAt.isBlank()) JSONObject.NULL else lead.convertedAt)
            val serverId = row.optString("id")
            // Re-check assignment in the UPDATE itself to close the lookup/update race:
            // if Admin/Team Lead reassigns the lead after lookup, this PATCH must not write it.
            val (status, body) = request("/rest/v1/leads?id=eq.$serverId&assigned_to=eq.${caller.id}", "PATCH", access, payload.toString())
            if (status !in 200..299) {
                val error = JSONObject(body.ifBlank { "{}" })
                return error.optString("message").ifBlank { error.optString("details").ifBlank { "Cloud update failed ($status)." } }
            }
            if (JSONArray(body).length() == 0) return "Lead assignment changed before the update. Refresh your assigned leads."
            null
        } catch (e: Exception) { e.message ?: "Network error while syncing Caller lead." }
    }
    fun updateOwnPassword(context: Context, newPassword: String): String? {
        return try {
            val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
            val access = prefs.getString("access_token", null) ?: return "Session expired. Sign in again."
            val userId = prefs.getString("user_id", null) ?: return "Signed-in user is missing. Sign in again."
            if (prefs.getString("crm_role", "") != "Caller") return "Only the signed-in Caller can update this password."
            if (newPassword.length < 8) return "Password must contain at least 8 characters."
            val (status, response) = request("/auth/v1/user", "PUT", access, JSONObject().put("password", newPassword).toString())
            if (status !in 200..299) {
                val json = JSONObject(response.ifBlank { "{}" })
                json.optString("msg").ifBlank { json.optString("message").ifBlank { json.optString("error_description").ifBlank { "Password update failed ($status)." } } }
            } else {
                val updated = JSONObject(response.ifBlank { "{}" })
                if (updated.optString("id").isNotBlank() && updated.optString("id") != userId) "Password response user did not match the signed-in account." else null
            }
        } catch (e: Exception) { e.message ?: "Network error while updating password." }
    }

    fun signOut(context: Context) {
        val prefs = context.getSharedPreferences("supabase_session", Context.MODE_PRIVATE)
        val token = prefs.getString("access_token", null)
        if (!token.isNullOrBlank()) {
            try { request("/auth/v1/logout", "POST", token, "{}") } catch (_: Exception) { }
        }
        prefs.edit().clear().apply()
    }
}
