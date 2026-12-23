package com.costafotiadis.deckard.net

import com.costafotiadis.deckard.net.model.ApiPangramBalance
import com.costafotiadis.deckard.net.model.ApiPangramDetection
import com.costafotiadis.deckard.net.model.ApiPangramModels
import com.costafotiadis.deckard.net.model.ApiPangramTaskCreated
import com.costafotiadis.deckard.net.model.ApiPangramTaskRequest
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Pangram AI-content detection API. Async: [createTask] submits the text and returns a task id;
 * [getTask] is polled until its [ApiPangramDetection.stage] is `STAGE_SUCCESS` or `STAGE_FAILED`.
 * [getModels] lists the detectors the key may ask for, so a key that cannot run the model we pin
 * says so before any text (and any money) is spent. [getBalance] says what the key's account has left.
 * Only [createTask] costs anything.
 *
 * Every call names the key it goes out on: a check that is under way finishes on the one it was
 * submitted with, and a key can be tried before it is kept.
 */
interface PangramService {

    @GET("models")
    suspend fun getModels(@Header(API_KEY_HEADER) key: String): ApiPangramModels

    @GET("balance")
    suspend fun getBalance(@Header(API_KEY_HEADER) key: String): ApiPangramBalance

    @POST("task")
    suspend fun createTask(
        @Header(API_KEY_HEADER) key: String,
        @Body request: ApiPangramTaskRequest,
    ): ApiPangramTaskCreated

    @GET("task/{taskId}")
    suspend fun getTask(
        @Header(API_KEY_HEADER) key: String,
        @Path("taskId") taskId: String,
    ): ApiPangramDetection
}
