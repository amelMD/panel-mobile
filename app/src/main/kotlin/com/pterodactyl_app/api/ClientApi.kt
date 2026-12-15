package com.pterodactyl_app.api

import com.pterodactyl_app.model.*
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.http.*
import okhttp3.MultipartBody
import com.google.gson.JsonObject

interface ClientApi {

    @GET("api/client/account") fun getAccount(): Call<UserData>
    @GET("api/client") fun getServers(): Call<ServerListData>
    @GET("api/client/servers/{id}/resources") fun getResources(@Path("id") id: String): Call<ResourceData>
    @GET("api/client/servers/{id}/resources") fun getResourcesRaw(@Path("id") id: String): Call<JsonObject>
    @POST("api/client/servers/{id}/power") fun power(@Path("id") id: String, @Body body: PowerBody): Call<ResponseBody>
    @POST("api/client/servers/{id}/command") fun sendCommand(@Path("id") id: String, @Body body: CommandBody): Call<ResponseBody>

    @GET("api/client/servers/{id}/files/list") fun listFiles(@Path("id") id: String, @Query("directory") dir: String): Call<FileListData>
    @GET("api/client/servers/{id}/files/contents") fun fileContents(@Path("id") id: String, @Query("file") file: String): Call<ResponseBody>
    @POST("api/client/servers/{id}/files/create-folder") fun createFolder(@Path("id") id: String, @Body body: FolderBody): Call<ResponseBody>
    @Headers("Content-Type: text/plain")
    @POST("api/client/servers/{id}/files/write") fun writeFile(@Path("id") id: String, @Query("file") file: String, @Body content: RequestBody): Call<ResponseBody>
    @POST("api/client/servers/{id}/files/delete") fun deleteFiles(@Path("id") id: String, @Body body: DeleteBody): Call<ResponseBody>
    @GET("api/client/servers/{id}/files/upload") fun getUploadUrl(@Path("id") id: String): Call<SignedUrlData>
    @GET("api/client/servers/{id}/files/download") fun getDownloadUrl(@Path("id") id: String, @Query("file") file: String): Call<SignedUrlData>
    @POST("api/client/servers/{id}/files/decompress") fun decompress(@Path("id") id: String, @Body body: RootFilesBody): Call<ResponseBody>
    @POST("api/client/servers/{id}/files/compress") fun compress(@Path("id") id: String, @Body body: RootFilesBody): Call<ResponseBody>
    @Multipart
    @POST
    fun uploadToUrl(@Url url: String, @Part file: MultipartBody.Part): Call<ResponseBody>
    @PUT("api/client/servers/{id}/files/rename") fun renameFiles(@Path("id") id: String, @Body body: RenameBody): Call<ResponseBody>

    @GET("api/client/servers/{id}/databases") fun getDatabases(@Path("id") id: String): Call<DatabaseListData>
    @POST("api/client/servers/{id}/databases") fun createDatabase(@Path("id") id: String, @Body body: CreateDatabaseBody): Call<ResponseBody>
    @DELETE("api/client/servers/{id}/databases/{dbid}") fun deleteDatabase(@Path("id") id: String, @Path("dbid") dbid: String): Call<ResponseBody>

    @GET("api/client/servers/{id}/users") fun getSubusers(@Path("id") id: String): Call<SubuserListData>
    @POST("api/client/servers/{id}/users") fun createSubuser(@Path("id") id: String, @Body body: CreateSubuserBody): Call<ResponseBody>
    @DELETE("api/client/servers/{id}/users/{uuid}") fun deleteSubuser(@Path("id") id: String, @Path("uuid") uuid: String): Call<ResponseBody>

    @GET("api/client/servers/{id}/schedules") fun getSchedules(@Path("id") id: String): Call<ScheduleListData>
    @POST("api/client/servers/{id}/schedules") fun createSchedule(@Path("id") id: String, @Body body: CreateScheduleBody): Call<ResponseBody>
    @DELETE("api/client/servers/{id}/schedules/{sid}") fun deleteSchedule(@Path("id") id: String, @Path("sid") sid: Int): Call<ResponseBody>

    @GET("api/client/servers/{id}/backups") fun getBackups(@Path("id") id: String): Call<BackupListData>
    @POST("api/client/servers/{id}/backups") fun createBackup(@Path("id") id: String, @Body body: BackupBody): Call<ResponseBody>
    @DELETE("api/client/servers/{id}/backups/{uuid}") fun deleteBackup(@Path("id") id: String, @Path("uuid") uuid: String): Call<ResponseBody>

    @GET("api/client/servers/{id}/network/allocations") fun getAllocations(@Path("id") id: String): Call<AllocationListData>
    @GET("api/client/servers/{id}/network/allocations") fun getAllocationsRaw(@Path("id") id: String): Call<JsonObject>
    @POST("api/client/servers/{id}/network/allocations") fun assignAllocation(@Path("id") id: String): Call<ResponseBody>
    @POST("api/client/servers/{id}/network/allocations/{aid}") fun setPrimaryAllocation(@Path("id") id: String, @Path("aid") aid: Int): Call<ResponseBody>
    @DELETE("api/client/servers/{id}/network/allocations/{aid}") fun deleteAllocation(@Path("id") id: String, @Path("aid") aid: Int): Call<ResponseBody>

    @GET("api/client/servers/{id}/startup")
    fun getStartup(@Path("id") id: String): Call<JsonObject>
    @PUT("api/client/servers/{id}/startup")
    fun updateStartup(@Path("id") id: String, @Body body: UpdateStartupBody): Call<ResponseBody>
    @PUT("api/client/servers/{id}/startup/variable") fun updateVariable(@Path("id") id: String, @Body body: UpdateVariableBody): Call<ResponseBody>

    @GET("api/client/servers/{id}/websocket")
    fun getWebsocket(@Path("id") id: String): Call<JsonObject>
}
