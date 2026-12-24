package com.meteomontana.android.data.api

import com.meteomontana.android.data.api.dto.FcmTokenRequest
import com.meteomontana.android.data.api.dto.HeightDto
import com.meteomontana.android.data.api.dto.PrivateProfileDto
import com.meteomontana.android.data.api.dto.UpdateProfileRequest
import com.meteomontana.android.data.api.dto.SchoolAlertsDto
import com.meteomontana.android.data.api.dto.WeekendAlertDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.request.setBody

class KtorProfileApi(private val client: HttpClient) {

    suspend fun getMyProfile(): PrivateProfileDto = client.get("me").body()

    suspend fun updateMyProfile(req: UpdateProfileRequest): PrivateProfileDto =
        client.put("me") { setBody(req) }.body()

    suspend fun updateFcmToken(req: FcmTokenRequest) {
        client.put("me/fcm-token") { setBody(req) }
    }

    suspend fun deleteMyAccount() {
        client.delete("me")
    }

    /** Mi altura (más o menos de 1,70 m), privada. GET/PUT /api/me/height. */
    suspend fun getMyHeight(): HeightDto = client.get("me/height").body()

    suspend fun setMyHeight(req: HeightDto): HeightDto = client.put("me/height") { setBody(req) }.body()

    suspend fun getWeekendAlert(): WeekendAlertDto =
        client.get("me/weekend-alert").body()

    suspend fun updateWeekendAlert(req: WeekendAlertDto): WeekendAlertDto =
        client.put("me/weekend-alert") { setBody(req) }.body()

    suspend fun getSchoolAlerts(): SchoolAlertsDto = client.get("me/school-alerts").body()

    suspend fun updateSchoolAlerts(req: SchoolAlertsDto): SchoolAlertsDto = client.put("me/school-alerts") { setBody(req) }.body()
}
