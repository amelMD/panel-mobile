package com.pterodactyl_app.api

import com.pterodactyl_app.model.*
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.http.*
import com.google.gson.JsonObject

interface AdminApi {
    // Users
    @GET("api/application/users")
    fun getUsers(@Query("per_page") perPage: Int = 100): Call<AdminUserListData>

    @POST("api/application/users")
    fun createUser(@Body body: CreateUserBody): Call<ResponseBody>

    @PATCH("api/application/users/{id}")
    fun updateUser(@Path("id") id: Int, @Body body: UpdateUserBody): Call<ResponseBody>

    @DELETE("api/application/users/{id}")
    fun deleteUser(@Path("id") id: Int): Call<ResponseBody>

    // Servers
    @GET("api/application/servers")
    fun getServers(@Query("per_page") perPage: Int = 100): Call<AdminServerListData>

    @GET("api/application/servers/{id}")
    fun getServer(@Path("id") id: Int, @Query("include") include: String = "allocations"): Call<JsonObject>

    @POST("api/application/servers")
    fun createServer(@Body body: CreateServerBody): Call<ResponseBody>

    @PATCH("api/application/servers/{id}/details")
    fun updateServerDetails(@Path("id") id: Int, @Body body: ServerDetailsBody): Call<ResponseBody>

    @PATCH("api/application/servers/{id}/owner")
    fun updateServerOwner(@Path("id") id: Int, @Body body: ServerOwnerBody): Call<ResponseBody>

    @PATCH("api/application/servers/{id}/build")
    fun updateServerBuild(@Path("id") id: Int, @Body body: ServerBuildBody): Call<ResponseBody>

    @POST("api/application/servers/{id}/suspend")
    fun suspendServer(@Path("id") id: Int): Call<ResponseBody>

    @POST("api/application/servers/{id}/unsuspend")
    fun unsuspendServer(@Path("id") id: Int): Call<ResponseBody>

    @DELETE("api/application/servers/{id}")
    fun deleteServer(@Path("id") id: Int, @Query("force") force: Int = 0): Call<ResponseBody>

    // Nodes & allocations
    @GET("api/application/nodes")
    fun getNodes(@Query("per_page") perPage: Int = 100): Call<AdminNodeListData>

    @DELETE("api/application/nodes/{id}")
    fun deleteNode(@Path("id") id: Int): Call<ResponseBody>

    @GET("api/application/nodes/{id}/allocations")
    fun getNodeAllocations(@Path("id") id: Int, @Query("per_page") perPage: Int = 100): Call<AdminAllocationListData>

    @POST("api/application/nodes/{id}/allocations")
    fun createAllocation(@Path("id") id: Int, @Body body: CreateAllocationBody): Call<ResponseBody>

    @DELETE("api/application/nodes/{node}/allocations/{aid}")
    fun deleteAllocation(@Path("node") node: Int, @Path("aid") aid: Int): Call<ResponseBody>

    // Nests & eggs (bahan bikin server)
    @GET("api/application/nests")
    fun getNests(@Query("per_page") perPage: Int = 100): Call<JsonObject>

    @GET("api/application/nests/{nest}/eggs")
    fun getEggs(@Path("nest") nest: Int, @Query("per_page") perPage: Int = 100): Call<JsonObject>

    @GET("api/application/nests/{nest}/eggs/{egg}")
    fun getEgg(@Path("nest") nest: Int, @Path("egg") egg: Int, @Query("include") include: String = "variables"): Call<JsonObject>
}
