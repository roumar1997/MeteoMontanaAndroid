package com.meteomontana.android.data.push

/** La dirección de este móvil para los avisos. La pone la app; aquí solo hace falta poder darla de baja. */
interface PushTokens {
    /** Este móvil deja de recibir los avisos de la cuenta que se va. No lanza ni se queda esperando si no hay conexión. */
    suspend fun forget()
}
