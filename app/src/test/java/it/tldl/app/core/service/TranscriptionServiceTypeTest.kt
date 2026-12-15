package it.tldl.app.core.service

import android.content.pm.ServiceInfo
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptionServiceTypeTest {

    @Test
    fun `Android 15 and later use media processing`() {
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING,
            transcriptionServiceType(Build.VERSION_CODES.VANILLA_ICE_CREAM)
        )
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING, transcriptionServiceType(36))
    }

    @Test
    fun `Android 14 and earlier keep data sync`() {
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            transcriptionServiceType(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        )
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, transcriptionServiceType(Build.VERSION_CODES.O))
    }
}
