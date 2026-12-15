package com.pterodactyl_app.model

import com.google.gson.annotations.SerializedName

data class AdminUserListData(val data: List<AdminUserEntry> = emptyList())
data class AdminUserEntry(val attributes: AdminUser = AdminUser())
data class AdminUser(
    val id: Int = 0,
    val username: String = "",
    val email: String = "",
    @SerializedName("first_name") val first: String = "",
    @SerializedName("last_name") val last: String = "",
    @SerializedName("root_admin") val rootAdmin: Boolean = false
)

data class AdminServerListData(val data: List<AdminServerEntry> = emptyList())
data class AdminServerEntry(val attributes: AdminServer = AdminServer())
data class AdminServer(
    val id: Int = 0,
    val uuid: String = "",
    val name: String = "",
    val description: String? = "",
    val suspended: Boolean = false,
    val node: Int? = null,
    val user: Int? = null
)

data class AdminNodeListData(val data: List<AdminNodeEntry> = emptyList())
data class AdminNodeEntry(val attributes: AdminNode = AdminNode())
data class AdminNode(
    val id: Int = 0,
    val name: String = "",
    val fqdn: String = "",
    val scheme: String = "",
    val memory: Long = 0,
    val disk: Long = 0,
    @SerializedName("maintenance_mode") val maintenance: Boolean = false
)

data class AdminAllocationListData(val data: List<AdminAllocationEntry> = emptyList())
data class AdminAllocationEntry(val attributes: AdminAllocation = AdminAllocation())
data class AdminAllocation(
    val id: Int = 0,
    val ip: String = "",
    val alias: String? = null,
    val port: Int = 0,
    val assigned: Boolean = false
)

data class CreateUserBody(
    val username: String,
    val email: String,
    @SerializedName("first_name") val first: String,
    @SerializedName("last_name") val last: String,
    val password: String?,
    val language: String = "en"
)

data class UpdateUserBody(
    val username: String,
    val email: String,
    @SerializedName("first_name") val first: String,
    @SerializedName("last_name") val last: String,
    val password: String?,
    val language: String = "en"
)

data class ServerDetailsBody(val name: String, val description: String?)

data class ServerOwnerBody(val user: Int)

data class FeatureLimits(
    val databases: Int = 0,
    val allocations: Int = 0,
    val backups: Int = 0
)

data class AdminServerLimits(
    val memory: Long,
    val swap: Long = 0,
    val disk: Long,
    val io: Long = 500,
    val cpu: Long,
    val threads: String? = null
)

data class AllocationAssign(
    val default: Int,
    val additional: List<Int> = emptyList()
)

data class CreateServerBody(
    val name: String,
    val user: Int,
    val egg: Int,
    val docker_image: String,
    val startup: String,
    val environment: Map<String, String>,
    val limits: AdminServerLimits,
    val feature_limits: FeatureLimits = FeatureLimits(),
    val allocation: AllocationAssign,
    val description: String = "",
    val start_on_completion: Boolean = true,
    val skip_scripts: Boolean = false,
    val oom_killer: Boolean = false
)

data class ServerBuildBody(
    val allocation: Int,
    val memory: Long,
    val swap: Long = 0,
    val disk: Long,
    val io: Long = 500,
    val cpu: Long,
    val threads: String? = null,
    val feature_limits: FeatureLimits = FeatureLimits()
)

data class CreateAllocationBody(
    val ip: String?,
    val alias: String? = null,
    val ports: List<Int>
)
