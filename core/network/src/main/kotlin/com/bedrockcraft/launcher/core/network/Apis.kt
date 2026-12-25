package com.bedrockcraft.launcher.core.network

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

// ---- Mojang Official Launcher News API ----
data class MojangNewsResponse(
    val version: Int = 1,
    val entries: List<MojangNewsEntry> = emptyList()
)

data class MojangNewsImage(
    val title: String? = null,
    val url: String? = null
)

data class MojangNewsEntry(
    val id: String = "",
    val title: String = "",
    val text: String = "",
    val date: String = "",
    val category: String = "",
    val newsType: List<String> = emptyList(),
    val playPageImage: MojangNewsImage? = null,
    val newsPageImage: MojangNewsImage? = null,
    val readMoreLink: String? = null
)

interface MojangNewsApi {
    @GET("v2/news.json")
    suspend fun fetchNews(): MojangNewsResponse
}

// ---- Voice & Social Server REST DTOs ----
data class IceServerDto(
    val urls: List<String> = emptyList(),
    val username: String? = null,
    val credential: String? = null
)

data class HealthResponseDto(
    val ok: Boolean = false,
    val service: String = "",
    val version: String = "",
    val uptimeSec: Long = 0,
    val activeRooms: Int = 0,
    val onlineUsers: Int = 0,
    val bridgeActive: Boolean = false,
    val bridgeServerName: String? = null,
    val iceServers: List<IceServerDto> = emptyList()
)

data class ServerUserDto(
    val id: String = "",
    val displayName: String = "",
    val gamertag: String = "",
    val friendCode: String = "",
    val lastSeenAt: Long = 0
)

data class RegisterRequestDto(
    val displayName: String,
    val gamertag: String
)

data class RegisterResponseDto(
    val user: ServerUserDto,
    val token: String,
    val iceServers: List<IceServerDto> = emptyList()
)

data class UpdateProfileRequestDto(
    val displayName: String,
    val gamertag: String
)

data class UserEnvelopeDto(
    val user: ServerUserDto,
    val iceServers: List<IceServerDto> = emptyList()
)

data class VoiceRoomDto(
    val id: String = "",
    val name: String = "",
    val code: String = "",
    val ownerId: String = "",
    val isPublic: Boolean = true,
    val proximityEnabled: Boolean = false,
    val proximityRadius: Float = 40f,
    val curve: String = "LINEAR",
    val teamChannelOnly: Boolean = false,
    val maxParticipants: Int = 16,
    val participantCount: Int = 0,
    val bridgeActive: Boolean = false,
    val bridgeServerName: String? = null
)

data class RoomsListDto(val rooms: List<VoiceRoomDto> = emptyList())
data class RoomEnvelopeDto(val room: VoiceRoomDto)

data class CreateRoomRequestDto(
    val name: String,
    val isPublic: Boolean = true,
    val proximityEnabled: Boolean = false,
    val proximityRadius: Float = 40f,
    val curve: String = "LINEAR",
    val teamChannelOnly: Boolean = false,
    val maxParticipants: Int = 16
)

data class UpdateRoomRequestDto(
    val proximityEnabled: Boolean? = null,
    val proximityRadius: Float? = null,
    val curve: String? = null,
    val teamChannelOnly: Boolean? = null
)

data class FriendDto(
    val friendshipId: String = "",
    val direction: String = "",
    val status: String = "",
    val user: ServerUserDto = ServerUserDto(),
    val online: Boolean = false,
    val currentRoomId: String? = null,
    val currentRoomName: String? = null
)

data class FriendsListDto(val friends: List<FriendDto> = emptyList())
data class FriendRequestBodyDto(val friendCode: String)

data class InviteDto(
    val id: String = "",
    val fromId: String = "",
    val fromName: String = "",
    val toId: String = "",
    val roomId: String = "",
    val roomName: String = "",
    val roomCode: String = "",
    val createdAt: Long = 0
)

data class CreateInviteBodyDto(val toUserId: String, val roomId: String)
data class InvitesListDto(val invites: List<InviteDto> = emptyList())

data class GroupDto(
    val id: String = "",
    val name: String = "",
    val ownerId: String = "",
    val roomId: String? = null,
    val memberIds: List<String> = emptyList(),
    val members: List<ServerUserDto> = emptyList()
)

data class GroupsListDto(val groups: List<GroupDto> = emptyList())
data class GroupEnvelopeDto(val group: GroupDto)
data class CreateGroupBodyDto(val name: String, val memberIds: List<String>)

data class DirectMessageDto(
    val id: String = "",
    val fromId: String = "",
    val fromName: String = "",
    val toId: String = "",
    val text: String = "",
    val createdAt: Long = 0
)

data class MessagesListDto(val messages: List<DirectMessageDto> = emptyList())
data class MessageEnvelopeDto(val message: DirectMessageDto)
data class SendMessageBodyDto(val toId: String, val text: String)

interface VoiceServerApi {
    @GET("api/health")
    suspend fun health(): HealthResponseDto

    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterRequestDto): RegisterResponseDto

    @GET("api/auth/me")
    suspend fun me(@Header("Authorization") auth: String): UserEnvelopeDto

    @PATCH("api/auth/me")
    suspend fun updateMe(@Header("Authorization") auth: String, @Body body: UpdateProfileRequestDto): UserEnvelopeDto

    @GET("api/rooms")
    suspend fun listRooms(@Header("Authorization") auth: String): RoomsListDto

    @POST("api/rooms")
    suspend fun createRoom(@Header("Authorization") auth: String, @Body body: CreateRoomRequestDto): RoomEnvelopeDto

    @GET("api/rooms/by-code/{code}")
    suspend fun findRoomByCode(@Header("Authorization") auth: String, @Path("code") code: String): RoomEnvelopeDto

    @PATCH("api/rooms/{roomId}")
    suspend fun updateRoom(
        @Header("Authorization") auth: String,
        @Path("roomId") roomId: String,
        @Body body: UpdateRoomRequestDto
    ): RoomEnvelopeDto

    @GET("api/friends")
    suspend fun listFriends(@Header("Authorization") auth: String): FriendsListDto

    @POST("api/friends/request")
    suspend fun sendFriendRequest(@Header("Authorization") auth: String, @Body body: FriendRequestBodyDto): Map<String, Any>

    @POST("api/friends/{id}/accept")
    suspend fun acceptFriend(@Header("Authorization") auth: String, @Path("id") friendshipId: String): Map<String, Any>

    @DELETE("api/friends/{id}")
    suspend fun deleteFriend(@Header("Authorization") auth: String, @Path("id") friendshipId: String): Map<String, Any>

    @GET("api/invites")
    suspend fun listInvites(@Header("Authorization") auth: String): InvitesListDto

    @POST("api/invites")
    suspend fun sendInvite(@Header("Authorization") auth: String, @Body body: CreateInviteBodyDto): Map<String, Any>

    @GET("api/groups")
    suspend fun listGroups(@Header("Authorization") auth: String): GroupsListDto

    @POST("api/groups")
    suspend fun createGroup(@Header("Authorization") auth: String, @Body body: CreateGroupBodyDto): GroupEnvelopeDto

    @GET("api/messages/{peerId}")
    suspend fun listMessages(@Header("Authorization") auth: String, @Path("peerId") peerId: String): MessagesListDto

    @POST("api/messages")
    suspend fun sendMessage(@Header("Authorization") auth: String, @Body body: SendMessageBodyDto): MessageEnvelopeDto
}

object NetworkFactory {
    const val MOJANG_CONTENT_BASE = "https://launchercontent.mojang.com/"

    val sharedOkHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val mojangNewsApi: MojangNewsApi by lazy {
        Retrofit.Builder()
            .baseUrl(MOJANG_CONTENT_BASE)
            .client(sharedOkHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(MojangNewsApi::class.java)
    }

    fun voiceServerApi(rawBaseUrl: String): VoiceServerApi {
        val base = rawBaseUrl.trim().trimEnd('/').let {
            if (it.startsWith("http://") || it.startsWith("https://")) "$it/" else "http://$it/"
        }
        return Retrofit.Builder()
            .baseUrl(base)
            .client(sharedOkHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(VoiceServerApi::class.java)
    }

    fun toWebSocketUrl(rawBaseUrl: String, token: String): String {
        val clean = rawBaseUrl.trim().trimEnd('/')
        val wsBase = when {
            clean.startsWith("https://") -> "wss://" + clean.removePrefix("https://")
            clean.startsWith("http://") -> "ws://" + clean.removePrefix("http://")
            clean.startsWith("ws://") || clean.startsWith("wss://") -> clean
            else -> "ws://$clean"
        }
        return "$wsBase/ws?token=$token"
    }

    fun bearer(token: String): String = "Bearer $token"
}
