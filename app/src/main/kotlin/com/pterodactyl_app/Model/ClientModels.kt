package com.pterodactyl_app.model

import com.google.gson.annotations.SerializedName

data class UserData(@SerializedName("attributes") val attributes: UserAttributes?)
data class UserAttributes(val username: String = "", val email: String = "")

data class ServerListData(val data: List<ServerEntry> = emptyList())
data class ServerEntry(val attributes: Server = Server())
data class Server(
    val uuid: String = "", val identifier: String = "", val name: String = "",
    val description: String = "",
    @SerializedName("is_suspended") val suspended: Boolean = false,
    @SerializedName("server_owner") val owner: Boolean = false,
    val node: String? = null, val limits: ServerLimits? = null
)
data class ServerLimits(val memory: Int = 0, val disk: Int = 0, val cpu: Int = 0)

data class ResourceData(val attributes: ResourceAttributes?)
data class ResourceAttributes(
    @SerializedName("current_state") val state: String = "",
    val resources: Resources = Resources()
)
data class Resources(
    @SerializedName("memory_bytes") val memory: Long = 0,
    @SerializedName("cpu_absolute") val cpu: Double = 0.0,
    @SerializedName("disk_bytes") val disk: Long = 0
)

data class PowerBody(val signal: String)
data class CommandBody(val command: String)
data class FolderBody(val root: String, val name: String)
data class DeleteBody(val root: String, val files: List<String>)
data class BackupBody(val name: String)
data class CreateDatabaseBody(val database: String, val remote: String)
data class CreateSubuserBody(val email: String, val permissions: List<String>)
data class CreateScheduleBody(
    val name: String,
    @SerializedName("is_active") val active: Boolean,
    val minute: String, val hour: String,
    @SerializedName("day_of_month") val dayOfMonth: String,
    val month: String,
    @SerializedName("day_of_week") val dayOfWeek: String
)
data class UpdateVariableBody(val key: String, val value: String)

data class FileListData(val data: List<FileEntry> = emptyList())
data class FileEntry(val attributes: FileItem = FileItem())
data class FileItem(
    val name: String = "",
    @SerializedName("is_directory") val isDirectory: Boolean = false,
    @SerializedName("is_file") val isFile: Boolean = true,
    val mimetype: String = "",
    val size: Long = 0,
    @SerializedName("modified_at") val modified: String? = null
) {
    val isDir: Boolean
        get() = isDirectory || mimetype.startsWith("inode/directory")
}


data class DatabaseListData(val data: List<DatabaseEntry> = emptyList())
data class DatabaseEntry(val attributes: DatabaseItem = DatabaseItem())
data class DatabaseItem(
    val id: String = "",
    val name: String = "",
    val username: String = "",
    val host: DbHost? = null
)
data class DbHost(val address: String = "", val port: Int = 0)

data class SubuserListData(val data: List<SubuserEntry> = emptyList())
data class SubuserEntry(val attributes: SubuserItem = SubuserItem())
data class SubuserItem(val uuid: String = "", val username: String = "", val email: String = "")

data class ScheduleListData(val data: List<ScheduleEntry> = emptyList())
data class ScheduleEntry(val attributes: ScheduleItem = ScheduleItem())
data class ScheduleItem(
    val id: Int = 0, val name: String = "",
    @SerializedName("is_active") val active: Boolean = false,
    @SerializedName("next_run_at") val nextRun: String? = null
)

data class BackupListData(val data: List<BackupEntry> = emptyList())
data class BackupEntry(val attributes: BackupItem = BackupItem())
data class BackupItem(
    val uuid: String = "", val name: String = "", val bytes: Long = 0,
    @SerializedName("is_successful") val success: Boolean = false,
    @SerializedName("created_at") val created: String? = null
)

data class AllocationListData(val data: List<AllocationEntry> = emptyList())
data class AllocationEntry(val attributes: AllocationItem = AllocationItem())
data class AllocationItem(
    val id: Int = 0, val ip: String = "", val port: Int = 0,
    val notes: String? = null,
    @SerializedName("is_default") val isDefault: Boolean = false
)

data class StartupData(val data: StartupAttributes?)
data class StartupAttributes(
    @SerializedName("startup_command") val startupCommand: String = "",
    @SerializedName("docker_images") val dockerImages: Map<String, String> = emptyMap(),
    val variables: List<StartupVarEntry> = emptyList()
)
data class StartupVarEntry(val attributes: StartupVariable = StartupVariable())
data class StartupVariable(
    val name: String = "",
    val description: String = "",
    @SerializedName("env_variable") val env: String = "",
    @SerializedName("default_value") val defaultValue: String? = null,
    @SerializedName("server_value") val serverValue: String? = null,
    @SerializedName("is_editable") val editable: Boolean = false
)


data class WebSocketData(val data: WebSocketInfo?
    
)

data class WebSocketInfo(val token: String = "", val socket: String = ""

)

data class SignedUrlData(val attributes: SignedUrl?)
data class SignedUrl(val url: String = "")
data class RootFilesBody(val root: String, val files: List<String>)

data class RenameEntry(val from: String, val to: String)
data class RenameBody(val root: String, val files: List<RenameEntry>)

data class UpdateStartupBody(
    val startup: String,
    val environment: Map<String, String>,
    val image: String
)
